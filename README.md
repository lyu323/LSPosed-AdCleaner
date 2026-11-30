# 轻净 · 广告精简（LSPosed 模块）

> 规则驱动的 LSPosed 去广告 / 界面精简模块：内置全局广告特征库、自动分类、安全模式防闪退、应用内更新、KSU 自动检测 GitHub 更新。
> 仓库：https://github.com/lyu323/LSPosed-AdCleaner

**当前 v2.1.0**：修好了闪退、KSU 按钮、补装失败、KSU 更新检测。

---

## 🔥 装不上 / 签名不一致

v2.0.0 起已修复：包名 `com.yuanbao.adcleaner.pro` + 随仓库分发的**固定签名**。
旧版（v1.x，`com.yuanbao.adcleaner`）**不用卸载**，直接装新版即可；设置页有「一键卸载旧版」。

⚠️ 换包名后请在 LSPosed 里**重新勾选模块 + 目标 App**，旧的灰显模块记录可长按删掉。

> 定制版 Manager 也遇到同样问题：见 [LSPosed-Vector-Custom](https://github.com/lyu323/LSPosed-Vector-Custom)，
> 已换独立包名 + 固定签名，不会与官方 `org.lsposed.manager` / 旧定制版冲突。

---

## 🛡 不再闪退（v2.1.0 重点）

之前部分 App 一进就崩，三个真因：

| 原因 | 修复 |
| --- | --- |
| `addView` 被 `setResult(null)`，View 树缺节点 → NPE | 照常挂载，只把子 View 设 `GONE` |
| SDK `init` 返回实例却被塞 null → 调用方崩 | 引擎检查返回类型，非 `void` 一律不拦 |
| `loadUrl` 误伤 `javascript:` / `file:` → WebView 白屏 | 只拦 `http/https` |

**安全模式默认开**：只做隐藏 / 文案清理，自动跳过所有吞调用规则。
预览效果不够再关安全模式或切「激进」预设。

**「没效果」自查**：设置页「诊断信息」一键复制包名、版本、签名、系统、架构、LSPosed 是否安装；
确认 LSPosed 里模块已启用且目标 App 已勾选，改完**重启目标 App**。

---

## 📱 应用分类自动识别

自动把应用分成 **用户 / 系统 / 游戏**（`ApplicationInfo.category` + `FLAG_IS_GAME` + 启动器 + 游戏关键词兜底）：

- 设置页一键选「全部 / 用户 / 游戏 / 用户+游戏」，**新装 App 自动归类**
- 应用选择器支持分类筛选、按类批量勾选 / 取消、分类计数
- Hook 侧用 `lpparam.appInfo` 实时判定，配置读不到也不会全量误伤

---

## 🔄 KSU / Magisk 里自动检测 GitHub 更新

- `module.prop` 带 **`updateJson`**，根目录 [`update.json`](update.json) 指向最新 Release 刷写包。
  KSU / Magisk 模块卡片会**自动比对 GitHub，有新版直接显示「更新」按钮**并可下载刷入。
- **▶ 执行**：探测新旧包名 → 已装就直接打开设置页；未装才补装，失败会打印 `pm install`
  的真实报错并把 APK 复制到 `/sdcard/Download/` 提示手动点装；顺手联网显示 GitHub 最新版本。
- **<> WebUI**：图文说明 + 「检查 GitHub 更新」按钮（走 KSU `ksu.exec`），显示本地/最新版本与刷写包直链。
- `customize.sh` 刷入后强制 `chmod 755 action.sh`/`webroot`，这就是之前 KSU 不显示按钮的原因；
  `scripts/build-magisk.sh` 现在会自检可执行位与 `updateJson`，缺了直接报错。

---

## 12 条规则

隐藏广告位 · 隐藏挂载中的广告位 · 清理广告文案 · 拦截 GET 广告请求 · 拦截 POST 广告请求 ·
屏蔽广告弹窗 · 跳过开屏插屏 · 拦截广告 SDK 页面 · 精简推荐位 · 隐藏悬浮广告 ·
跳过广告 SDK 加载 · **屏蔽广告 Toast**

内置 160+ 条特征：穿山甲 / Pangle、优量汇 / GDT、AdMob、百度、快手、Mintegral、IronSource、
AppLovin、Unity、Vungle、InMobi、Sigmob、AdColony、Tapjoy、Chartboost、Facebook Audience、
AdHub、果盟、有米、多盟、AdView、MoPub、ADX / SSP 等 SDK 类名、域名、资源 id、中英文文案。
不存在的类/方法自动跳过并写调试日志。

---

## 零配置 / 其他功能

- 顶部三步引导 + 状态三格 + 12 条带序号规则开关
- **三套预设**：极简 / 均衡 / 激进，与安全模式联动
- **排除名单**：全局生效时保护银行、支付类 App
- **配置备份**：设置 + 规则 + 分类导出 JSON 到剪贴板，换机粘贴导入
- **应用内更新**：应用内下载 APK（进度条）→ `FileProvider` 调起系统安装，不跳浏览器；失败自动回退
- 自定义拦截 / 命中词扩展 / 作用域原文 / 调试日志收在「高级设置」，默认折叠

---

## 交付物与版本

| 文件 | 用途 |
| --- | --- |
| `AdCleaner-v2.1.0.apk` | **主交付**：直接安装 |
| `AdCleaner-Magisk-v2.1.0.zip` | KSU / Magisk 刷入，带 ▶ / <> / ↑更新 |
| `LSPosed-AdCleaner-v2.1.0-source.zip` | 完整源码 |
| v2.0.0 / v1.0.2 / v1.0.1 / v1.0.0 的 tag、Release、附件 | **全部保留** |

一个版本一个独立 tag 与 Release，旧版不覆盖、不删除。

---

## 编译

JDK 17 + Android SDK 34。

```bash
./gradlew assembleDebug
./scripts/build-magisk.sh AdCleaner-v2.1.0.apk
```

推 `main` 自动构建；打 `v*` tag 自动发 Release 并镜像 APK 到 `downloads` 分支。
固定签名 `app/debug.keystore` 随仓库分发（开发用签名，不含私密凭证），CI 与本地签名一致。

---

## 说明

- 仅供个人设备学习研究与界面精简使用，请遵守目标应用条款与所在地法规
- 工程内不含任何访问令牌；更新检查访问公开仓库
- 许可证：MIT
