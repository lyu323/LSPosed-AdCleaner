# 更新日志

> 每个版本对应独立 tag 与 Release，旧版本一律保留、不覆盖、不删除。
> v1.0.0 / v1.0.1 / v1.0.2 / v2.0.0 的 tag、Release、附件均继续可用。

## v2.1.0（2026-11-30）

### 修复：部分 App 打开就闪退 / 模块没效果

复盘到的三个真因，全部修掉：

- **`addView` 被 `setResult(null)`**：View 没进父容器，App 后续 `getParent()` / `findViewById` 直接 NPE。
  现在照常挂载，只把子 View 设为 `GONE`，View 树完整。
- **SDK `init` 返回实例却被塞 null**：调用方拿到 null 必崩。现在引擎检查
  `param.method.getReturnType()`，非 `void` 一律不拦；自定义规则同样受保护。
- **`WebView.loadUrl` 误伤 `javascript:` / `file:`**：现在只拦 `http/https`。
- 新增 **安全模式（默认开）**：安全模式下只做「隐藏 / 文案清理」这类改参数操作，
  自动跳过所有会吞调用的规则（URL / Intent / Dialog / SDK / Toast / 推荐位）。
  想要强拦截再手动关掉，或切「激进」预设。
- `HookMain` 入口加兜底 catch，任何异常都不会让目标 App 崩。
- 设置页新增 **诊断信息**（包名 / 版本 / 签名 / 系统 / 架构 / 管理器是否安装），一键复制，排查「没效果」很快。

### 新增：应用分类自动识别

- 自动把已安装应用分成 **用户 / 系统 / 游戏**
  （`ApplicationInfo.category`、`FLAG_IS_GAME`、启动器列表 + 游戏关键词兜底）
- 设置页一键选「全部 / 用户 / 游戏 / 用户+游戏」，**新装 App 自动归类**，不用重新勾
- 应用选择器加分类筛选、按类批量勾选 / 取消、分类计数
- Hook 侧用 `lpparam.appInfo` 实时判定分类，配置读不到也不会全量误伤

### 修复：KSU 没有 ▶ / <> 按钮、补装失败

- `customize.sh` 刷入后强制 `chmod 755 action.sh` 与 `webroot`；
  `build-magisk.sh` 现在会自检可执行位，缺了直接报错
- `action.sh` 重写：
  - 先探测新旧包名，**已装就不再盲目 `pm install`**
  - 补装失败打印 `pm install` 的**真实 stderr**（之前吞进 `/dev/null`），
    并把 APK 复制到 `/sdcard/Download/` 提示手动点装，绕开 vivo 后台安装拦截
  - 优先打开 `.pro` 新包设置页，不再对着旧包名报「打开失败」
  - 顺手联网查 GitHub 最新 Release，直接在 KSU 执行结果里显示是否有新版
- 新增 **`module.prop` 的 `updateJson` + 根目录 `update.json`**：
  KSU / Magisk 模块卡片会**自动比对 GitHub、有新版就显示「更新」按钮并直接下载刷入**
- WebUI 新增「检查 GitHub 更新」按钮（走 KSU `ksu.exec`），显示本地/最新版本与刷写包直链

### 其他

- 规则 11 → **12 条**：新增「屏蔽广告 Toast」（默认关）
- 预设与安全模式联动：极简/均衡 = 安全开，激进 = 安全关 + 全开
- 配置备份字段补上 `safe_mode` 与 `scope_categories`
- UI 新增「防闪退 / 分类 / 诊断」整合卡片

## v2.0.0（2026-11-30）· 已保留

**修复装不上**：换包名 `com.yuanbao.adcleaner.pro` + 随仓库分发的固定签名，
旧版不用卸载即可安装；应用内下载安装更新；预设 / 排除名单 / 配置备份 / 状态卡。

## v1.0.2（2026-11-30）· 已保留

KSU ▶ 动作与 <> WebUI、150+ 全局特征、应用选择器、新手零配置。

## v1.0.1（2026-11-30）· 已保留

修复刷写失败与配置不可读；挂载拦截、命中词扩展、CI 自动发布。

## v1.0.0（2026-11-30）· 已保留

首个可用版本，6 条规则、自定义拦截、设置页、更新检查、CI 构建。
