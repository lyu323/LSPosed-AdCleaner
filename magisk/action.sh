#!/system/bin/sh
# 轻净 · 广告精简 —— KSU / Magisk 模块「▶ 执行」按钮  v3.2.0
# 通用 shebang：/system/bin/sh 在 KSU、KSU-Next、APatch、Magisk 上都存在。

if command -v ui_print >/dev/null 2>&1; then P=ui_print; else P=echo; fi

MODDIR=${0%/*}
PKG=com.yuanbao.adcleaner.pro
LEGACY=com.yuanbao.adcleaner
APK=$(ls "$MODDIR"/AdCleaner-*.apk 2>/dev/null | head -n 1)
API=https://api.github.com/repos/lyu323/LSPosed-AdCleaner/releases/latest
RULES=https://raw.githubusercontent.com/lyu323/LSPosed-AdCleaner/main/rules.json
GLOBAL=/data/local/tmp/adcleaner

$P "--------------------------------"
$P "  轻净 · 广告精简  v3.2.0"
$P "--------------------------------"

# ---------- 按钮自检 ----------
$P "按钮自检："
for f in action.sh webroot/index.html module.prop customize.sh service.sh; do
  if [ -f "$MODDIR/$f" ]; then
    $P "  ✓ $f"
  else
    $P "  ✗ $f 缺失 → 重新刷入完整 zip"
  fi
done
chmod 755 "$MODDIR/action.sh" "$MODDIR/service.sh" 2>/dev/null

# ---------- 模块 APK ----------
INSTALLED=""
if pm path "$PKG" >/dev/null 2>&1; then
  INSTALLED="$PKG"
  $P "✓ 模块 APK 已安装（v3.2.0 独立签名版）"
elif pm path "$LEGACY" >/dev/null 2>&1; then
  $P "· 检测到旧版 $LEGACY，新版包名不同可直接装"
else
  $P "! 未检测到模块 APK"
fi

if [ -z "$INSTALLED" ] && [ -n "$APK" ] && [ -f "$APK" ]; then
  $P "正在补装：$(basename "$APK")"
  chmod 644 "$APK"
  OUT=$(pm install -r "$APK" 2>&1)
  if echo "$OUT" | grep -qi '^Success'; then
    INSTALLED="$PKG"; $P "✓ 补装成功"
  else
    $P "! 自动安装失败，系统返回：$OUT"
    CP=/sdcard/Download/$(basename "$APK")
    cp -f "$APK" "$CP" 2>/dev/null && chmod 644 "$CP" && $P "  已复制到 $CP，手动点装即可" \
      || $P "  请解压模块 zip 取里面的 APK 手动安装"
  fi
elif [ -z "$INSTALLED" ]; then
  $P "! 模块包内没有 APK，请从 Release 重新下载完整包"
fi

# ---------- 清理旧版残留（保证桌面只有一个图标） ----------
for old in "$LEGACY" org.matrix.vector.manager; do
  if pm path "$old" >/dev/null 2>&1; then
    RES=$(pm uninstall "$old" 2>&1)
    $P "· 清理旧版 $old：$RES"
  fi
done

# ---------- Root 全局配置目录（这是「没效果」的关键修复） ----------
mkdir -p "$GLOBAL" 2>/dev/null
chmod 777 "$GLOBAL" 2>/dev/null
$P "✓ Root 全局通道：$GLOBAL（配置 / 规则库 / 日志）"

# ---------- 打开设置页 ----------
OPENED=0
for p in "$PKG" "$LEGACY"; do
  pm path "$p" >/dev/null 2>&1 || continue
  if am start -n "$p/.ui.MainActivity" >/dev/null 2>&1; then
    $P "✓ 已打开 $p 设置页"; OPENED=1; break
  fi
done
[ "$OPENED" -eq 0 ] && $P "· 未能自动打开，请从桌面图标进入"

# ---------- 联网更新识别库 ----------
$P "--------------------------------"
$P "正在同步在线识别库…"
JSON=""
if command -v curl >/dev/null 2>&1; then
  JSON=$(curl -sL --max-time 15 "$RULES" 2>/dev/null)
elif command -v wget >/dev/null 2>&1; then
  JSON=$(wget -qO- --timeout=15 "$RULES" 2>/dev/null)
elif [ -x /data/adb/ksu/bin/busybox ]; then
  JSON=$(/data/adb/ksu/bin/busybox wget -qO- -T 15 "$RULES" 2>/dev/null)
fi
if [ -n "$JSON" ]; then
  printf '%s' "$JSON" > "$GLOBAL/rules.json" 2>/dev/null
  chmod 666 "$GLOBAL/rules.json" 2>/dev/null
  VER=$(echo "$JSON" | tr ',' '\n' | grep -m1 '"version"' | cut -d'"' -f4)
  $P "✓ 识别库已同步：$VER（所有 App 进程实时生效，不用重启）"
else
  $P "· 当前环境无网络或缺少 curl/wget，使用内置基线"
fi

# ---------- 检查 GitHub 更新 ----------
$P "正在检查 GitHub 更新…"
REL=""
if command -v curl >/dev/null 2>&1; then
  REL=$(curl -sL --max-time 15 "$API" 2>/dev/null)
elif command -v wget >/dev/null 2>&1; then
  REL=$(wget -qO- --timeout=15 "$API" 2>/dev/null)
fi
if [ -n "$REL" ]; then
  TAG=$(echo "$REL" | tr ',' '\n' | grep -m1 '"tag_name"' | cut -d'"' -f4)
  ZIP=$(echo "$REL" | tr ',' '\n' | grep -m1 'AdCleaner-Magisk-.*\.zip' | cut -d'"' -f4)
  $P "本地：v3.2.0   ·   GitHub 最新：$TAG"
  if [ "$TAG" = "v3.2.0" ]; then
    $P "✓ 已是最新版本"
  else
    $P "★ 有新版本！KSU 模块卡片会显示「更新」按钮"
    [ -n "$ZIP" ] && $P "  刷写包：$ZIP"
  fi
else
  $P "· 网络不通，模块卡片的「更新」由 updateJson 自动检测"
fi

$P "--------------------------------"
$P "生效三步：装 APK → LSPosed 勾选模块 + 目标 App → 重启目标 App"
$P "拦截日志：模块 App 设置页 → 查看拦截日志"
$P "--------------------------------"
