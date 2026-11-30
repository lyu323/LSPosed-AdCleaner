# 轻净 · 广告精简 —— 刷写安装器 v1.0.2
# 兼容 Magisk / KernelSU / APatch 模块格式。
# 这个模块不修改系统，只负责把 LSPosed 模块 APK 装进系统。

ui_print "--------------------------------"
ui_print "  轻净 · 广告精简  v1.0.2"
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

ui_print "模块列表里新增了两个按钮："
ui_print "  ▶ 动作   -> 检查/补装 APK 并打开设置页"
ui_print "  <> WebUI -> 打开图文说明页"
ui_print ""
ui_print "接下来：LSPosed 管理器 → 启用模块 → 勾选目标 App"
ui_print "然后强制停止并重新打开目标 App"
ui_print "--------------------------------"
