# 轻净 · 广告精简（LSPosed 模块）

> 规则驱动的 LSPosed 去广告 / 界面精简模块：自动跳过开屏、在线识别库、Root 全局配置、拦截日志、KSU 自动检测 GitHub 更新。
> 仓库：https://github.com/lyu323/LSPosed-AdCleaner

**当前 v3.2.0**

**v3.2.0 修复（强拦截导致黑屏 / 广告延迟弹出）**：
- 7 条「吞方法调用」强拦截规则默认关闭，安全护栏强制生效：只记录不拦截，SDK 初始化与启动跳转绝不再被吞
- 过滤 LSPosed 的 WebView 寄生包回调，同进程规则只装载一次，日志归属不再错乱
- 新增开屏延迟巡检（300/1000/2200/4000ms）处理异步广告、父卡片隐藏、大布局保护
- 在线库 sdk_hooks 类名大小写修复（之前被统一小写导致 15 条 SDK Hook 全失效）
- 日志改异步批量写入，消除启动期主线程 fsync 卡顿；Hook 点缺失聚合为一条诊断
- 首页「一键修复」按钮 + 日志页「实际拦截命中」统计：根治「没效果 / 黑屏 / 闪退 / KSU 没按钮 / 桌面两个图标」。

**v3.1.0 本轮修复（来自实测日志）**：
- 日志不再全标 `Android System WebView`：动态解析 **宿主应用 / 前台应用 / 注入包**，日志页按应用筛选 + 作用域诊断
- 开屏跳过失败「无 OnClickListener」：四级点击（自身→父链→反射 listener→触摸模拟）+ 3 次重试 + 无字按钮按 id 识别
- 闪退没日志：主动包装默认 UEH + 独立崩溃文件强制落盘 + 进程退出心跳 + 读轮转日志
- 「去广告 / 点击查看详情」被误清成空白：新增强特征词与按钮文案白名单
- 新增开屏容器隐藏、广告 deeplink 拦截、进程退出诊断；在线库 348 条

---

## ⬇️ 直接下载（v3.2.0 最新版）

| 文件 | 用途 | 完整直链 |
| --- | --- | --- |
| **AdCleaner-v3.2.0.apk** | 模块 App，覆盖安装 | https://github.com/lyu323/LSPosed-AdCleaner/releases/download/v3.2.0/AdCleaner-v3.2.0.apk |
| **AdCleaner-Magisk-v3.2.0.zip** | KSU / Magisk 刷写包 | https://github.com/lyu323/LSPosed-AdCleaner/releases/download/v3.2.0/AdCleaner-Magisk-v3.2.0.zip |
| LSPosed-AdCleaner-v3.2.0-source.zip | 完整源码 | https://github.com/lyu323/LSPosed-AdCleaner/releases/download/v3.2.0/LSPosed-AdCleaner-v3.2.0-source.zip |

配套管理器「轻净 LSPosed」：https://github.com/lyu323/LSPosed-Vector-Custom/releases/latest
更多链接见 [DOWNLOAD.md](DOWNLOAD.md)。

> 两个 App 均**固定签名 + 固定包名**，新版直接覆盖旧版，不保留旧版本、
> 不会出现两个 App / 两个桌面图标。GitHub 历史 tag 仅作归档。

---

## 🔥 为什么之前「还是没效果」

三个叠加真因，v3.0.0 全修：

| 真因 | 表现 | 修复 |
| --- | --- | --- |
| `XSharedPreferences` 在 Android 11+ 跨进程读不到模块 App 配置 | 设置页改了完全没用，Hook 一直跑默认值 | Root 全局 JSON `/data/local/tmp/adcleaner/config.json` 为主通道，Provider + XSP 兜底 |
| 识别词过宽（`ad_` / `banner`）hook `View#setVisibility` 把主容器设成 GONE | 打开先黑屏，广告重绘又出现 | 完整片段词 + `PROTECT_WORDS` 白名单 + 大容器 / DecorView 一律不隐藏 |
| 对 `startActivity` / `addView` / SDK init `setResult(null)` | 部分 App 一进就崩 | 默认**完全不装载**吞调用规则；强拦截需显式开启，且跳过 MAIN/LAUNCHER、非 void 不拦 |

**开屏图片广告**（腾讯视频「淘宝闪购」那类）不走 WebView/Dialog，旧规则天然拦不住。
新增 `auto_skip_splash`：识别「跳过 / Skip / 跳过 5s」按钮并自动点击。

---

## 📋 拦截日志

设置页「查看拦截日志」：时间 / **应用名** / **包名** / 规则 / 动作 /
**结果（✓成功 / ✗失败 / ⚠闪退 / ○跳过）** / **原因** / 详情。
支持筛选、刷新、清空、复制导出；闪退日志含目标 App 崩溃堆栈与 Hook 异常。

---

## 🔄 在线识别库（不会一直是老版本）

仓库根 [`rules.json`](rules.json) 含 **348+ 条**特征（SDK 类名 / 域名 / 资源 id /
文案 / 开屏 Activity / 跳过文案 / 信息流 / SDK hooks / 保护白名单）。
模块启动自动从 GitHub raw 拉取并与内置基线合并，**不发版也能更新**；
设置页、KSU ▶ 执行、WebUI 均可手动同步。

---

## 🛡 22 条规则

自动跳过开屏 · WebView 资源拦截 · 通知栏广告 · 信息流隐藏 · 闪退日志 ·
隐藏广告位 · 挂载阶段隐藏 · 文案清理 · GET/POST 请求拦截 · 悬浮广告 ·
弹窗 · 插屏 Activity · 推荐位归零 · SDK 初始化 · Toast。

默认只做**隐藏小 View / 自动点跳过 / 返回空资源**，绝不吞调用。
「强拦截」需手动开启，且带 MAIN/LAUNCHER 白名单与非 void 保护。

---

## 🔧 KSU 没有「执行 / WebUI」按钮

旧 `update-binary` 依赖 Magisk 专有 `util_functions.sh`，KSU 没有 → 安装中断，
`action.sh` / `webroot` 没落地。现在：
- **自包含安装器**：自己解压复制 chmod，KSU / KSU-Next / APatch / Magisk 通吃
- `action.sh` 用通用 `#!/system/bin/sh`
- `service.sh` 每次开机自愈权限
- `module.prop` 带 `actionIcon` / `webuiIcon` / `updateJson`
- WebUI 可「立即自检并修复按钮」「读取拦截日志」

刷完**重启一次**让 KSU 刷新模块列表。

---

## 其他功能

- **分类自动识别**：用户 / 系统 / 游戏，新装 App 自动归类，可全选或按类批量
- **三套预设**：极简 / 均衡 / 激进，与强拦截联动
- **排除名单**、**配置备份**（JSON 剪贴板）、**诊断信息**（含配置通道与识别库版本）
- **应用内更新**：进度条下载 → `FileProvider` 调起安装，失败回退浏览器
- **覆盖更新**：固定签名 + 固定包名；启动时静默卸载旧包名残留

---

## 编译

JDK 17 + Android SDK 34。

```bash
./gradlew assembleDebug
./scripts/build-magisk.sh AdCleaner-v3.2.0.apk
```

推 `main` 自动构建；打 `v*` tag 自动产出 APK + ZIP + 源码并发布 Release（附完整直链）。

---

## 说明

- 仅供个人设备学习研究与界面精简使用，请遵守目标应用条款与所在地法规
- 工程内不含任何访问令牌；更新检查访问公开仓库
- 许可证：MIT
