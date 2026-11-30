#!/usr/bin/env bash
# 把已编译的 APK 打包成 Magisk / KernelSU 可刷写的模块 zip
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APK="${1:-}"

if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "用法: $0 <APK 路径>"
  echo "例:   $0 AdCleaner-v1.0.1.apk"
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
chmod 755 "$TMP/META-INF/com/google/android/update-binary"

(cd "$TMP" && zip -rq "$OUT" . -x '.gitkeep' 'README.md')
rm -rf "$TMP"

echo "已生成: $OUT"
ls -lh "$OUT"
