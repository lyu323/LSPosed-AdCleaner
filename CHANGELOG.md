# 更新日志

> 每个版本独立 tag 与 Release；v3.0.0 起两个 App 均为固定签名 + 固定包名，
> 新版**直接覆盖**旧版，不再新增第二个 App / 桌面图标，旧版本不再保留在设备上。
> GitHub 历史 tag 作为归档保留，方便对照；Release 一律只推最新并附完整直链。

## v3.0.0（2026-12-01）

### 🔥 根治「还是没效果 / 黑一下又出广告 / 部分 App 闪退」

排查到三个叠加的真因，全部修掉：

**① 配置根本没送到 Hook 侧（最关键）**
之前 Hook 侧只用 `XSharedPreferences` 读模块 App 的 `shared_prefs`。Android 11+
SELinux 下目标 App 进程几乎必然读不到（目录 0700），**设置页改了完全没效果**，
Hook 一直跑内置默认值。
现在改成三通道：
- **Root 全局 JSON**：`/data/local/tmp/adcleaner/config.json`（chmod 666），所有进程实时可读
- `ContentProvider` 跨进程 insert（无 root 兜底）
- `XSharedPreferences`（最后兜底）
设置页每次保存即 `ConfigBridge.publish()` 下发，诊断信息里能看到当前走哪条通道。

**② 黑屏：广告位识别词过宽，把主容器也 GONE 了**
旧库含 `ad_` / `_ad` / `banner` / `sponsor` 这类超短词，配合 hook
`View#setVisibility`，会把 `content` / `decor` / `coordinator` 等**整个内容容器**
设成 GONE → 打开 App 先黑屏，广告重新绘制又出现。
现在：
- 识别库换成完整片段（`ad_banner` / `splash_ad` / `tt_splash` …）
- 新增 `PROTECT_WORDS` 白名单 + 「子 View > 3 个 / DecorView / android.R.id.content 一律不隐藏」
- 只隐藏叶子或小子 View

**③ 闪退：吞调用 + 开屏图片广告拦不住**
- 旧版对 `startActivity` / `addView` / SDK `init` 直接 `setResult(null)`，
  其中 `ACTION_MAIN` / `LAUNCHER` 启动 Intent 也可能被误吞 → 黑屏 / 一进就崩。
  现在**默认完全不装载**所有会吞调用的规则（`STRONG_*`），
  需用户显式开「强拦截」；且加「MAIN/LAUNCHER 白名单」+「非 void 不拦」。
- 图里腾讯视频开屏是**图片/视频 + 右上角「跳过」按钮**，不走 WebView/Dialog，
  旧规则天然拦不住。新增 **自动跳过开屏**：hook `TextView#setText` 识别
  「跳过 / Skip / 跳过 5s」，自动 `performClick()`（去重、异步、不吞调用）。

### ★ 更强也安全的拦截（除开屏外）

规则 12 → **17 条**，新增：
- `auto_skip_splash` 自动点击开屏跳过按钮
- `webview_intercept` hook `shouldInterceptRequest` 返回空 `WebResourceResponse`
  （拦广告图片/JS 且不让 WebView 白屏黑屏）
- `block_ad_notify` 拦截含推广 / 立即下载文案的通知栏广告
- `trim_feed_ad` 隐藏信息流 / 推荐位广告条目
- `crash_guard` 包装目标 App 的崩溃处理器，**记录闪退堆栈**且原处理器照常执行

原有：广告位隐藏、挂载阶段隐藏、文案清理、GET/POST 请求拦截、悬浮广告、
弹窗、插屏 Activity、推荐位归零、SDK 初始化、Toast —— 全部加日志与兜底。

### 📋 拦截日志（应用内可看）

新增「拦截日志」页面，每条显示 **时间 / 应用名 / 包名 / 规则 / 动作 /
结果（✓成功 / ✗失败 / ⚠闪退 / ○跳过）/ 原因 / 详情**。
- 支持按结果筛选、刷新、清空、一键复制导出
- 失败原因写明「方法不存在或签名不匹配」「非 void 跳过」「安全模式未装载」等
- 闪退日志含目标 App 崩溃堆栈前 8 帧 + Hook 自身异常堆栈
- root 写 `/data/local/tmp/adcleaner/logs.jsonl`，无 root 走 `LogProvider`

### 🔄 在线识别库（不会一直是老版本）

- 新增仓库根 `rules.json`（**210+ 条**：SDK 类名 / 域名 / 资源 id / 文案 /
  开屏 Activity / 跳过文案 / 信息流 / SDK hooks / 保护白名单）
- 模块启动自动从 GitHub raw 拉取并缓存，与内置基线**合并**，不发版也能更新
- 设置页显示识别库版本与更新时间，可「立即更新」；KSU ▶ 执行 / WebUI 也能同步
- 在线库同样写入 root 全局目录，所有目标 App 进程实时生效

### 🔧 KSU 不显示「执行 / WebUI」按钮

根因：旧 `update-binary` 是 Magisk 模板，硬依赖
`/data/adb/magisk/util_functions.sh`。**KernelSU / APatch 没有这个文件**，
`require_new_magisk` 直接 `exit 1`，安装中断 → `action.sh` / `webroot` 根本没落地。
修复：
- 重写为**自包含安装器**：自己解压、自己复制、自己 chmod，四种 Root 方案通吃
- `action.sh` 改用通用 `#!/system/bin/sh`（KSU 没有 `/sbin/sh`）
- 新增 `service.sh` 每次开机自愈权限（应对 KSU 更新模块后丢可执行位）
- `module.prop` 加 `actionIcon` / `webuiIcon`，并补 `webroot/icon.png`
- `build-magisk.sh` 现在会自检这些文件，缺了直接报错
- WebUI 新增「立即自检并修复按钮」与「读取拦截日志」

### 🧹 覆盖更新 / 单图标 / 不出现两个 App

- 模块 App：`com.yuanbao.adcleaner.pro` + 固定签名，v3.0.0 直接覆盖 v2.1.0
- 定制版 LSP：`com.lyu323.lightclean.manager` + 固定签名，覆盖更新
- **定制版桌面两个图标的真因**：`manager/src/debug/AndroidManifest.xml`
  额外声明 `DemoActivity` 作为第二个 LAUNCHER，debug 构建合并后多一个图标。
  已改成空 manifest，只留一个启动入口
- 模块 App 启动 / KSU 刷入时静默 `pm uninstall` 旧包名
  `com.yuanbao.adcleaner`、`org.matrix.vector.manager`，桌面不再出现两份
- 设置页也有「一键清理旧版残留」

### 🔗 GitHub 同步与完整直链

- CI 现在一次产出 **APK + 刷写包 ZIP + 源码 ZIP** 并全部附到 Release
- Release 说明顶部自动生成 **三个完整直链表格**，另有识别库 / updateJson /
  配套管理器链接
- 根目录 `update.json`、`rules.json`、`DOWNLOAD.md` 均可直接访问

---

## v2.1.0（2026-11-30）· 归档

防闪退安全模式、应用分类（用户/系统/游戏）、诊断信息、KSU 按钮与
`updateJson` 更新、补装修复、POST 广告拦截。

## v2.0.0（2026-11-30）· 归档

换包名 + 固定签名解决安装冲突；应用内下载安装更新；预设 / 排除名单 / 配置备份 / 状态卡。

## v1.0.2（2026-11-30）· 归档

KSU ▶ 动作与 <> WebUI、150+ 全局特征、应用选择器、新手零配置。

## v1.0.1（2026-11-30）· 归档

修复刷写失败与配置不可读；挂载拦截、命中词扩展、CI 自动发布。

## v1.0.0（2026-11-30）· 归档

首个可用版本，6 条规则、自定义拦截、设置页、更新检查、CI 构建。
