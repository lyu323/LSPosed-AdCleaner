# 轻净 · 广告精简 —— 刷写安装器 v2.1.0
# 兼容 Magisk / KernelSU / APatch 模块格式，不修改系统，只负责安装 APK。

ui_print "--------------------------------"
ui_print "  轻净 · 广告精简  v2.1.0"
ui_print "  独立签名版，可直接安装，不与旧版冲突"
ui_print "--------------------------------"

APK=$(ls "$MODPATH"/AdCleaner-*.apk 2>/dev/null | head -n 1)

if [ -n "$APK" ] && [ -f "$APK" ]; then
  chmod 644 "$APK"
  OUT=$(pm install -r "$APK" 2>&1)
  if echo "$OUT" | grep -qi '^Success'; then
    ui_print "✓ APK 安装完成"
  else
    ui_print "! 自动安装受限（部分 ROM 禁止后台安装）"
    ui_print "  $OUT"
    ui_print "→ 已把 APK 放在模块目录，点 ▶ 执行可复制到 Download 手动装"
  fi
else
  ui_print "! 包内未找到 APK，请重新下载完整刷写包"
fi

# 关键：KSU 只认「可执行」的 action.sh，zip 解压后权限可能丢失
chmod 755 "$MODPATH/action.sh" 2>/dev/null
chmod 755 "$MODPATH/customize.sh" 2>/dev/null
chmod -R 755 "$MODPATH/webroot" 2>/dev/null

ui_print "✓ 已修正按钮脚本权限"
ui_print ""
ui_print "重启一次后模块卡片会出现："
ui_print "  ▶ 执行  = 检查/补装 APK + 查看 GitHub 更新"
ui_print "  <> WebUI = 图文说明 + 在线检查更新"
ui_print "  ↑ 更新  = updateJson 自动比对 GitHub，有新版直接下载刷入"
ui_print ""
ui_print "换包名后请在 LSPosed 里重新勾选模块 + 目标 App 作用域"
ui_print "--------------------------------"
