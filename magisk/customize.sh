# 轻净 · 广告精简 —— 刷写安装器 v2.0.0
# 兼容 Magisk / KernelSU / APatch 模块格式，不修改系统，只负责安装 APK。

ui_print "--------------------------------"
ui_print "  轻净 · 广告精简  v2.0.0"
ui_print "  独立签名版，可直接安装，不与旧版冲突"
ui_print "--------------------------------"

APK=$(ls "$MODPATH"/AdCleaner-*.apk 2>/dev/null | head -n 1)

if [ -n "$APK" ] && [ -f "$APK" ]; then
  chmod 644 "$APK"
  if pm install -r "$APK" >/dev/null 2>&1; then
    ui_print "✓ APK 安装完成"
  else
    ui_print "! 自动安装失败，请解压本 zip 手动安装里面的 APK"
  fi
else
  ui_print "! 包内未找到 APK，请重新下载完整刷写包"
fi

ui_print "模块列表：▶ 动作 = 补装并打开设置页；<> WebUI = 图文说明"
ui_print ""
ui_print "换包名后请在 LSPosed 里重新勾选模块 + 目标 App 作用域"
ui_print "设置页有「一键卸载旧版」可清理残留"
ui_print "--------------------------------"
