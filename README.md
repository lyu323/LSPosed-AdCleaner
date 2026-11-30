# 轻净 · 广告精简（LSPosed 模块）

> 开箱即用的规则驱动 LSPosed 去广告 / 界面精简模块。
> 内置全局广告特征库，自动识别，不用手填类名 / 域名 / 包名。
> 仓库：https://github.com/lyu323/LSPosed-AdCleaner

**v2.0.0 修复了「装不上」**：新包名 + 固定签名，旧版不用卸载也能直接装。

---

## 🔥 先读：装不上 / 签名不一致怎么办

如果你看到：

```
安装失败，与已安装 APK 签名不一致
INSTALL_FAILED_UPDATE_INCOMPATIBLE:
Existing package com.yuanbao.adcleaner signatures do not match newer version
```

或者 vivo 提示「软件包与现有软件包存在冲突 / 开发者签名有异常」——**不是你操作错了，是之前构建的问题**：

之前每次 GitHub Actions 都是全新 runner，AGP 自动生成的 `debug.keystore` 每次都不同，
导致 v1.0.0 / v1.0.1 / v1.0.2 两两签名不一致，Android 不允许不同签名的同包名应用覆盖安装。

**v2.0.0 的修复**

| 改动 | 效果 |
| --- | --- |
| 包名 `com.yuanbao.adcleaner` → `com.yuanbao.adcleaner.pro` | 旧版装着的设备**不用先卸载**，直接装新版，两个包不冲突 |
| 随仓库分发 `app/debug.keystore`，debug/release 显式指定 | 此后所有版本签名一致，可正常覆盖升级，永不再冲突 |
| 设置页「一键卸载旧版」 | 装完顺手清理旧包与旧模块记录 |

> 这是**开发用签名**，不是私密凭证，提交到仓库正是为了让 CI 和本地签名一致。
> ⚠️ 换包名后请在 LSPosed 里**重新勾选模块和作用域**，旧模块记录可删掉。

**三步生效**：装 APK → LSPosed 勾选模块 + 目标 App → 重启目标 App。
作用域是两层，管理器里也必须勾选，模块内「应用到全部」不能代替。

---

## 功能一览（11 条规则）

隐藏广告位 · 阻止广告位挂载 · 清理广告文案 · 拦截广告请求 · **拦截 POST 广告请求** ·
屏蔽广告弹窗 · 跳过开屏插屏 · 拦截广告 SDK 页面 · 精简推荐位 · 隐藏悬浮广告 · 跳过广告 SDK 加载

- **内置 160+ 条广告特征**：穿山甲 / Pangle、优量汇 / GDT、AdMob、百度、快手、Mintegral、IronSource、AppLovin、Unity、Vungle、InMobi、Sigmob、AdColony、Tapjoy、Chartboost、Facebook Audience、AdHub、果盟、有米、多盟、AdView、MoPub、ADX / SSP 等 SDK 类名、域名、资源 id、中英文文案
- 全部是「关键词特征 + 界面隐藏 / 请求跳过」，不改任何 APK 文件
- 不存在的类 / 方法自动跳过并写调试日志，不影响其它规则

---

## 应用内更新（不跳浏览器）

设置页「应用内更新」：

1. 请求 `releases/latest`，与 `APP_VERSION` 比对
2. 有新版本时点「应用内下载并安装」→ 应用内下载 APK，**实时进度条**（百分比 + MB）
3. 下载到应用私有目录，通过 `FileProvider` 交给系统安装器，全程不离开模块 App
4. 下载失败自动回退到浏览器，并把失败原因写在界面上

声明了 `REQUEST_INSTALL_PACKAGES`；部分国产 ROM 仍会弹自己的安装确认框，属正常。

---

## 给小白的零配置设计

- 顶部三步引导卡 + 状态三格（规则启用数 / 生效范围 / 识别特征数）
- 默认「应用到全部应用」+「全局特征库」，装好不用填任何东西
- **一键预设**：极简（基础 4 条）/ 均衡（推荐默认）/ 激进（全开）
- **排除名单**：全局生效时也能勾选不生效的 App，保护银行 / 支付类
- **配置备份**：全部设置 + 规则开关导出 JSON 到剪贴板，换机粘贴导入
- 应用选择器支持搜索、全选、清空、反选、只看用户应用
- 自定义拦截 / 命中词扩展 / 作用域原文 / 调试日志收进「高级设置」，默认折叠

---

## KernelSU / Magisk 按钮

| 按钮 | 文件 | 作用 |
| --- | --- | --- |
| **▶ 动作** | `magisk/action.sh` | 检查 / 补装 APK、打开设置页、提示清理旧版 |
| **<> WebUI** | `magisk/webroot/index.html` | 图文说明页，深浅色自适应，纯静态不联网 |

`scripts/build-magisk.sh` 会自检必需文件，缺了直接报错，不再刷出坏包。

---

## 交付物与版本

| 文件 | 用途 |
| --- | --- |
| `AdCleaner-v2.0.0.apk` | **主交付**：直接安装 |
| `AdCleaner-Magisk-v2.0.0.zip` | 可选：KSU / Magisk 本地刷入 |
| `LSPosed-AdCleaner-v2.0.0-source.zip` | 完整源码工程 |
| v1.0.2 / v1.0.1 / v1.0.0 的 tag、Release、附件 | **全部保留** |

一个版本一个独立 tag 与 Release，旧版不覆盖、不删除。

---

## 工程结构

```
LSPosed-AdCleaner/
├── app/
│   ├── build.gradle               # 固定签名 + applicationId com.yuanbao.adcleaner.pro
│   ├── debug.keystore             # ★ 随仓库分发的开发签名
│   └── src/main/
│       ├── AndroidManifest.xml    # FileProvider / REQUEST_INSTALL_PACKAGES / QUERY_ALL_PACKAGES
│       ├── res/xml/file_paths.xml
│       └── java/com/yuanbao/adcleaner/
│           ├── HookMain.java
│           ├── core/  GlobalRules / AdRules / RuleEngine / ModPrefs / PrefsBridge …
│           └── ui/    MainActivity / AppPickerActivity / UpdateChecker / ApkInstaller …
├── magisk/                        # update-binary / customize.sh / action.sh / webroot
├── scripts/build-magisk.sh
├── .github/workflows/build.yml    # 推代码构建；打 v* tag 自动发 Release 并镜像 APK
├── CHANGELOG.md / LICENSE / README.md
```

---

## 编译

环境：JDK 17 + Android SDK 34。

```bash
./gradlew assembleDebug
./scripts/build-magisk.sh AdCleaner-v2.0.0.apk
```

- 推 `main`：Actions 自动构建
- 打 `v*` tag：自动创建 Release、附 APK、镜像到 `downloads` 分支
- 若 `de.robv.android.xposed:api:82` 拉不下来：把 `api-82.jar` 放 `app/libs/`，切换 `build.gradle` 里的 `compileOnly` 注释

---

## 常见问题

**Q：装不上 / 签名不一致？** → 直接装 v2.0.0，不用卸载旧版；装完可在设置页一键卸载旧版。

**Q：装了新版但没效果？** → 包名变了，LSPosed 里要重新勾选模块 + 目标 App；重启目标 App。

**Q：界面被误伤？** → 切「极简」预设或关掉对应规则；「屏蔽广告弹窗」「精简推荐位」默认关就是为了防误伤。

**Q：应用内下载没反应？** → 检查网络；失败会自动出现「改用浏览器下载」按钮。

---

## 说明

- 仅供个人设备上的学习研究与界面精简使用，请遵守目标应用条款与所在地法规
- 工程内不含任何访问令牌；更新检查访问公开仓库，无需凭证
- 许可证：MIT
