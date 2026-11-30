#!/sbin/sh
# 轻净 · 广告精简 —— 模块「▶ 动作」按钮
# 在 KernelSU / Magisk / APatch 管理器里点播放键时执行。
# 作用：检查 APK 是否安装、缺了就补装、并打开模块设置页。

if command -v ui_print >/dev/null 2>&1; then
  P=ui_print
else
  P=echo
fi

MODDIR=${0%/*}
PKG=com.yuanbao.adcleaner
APK=$(ls "$MODDIR"/AdCleaner-*.apk 2>/dev/null | head -n 1)

$P "--------------------------------"
$P "  轻净 · 广告精简  v1.0.2"
$P "--------------------------------"

if pm path "$PKG" >/dev/null 2>&1; then
  $P "✓ 模块 APK 已安装"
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

$P "正在打开模块设置页…"
if ! am start -n "$PKG/.ui.MainActivity" >/dev/null 2>&1; then
  monkey -p "$PKG" 1 >/dev/null 2>&1 || $P "! 打开失败，请从桌面图标进入"
fi

$P "提示：生效还需在 LSPosed 管理器里勾选模块 + 目标 App 作用域"
$P "管理器里的「<>」按钮可打开本模块的 WebUI 说明页"
$P "--------------------------------"
