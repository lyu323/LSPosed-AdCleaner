# 更新日志

> 每个版本独立 tag 与 Release；v3.0.0 起两个 App 均为固定签名 + 固定包名，
> 新版**直接覆盖**旧版，不再新增第二个 App / 桌面图标，旧版本不再保留在设备上。
> GitHub 历史 tag 作为归档保留，方便对照；Release 一律只推最新并附完整直链。

## v3.1.0（2026-12-01）

### 🔥 用户实测日志反馈的四个真 bug，逐个修掉

**① 日志全是 `Android System WebView`，看不到用户应用 / 前台应用**
`HookLog` 之前用**静态变量** `pkg/appName` 记录归属，LSPosed 在系统 WebView
进程回调 `handleLoadPackage` 后把它覆盖成 `com.google.android.webview`，
于是腾讯视频界面里命中的 View（「看1个广告，即可畅享VIP内容」等）全被
记到 WebView 名下，用户以为「只拦了 google、没拦自己的 App」。

现在每条日志动态解析并落 **4 个身份字段**：
`inject`（LSPosed 注入包）/ `host`（命中 View 的真实宿主 Context）/
`fg`（前台应用）/ `proc+pid`。日志页优先显示 **host 应用名**，
并新增「按应用筛选」chips 与「作用域诊断」区，直接列出
「模块实际注入过哪些进程、哪些被排除」。

**② 闪退了但日志里没有**
之前 `crash_guard` 只 hook `Thread.setDefaultUncaughtExceptionHandler`，
App 若不主动设置（用系统默认 UEH）包装永远不生效；native 崩溃、
被系统回收、`System.exit` 更是完全不留痕。现在：
- **主动包装默认 UEH**（HookMain 里 `installDefaultCrashGuard`，带防递归标志）
- 崩溃写**独立小文件** `/data/local/tmp/adcleaner/crash/*.log`，
  `FileDescriptor.sync()` 强制落盘，不受 JSONL 轮转影响
- 新增 `exit_guard`：记录 `killProcess` / `System.exit` / `Runtime.halt`，
  区分「闪退」与「App 主动结束」
- **进程存活心跳**：下次启动发现上次未正常结束，补一条
  「疑似异常退出（含 native 崩溃 / 系统回收 / 手动强停）」诊断
- 日志页会**合并读取独立崩溃文件**，且读轮转的 `.old`
- 失败 / 闪退**不限流**（之前 3s 全局限流会吞掉关键日志）

**③ `auto_skip_splash` 失败「跳过按钮不可点击（无 OnClickListener）」**
（日志：`com.tencent.qqlive · text=跳过 · android.widget.TextView`）
之前只调一次 `v.performClick()`，`isClickable()==false` 就判失败；
而且**失败也加入去重集合** → 一次失败后永远不再重试，开屏广告自然没效果。

现在是四级点击 + 重试：
1. 自身 `performClick`
2. **父链 6 层**找 clickable 祖先 `performClick`
3. **反射** `mListenerInfo.mOnClickListener` / `mOnTouchListener` 直接触发
4. 构造 `MotionEvent` DOWN/UP 走 `dispatchTouchEvent` 模拟点击

失败后 **200ms / 700ms / 1500ms 共 3 次延时重试**，只有成功才去重。
新增**无文字跳过按钮**识别（`skip` / `tt_splash_skip` / `iv_skip` 等资源 id）、
**倒计时文案**（「5s后跳过」）、`setText(CharSequence, BufferType)` 双签名。

**④ 部分没效果 / 闪退的隐形诱因：文案被误清**
日志里「去广告」「点击查看详情」被 `filter_ad_text` 清成空白 ——
这些是**功能按钮文案**，清空会让按钮变白、点击区域错位，个别 App 甚至
因文案对象被置空抛 NPE。现在：
- 新增 `text_strong`：只有明确推广句（看1个广告 / 即可畅享 / 立即下载…）才清
- 新增 `text_protect`：去广告 / 跳过 / 关闭 / VIP / 查看详情 等一律保护
- 保护命中会写一条 `○跳过` 日志，原因写明「按钮/功能文案已保护」

### ★ 新增功能与规则（17 → 20 条）

- `hide_splash_ad` 开屏广告容器整块隐藏（只动子 View，不动根布局）
- `block_ad_deeplink` 拦截 `tbopen://` / `taobao://` / `market://` 等广告拉起（强拦截，默认关）
- `exit_guard` 进程退出诊断
- 日志页：**自动 4s 刷新**、按应用筛选 chips、作用域诊断、
  **导出为 txt 文件**（不只是剪贴板）、`◆诊断` 筛选、宿主/前台/注入包三行展示
- 设置页新增「仅前台应用生效」「Hook 系统 WebView 进程（默认关）」
  两个开关；诊断信息同步显示
- 在线识别库升级 `2026.12.01-2`，新增 `text_strong` / `text_protect` / `skip_ids`
  三组，共 **288 条**特征，启动自动拉取
- 系统 WebView 默认加入保护名单（可在设置里显式开启），
  不再让 WebView 进程刷屏干扰日志

---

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
