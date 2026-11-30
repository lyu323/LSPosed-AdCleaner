# 更新日志

> 版本策略：每个版本对应独立 tag 与 Release，旧版本一律保留、不覆盖、不删除。
> v1.0.0 / v1.0.1 的 tag、Release、源码包均继续可用。

## v1.0.2（2026-11-30）

面向「小白零配置」与 KernelSU 体验的一版：

- **补齐模块列表功能（对应截图一）**
  - 新增 `action.sh`：KSU / Magisk 模块列表的 **▶ 动作按钮** 可用，自动检查 / 补装 APK 并打开设置页
  - 新增 `webroot/index.html`：KSU 的 **<> WebUI 按钮** 可用，自带图文说明页（深浅色自适应）
  - `build-magisk.sh` 增加必需文件自检，避免再刷出「缺文件」的包
- **全局功能，自动识别，不用手填（对应截图二）**
  - 新增 `core/GlobalRules.java`：内置 150+ 条广告特征，覆盖常见 SDK 类名、广告域名、资源 id、中英文文案、弹窗与推荐位特征
  - 新增 `SDK_HOOKS`：自动拦截已知广告 SDK 的初始化 / 加载方法，开箱即用
  - 规则数 7 → **10 条**：新增「拦截广告 SDK 页面」「隐藏悬浮广告」「跳过广告 SDK 加载」
  - 默认开启「应用到全部应用」与「全局特征库」，跳过系统关键进程，装好就生效
- **应用选择：既能全选也能逐个勾**
  - 新增 `AppPickerActivity`：自动列出已安装应用，支持搜索、全选、清空、反选、只看用户应用
  - 新增「打开 LSPosed 管理器」「复制包名清单」「恢复推荐设置」「一键开启全部规则」
  - 声明 `QUERY_ALL_PACKAGES`，Android 11+ 可列出全部应用
- **避免小白不会用**
  - 顶部三步引导卡，默认零配置
  - 作用域输入框不再是 `com.example.targetapp` 占位符，改由应用选择器生成
  - 自定义拦截 / 命中词扩展 / 作用域原文 / 调试日志收进「高级设置」，默认折叠
  - 移除写死的 `xposedscope`，作用域完全交给 LSPosed 管理器 + 模块内选择器
- 版本 v1.0.2 / versionCode 3；更新检查继续直连 Release APK

## v1.0.1（2026-11-30）· 已保留

- 修复刷写失败：新增 `magisk/` 刷写包模板与 `scripts/build-magisk.sh`
- 修复设置不生效隐患：新增 `core/PrefsBridge.java`，保存后把 `shared_prefs` 设为可读
- 修复误伤启动页：移除过宽的 `splash` 关键词
- 新增「阻止广告位挂载」规则（规则数 6 → 7）
- 新增「命中词扩展」；更新检查直连 APK；CI 打 tag 自动发 Release

## v1.0.0（2026-11-30）· 已保留

- 首个可用版本，规则驱动的 LSPosed 去广告 / 界面精简模块
- 内置 6 条可开关规则、自定义拦截、设置页、GitHub 更新检查、CI 自动构建

## 后续发版约定

1. 修改 `app/build.gradle` 顶部的 `appVersion` 和 `versionCode`
2. 在本文件补一条变更记录，推送到 `main`
3. 打新 tag（如 `v1.0.3`），CI 自动构建并发布带 APK 的 Release
4. 执行 `./scripts/build-magisk.sh <APK>` 生成刷写包并附到 Release
5. 模块内点「检查更新」即可直接下载新 APK
