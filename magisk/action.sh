#!/sbin/sh
# 轻净 · 广告精简 —— 模块「▶ 动作」按钮（v2.0.0）
# 在 KernelSU / Magisk / APatch 管理器里点播放键时执行。

if command -v ui_print >/dev/null 2>&1; then P=ui_print; else P=echo; fi

MODDIR=${0%/*}
PKG=com.yuanbao.adcleaner.pro
LEGACY=com.yuanbao.adcleaner
APK=$(ls "$MODDIR"/AdCleaner-*.apk 2>/dev/null | head -n 1)

$P "--------------------------------"
$P "  轻净 · 广告精简  v2.0.0"
$P "--------------------------------"

if pm path "$PKG" >/dev/null 2>&1; then
  $P "✓ 模块 APK 已安装（独立签名版）"
else
  $P "! 未检测到模块 APK，正在补装…"
  if [ -n "$APK" ] && [ -f "$APK" ]; then
    chmod 644 "$APK"
    if pm install -r "$APK" >/dev/null 2>&1; then
      $P "✓ 补装完成"
    else
      $P "! 自动安装失败，请解压模块包手动安装 APK"
    fi
  else
    $P "! 模块包内没有 APK，请重新下载完整包"
  fi
fi

if pm path "$LEGACY" >/dev/null 2>&1; then
  $P "· 检测到旧版残留，可在新版设置页点「一键卸载」清理"
  $P "  旧包与新版包名不同，不会冲突，但建议清理"
fi

$P "正在打开模块设置页…"
if ! am start -n "$PKG/.ui.MainActivity" >/dev/null 2>&1; then
  monkey -p "$PKG" 1 >/dev/null 2>&1 || $P "! 打开失败，请从桌面图标进入"
fi

$P "提示：换包名后请在 LSPosed 里重新勾选模块 + 目标 App"
$P "--------------------------------"
