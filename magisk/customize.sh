# 轻净 · 广告精简 —— 刷写安装器 v3.2.0
# 兼容 Magisk / KernelSU / KernelSU-Next / APatch，不修改系统分区。

ui_print "--------------------------------"
ui_print "  轻净 · 广告精简  v3.2.0"
ui_print "  独立签名 · 覆盖更新 · 单图标"
ui_print "--------------------------------"

APK=$(ls "$MODPATH"/AdCleaner-*.apk 2>/dev/null | head -n 1)
GLOBAL=/data/local/tmp/adcleaner

if [ -n "$APK" ] && [ -f "$APK" ]; then
  chmod 644 "$APK"
  OUT=$(pm install -r "$APK" 2>&1)
  if echo "$OUT" | grep -qi '^Success'; then
    ui_print "✓ APK 覆盖安装完成"
  else
    ui_print "! 自动安装受限（部分 ROM 禁止后台安装）"
    ui_print "  $OUT"
    ui_print "→ 点 ▶ 执行可把 APK 复制到 Download 手动装"
  fi
else
  ui_print "! 包内未找到 APK，请重新下载完整刷写包"
fi

# 关键：KSU 只认可执行的 action.sh；zip 解压后权限常被重置，这里再兜一次
for f in action.sh customize.sh service.sh uninstall.sh \
         META-INF/com/google/android/update-binary; do
  chmod 755 "$MODPATH/$f" 2>/dev/null
done
chmod -R 755 "$MODPATH/webroot" 2>/dev/null
chmod 644 "$MODPATH/module.prop" 2>/dev/null

# Root 全局通道：配置 / 在线规则库 / 拦截日志，所有 App 进程可读
mkdir -p "$GLOBAL" 2>/dev/null
chmod 777 "$GLOBAL" 2>/dev/null

# 清理旧包名，保证桌面只有一个图标
for old in com.yuanbao.adcleaner org.matrix.vector.manager; do
  if pm path "$old" >/dev/null 2>&1; then
    pm uninstall "$old" >/dev/null 2>&1 && ui_print "✓ 已清理旧版 $old"
  fi
done

ui_print "✓ 已修正按钮脚本权限（▶ 执行 / <> WebUI / ↑ 更新）"
ui_print ""
ui_print "重启一次后模块卡片会出现三个入口："
ui_print "  ▶ 执行  = 补装 APK + 同步识别库 + 检查 GitHub 更新"
ui_print "  <> WebUI = 图文说明 / 日志 / 在线检查更新"
ui_print "  ↑ 更新  = updateJson 自动比对 GitHub"
ui_print ""
ui_print "生效仍需：LSPosed 里勾选模块 + 目标 App，然后重启目标 App"
ui_print "--------------------------------"
