#!/usr/bin/env bash
# 把已编译的 APK 打包成 Magisk / KernelSU / APatch 可刷写的模块 zip
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APK="${1:-}"

if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "用法: $0 <APK 路径>"
  echo "例:   $0 AdCleaner-v1.0.2.apk"
  exit 1
fi

VER="$(python3 -c "
import re
s = open('$ROOT/app/build.gradle', encoding='utf-8').read()
print(re.search(r\"def appVersion = '([^']+)'\", s).group(1))
")"
OUT="$ROOT/AdCleaner-Magisk-v${VER}.zip"
TMP="$(mktemp -d)"

cp -r "$ROOT/magisk/." "$TMP/"
cp "$APK" "$TMP/AdCleaner-v${VER}.apk"

# 可执行位：安装脚本、动作按钮脚本
chmod 755 "$TMP/META-INF/com/google/android/update-binary" \
          "$TMP/customize.sh" "$TMP/action.sh"

# 自检：缺了这些文件，刷写工具或 KSU 就不会显示按钮
for f in META-INF/com/google/android/update-binary \
         META-INF/com/google/android/updater-script \
         module.prop customize.sh action.sh webroot/index.html; do
  [ -f "$TMP/$f" ] || { echo "缺少必需文件: $f"; exit 1; }
done

(cd "$TMP" && zip -rq "$OUT" . -x '.gitkeep' 'README.md')
rm -rf "$TMP"

echo "已生成: $OUT"
echo "包内包含：update-binary / customize.sh / action.sh(▶) / webroot(<>)"
ls -lh "$OUT"
