#!/sbin/sh
# 轻净 · 广告精简 —— KSU / Magisk 模块「▶ 执行」按钮  v2.1.0
# 修复点：
#  1) 不再盲目 pm install（KSU 动作环境里常失败），先探测已装再决定
#  2) 补装失败打印 pm 的真实 stderr，不再吞到 /dev/null
#  3) 兼容新包名 .pro 与旧包名，优先打开新包设置页
#  4) 顺手联网检查 GitHub 是否有新版本，直接显示在 KSU 执行结果里

if command -v ui_print >/dev/null 2>&1; then P=ui_print; else P=echo; fi

MODDIR=${0%/*}
PKG=com.yuanbao.adcleaner.pro
LEGACY=com.yuanbao.adcleaner
APK=$(ls "$MODDIR"/AdCleaner-*.apk 2>/dev/null | head -n 1)
API=https://api.github.com/repos/lyu323/LSPosed-AdCleaner/releases/latest

$P "--------------------------------"
$P "  轻净 · 广告精简  v2.1.0"
$P "--------------------------------"

# ---------- 1. 模块 APK 状态 ----------
INSTALLED=""
if pm path "$PKG" >/dev/null 2>&1; then
  INSTALLED="$PKG"
  $P "✓ 模块 APK 已安装（独立签名版）"
elif pm path "$LEGACY" >/dev/null 2>&1; then
  $P "· 只检测到旧版 $LEGACY"
  $P "  新版包名不同，可直接安装，不会签名冲突"
else
  $P "! 未检测到模块 APK"
fi

# ---------- 2. 需要补装时才装，并打印真实错误 ----------
if [ -z "$INSTALLED" ] && [ -n "$APK" ] && [ -f "$APK" ]; then
  $P "正在尝试补装：$(basename "$APK")"
  chmod 644 "$APK"
  OUT=$(pm install -r "$APK" 2>&1)
  if echo "$OUT" | grep -qi '^Success'; then
    INSTALLED="$PKG"
    $P "✓ 补装成功"
  else
    $P "! 自动安装失败，系统返回："
    $P "  $OUT"
    $P "→ 请把 APK 复制到内部存储后手动点击安装："
    CP=/sdcard/Download/$(basename "$APK")
    cp -f "$APK" "$CP" 2>/dev/null && chmod 644 "$CP" && $P "  已复制到 $CP" \
      || $P "  复制失败，请解压模块 zip 取里面的 APK"
    $P "  （vivo / 部分 ROM 会拦截后台 pm install，手动点装最稳）"
  fi
elif [ -z "$INSTALLED" ]; then
  $P "! 模块包内没有 APK，请从 Release 重新下载完整包"
fi

# ---------- 3. 打开设置页（优先新包名） ----------
OPENED=0
for p in "$PKG" "$LEGACY"; do
  [ -z "$p" ] && continue
  pm path "$p" >/dev/null 2>&1 || continue
  if am start -n "$p/.ui.MainActivity" >/dev/null 2>&1; then
    $P "✓ 已打开 $p 设置页"
    OPENED=1
    break
  fi
done
[ "$OPENED" -eq 0 ] && $P "· 未能自动打开设置页，请从桌面图标进入"

# ---------- 4. 旧版残留提示 ----------
if pm path "$LEGACY" >/dev/null 2>&1; then
  $P "· 旧版残留可到新版设置页点「一键卸载」清理"
  $P "  在 LSPosed 模块列表里长按旧的灰显记录也可删除"
fi

# ---------- 5. 连 GitHub 检查更新（KSU 里直接看结果） ----------
$P "--------------------------------"
$P "正在检查 GitHub 更新…"
JSON=""
if command -v curl >/dev/null 2>&1; then
  JSON=$(curl -sL --max-time 12 "$API" 2>/dev/null)
elif command -v wget >/dev/null 2>&1; then
  JSON=$(wget -qO- --timeout=12 "$API" 2>/dev/null)
elif [ -x /data/adb/magisk/busybox ]; then
  JSON=$(/data/adb/magisk/busybox wget -qO- -T 12 "$API" 2>/dev/null)
fi

if [ -n "$JSON" ]; then
  TAG=$(echo "$JSON" | tr ',' '\n' | grep -m1 '"tag_name"' | cut -d'"' -f4)
  ZIP=$(echo "$JSON" | tr ',' '\n' | grep -m1 'AdCleaner-Magisk-.*\.zip' | cut -d'"' -f4)
  if [ -n "$TAG" ]; then
    $P "本地：v2.1.0   ·   GitHub 最新：$TAG"
    if [ "$TAG" = "v2.1.0" ]; then
      $P "✓ 已是最新版本"
    else
      $P "★ 有新版本！KSU / Magisk 模块卡片会显示「更新」按钮"
      $P "  点更新即可直接下载刷入，或到 Release 手动下载"
      [ -n "$ZIP" ] && $P "  $ZIP"
    fi
  else
    $P "· 解析失败，打开 WebUI 或 GitHub 仓库查看"
  fi
else
  $P "· 当前环境无 curl / wget 或网络不通"
  $P "  模块卡片的「更新」按钮由 updateJson 自动检测，无需手动跑"
fi

$P "--------------------------------"
$P "提示：生效还需在 LSPosed 里勾选模块 + 目标 App 作用域"
$P "管理器里的「<>」按钮可打开 WebUI 说明页"
$P "--------------------------------"
