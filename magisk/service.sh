#!/system/bin/sh
# 轻净 · 广告精简 —— 开机自愈（late_start service，非阻塞）
# 有些 KSU 分支在「更新模块」后只替换部分文件、丢掉可执行位，
# 每次开机重新 chmod 一次，保证 ▶ 执行 / <> WebUI 按钮永远在。
MODDIR=${0%/*}
GLOBAL=/data/local/tmp/adcleaner

chmod 755 "$MODDIR/action.sh" "$MODDIR/customize.sh" "$MODDIR/uninstall.sh" 2>/dev/null
chmod -R 755 "$MODDIR/webroot" 2>/dev/null
chmod 644 "$MODDIR/module.prop" 2>/dev/null

mkdir -p "$GLOBAL" 2>/dev/null
chmod 777 "$GLOBAL" 2>/dev/null
[ -f "$GLOBAL/config.json" ] && chmod 666 "$GLOBAL/config.json" 2>/dev/null
[ -f "$GLOBAL/rules.json" ] && chmod 666 "$GLOBAL/rules.json" 2>/dev/null
[ -f "$GLOBAL/logs.jsonl" ] && chmod 666 "$GLOBAL/logs.jsonl" 2>/dev/null
