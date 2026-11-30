#!/usr/bin/env bash
# 把已编译的 APK 打包成 Magisk / KernelSU / APatch 可刷写的模块 zip
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APK="${1:-}"

if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "用法: $0 <APK 路径>"
  exit 1
fi

VER="$(python3 -c "
import re
s = open('$ROOT/app/build.gradle', encoding='utf-8').read()
print(re.search(r\"def appVersion = '([^']+)'\", s).group(1))
")"
CODE="$(python3 -c "
import re
s = open('$ROOT/app/build.gradle', encoding='utf-8').read()
print(re.search(r'versionCode (\d+)', s).group(1))
")"
OUT="$ROOT/AdCleaner-Magisk-v${VER}.zip"
TMP="$(mktemp -d)"

cp -r "$ROOT/magisk/." "$TMP/"
cp "$APK" "$TMP/AdCleaner-v${VER}.apk"

# 可执行位：KSU 只认 755 的 action.sh，zip 里必须带上 unix mode
chmod 755 "$TMP/META-INF/com/google/android/update-binary" \
          "$TMP/customize.sh" "$TMP/action.sh"
chmod -R 755 "$TMP/webroot"

# 让 module.prop 里的版本与 update.json 跟着 build.gradle 走
python3 - "$TMP" "$VER" "$CODE" <<'PY'
import sys,re,json,os
tmp,v,code=sys.argv[1],sys.argv[2],int(sys.argv[3])
p=os.path.join(tmp,'module.prop')
s=open(p,encoding='utf-8').read()
s=re.sub(r'^version=.*$','version=v'+v,s,flags=re.M)
s=re.sub(r'^versionCode=.*$','versionCode='+str(code),s,flags=re.M)
open(p,'w',encoding='utf-8').write(s)
PY

# 自检：缺任何一项，KSU 里就会「没有按钮 / 没有更新」
for f in META-INF/com/google/android/update-binary \
         META-INF/com/google/android/updater-script \
         module.prop customize.sh action.sh webroot/index.html \
         AdCleaner-v${VER}.apk; do
  [ -f "$TMP/$f" ] || { echo "缺少必需文件: $f"; exit 1; }
done
grep -q '^updateJson=' "$TMP/module.prop" || { echo "module.prop 缺 updateJson，KSU 不会显示更新"; exit 1; }
[ -x "$TMP/action.sh" ] || { echo "action.sh 不可执行，KSU 不会显示 ▶ 按钮"; exit 1; }
[ -x "$TMP/webroot/index.html" ] || true

(cd "$TMP" && zip -rq "$OUT" . -x '.gitkeep' 'README.md')
rm -rf "$TMP"

echo "已生成: $OUT"
echo "包内：update-binary / customize.sh / action.sh(▶) / webroot(<>) / updateJson(↑更新)"
echo "校验："
unzip -l "$OUT" | python3 -c "
import sys
for l in sys.stdin:
    if any(k in l for k in ['action.sh','webroot/index.html','module.prop','update-binary','AdCleaner-']):
        print(' ',l.rstrip())
"
ls -lh "$OUT"
