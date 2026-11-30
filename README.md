# 轻净 · 广告精简（LSPosed 模块）

> 开箱即用的规则驱动 LSPosed 去广告 / 界面精简模块。
> 内置全局广告特征库，自动识别，不用手填类名 / 域名 / 包名。
> 仓库：https://github.com/lyu323/LSPosed-AdCleaner

**v1.0.2**：补齐 KernelSU 模块按钮、全局自动识别、应用勾选，默认零配置。

---

## ⚠️ 先读：怎么装

**LSPosed 模块本质是 APK，直接安装即可，不需要刷任何东西。**

| 现象 | 原因 | 解决 |
| --- | --- | --- |
| 刷写失败 `specified file not found in archive` | 拿去刷的是源码工程 zip，没有 `META-INF/.../update-binary` | 装 `AdCleaner-v1.0.2.apk`；想刷入就用 `AdCleaner-Magisk-v1.0.2.zip` |
| 模块页「空空如也」 | 没装 APK（刷 zip 不会装 APK） | 装上 APK；顺手检查顶部筛选标签切回「全部」 |

**三步生效**
1. 安装 `AdCleaner-v1.0.2.apk`
2. LSPosed 管理器 → 模块 → 勾选「轻净 · 广告精简」→ **勾选目标 App 作用域**
3. 强制停止并重新打开目标 App

> 作用域是**两层**：LSPosed 管理器决定「模块注入到哪些进程」，模块内开关决定「注入后是否放行」。
> 只开模块里的「应用到全部」不够，管理器里也必须勾选。设置页有「打开 LSPosed 管理器」一键直达。

---

## KernelSU / Magisk 模块按钮（v1.0.2 补齐）

刷写包现在和 Zygisk Next 一样有两个按钮：

| 按钮 | 由谁提供 | 作用 |
| --- | --- | --- |
| **▶ 动作** | `action.sh` | 检查 / 补装 APK，并直接打开模块设置页 |
| **<> WebUI** | `webroot/index.html` | 打开自带图文说明页（深浅色自适应，纯静态不联网） |

包内结构由 `scripts/build-magisk.sh` 生成并自检，缺文件会直接报错，不再刷出坏包。

---

## 全局功能：自动识别，不用手填

`core/GlobalRules.java` 内置 **150+ 条特征**，默认全部启用：

- **SDK 类名**：穿山甲 / Pangle、优量汇 / GDT、AdMob、百度、快手、Mintegral、IronSource、AppLovin、Unity Ads、Vungle、InMobi、Sigmob、AdColony、Tapjoy、Chartboost、Facebook Audience …
- **广告域名**：doubleclick、googlesyndication、gdt.qq.com、pangle、bytedance、mbridge、ironsource、applovin、unityads、`/ad/`、`ads.` …
- **资源 id**：`ad_`、`banner`、`sponsor`、`ad_container`、`splash_ad` …
- **文案**：中英文广告词（广告 / 推广 / sponsored / install now …）
- **SDK 方法**：自动拦截已知 SDK 的 `init` / `loadAd` / `initialize` 等入口

全部是「关键词特征 + 界面隐藏 / 请求跳过」，不改任何 APK 文件。

### 10 条可开关规则

隐藏广告位 · 阻止广告位挂载 · 清理广告文案 · 拦截广告请求 · 屏蔽广告弹窗 ·
跳过开屏插屏 · 拦截广告 SDK 页面 · 精简推荐位 · 隐藏悬浮广告 · 跳过广告 SDK 加载

命中词统一小写并缓存；不存在的类 / 方法自动跳过并写调试日志，不影响其它规则。

---

## 应用选择：全部 or 逐个

设置页「让哪些 App 生效」：

- **应用到全部应用**（默认开）：自动识别，跳过 `android` / systemui / phone 等系统关键进程
- **逐个选择应用**：自动列出已安装应用，支持搜索、全选、清空、反选、只看用户应用
- **复制包名清单**：把选中的包名复制到剪贴板
- **恢复推荐设置**：一键回到零配置状态
- **一键开启全部规则**：不用逐条点

> Android 11+ 通过 `QUERY_ALL_PACKAGES` 列全应用；这是侧载模块，不受应用商店权限政策影响。

---

## 避免小白不会用

- 顶部三步引导卡，写明「装 APK → LSPosed 勾选 → 重启」
- 默认开启全局模式 + 内置特征库，**装好不用填任何东西**
- 作用域输入框不再是 `com.example.targetapp` 占位符，由应用选择器生成
- 自定义拦截 / 命中词扩展 / 作用域原文 / 调试日志收进「高级设置」，默认折叠
- 移除写死的 `xposedscope`，推荐作用域不再误导

---

## 交付物与版本

| 文件 | 用途 |
| --- | --- |
| `AdCleaner-v1.0.2.apk` | **主交付**：直接安装 |
| `AdCleaner-Magisk-v1.0.2.zip` | 可选：KSU / Magisk 本地刷入，带 ▶ / <> 按钮 |
| `LSPosed-AdCleaner-v1.0.2-source.zip` | 完整 Android Studio 源码 |
| v1.0.1 / v1.0.0 的 tag、Release、源码包 | **全部保留** |

版本策略：一个版本一个独立 tag 与 Release，旧版不覆盖、不删除。

---

## 工程结构

```
LSPosed-AdCleaner/
├── app/src/main/java/com/yuanbao/adcleaner/
│   ├── HookMain.java                 # 入口
│   ├── core/
│   │   ├── GlobalRules.java          # ★ 内置全局特征库
│   │   ├── AdRules.java              # ★ 规则表
│   │   ├── RuleEngine.java           # ★ 引擎
│   │   ├── ModPrefs.java             # 配置读取
│   │   ├── PrefsBridge.java          # 配置可读性修复
│   │   ├── Rule.java / L.java
│   │   └── …
│   └── ui/
│       ├── MainActivity.java         # 设置页
│       ├── AppPickerActivity.java    # ★ 应用选择器
│       ├── AppAdapter.java / AppInfo.java
│       └── UpdateChecker.java
├── magisk/
│   ├── META-INF/com/google/android/update-binary
│   ├── module.prop / customize.sh
│   ├── action.sh                     # ★ ▶ 动作按钮
│   └── webroot/index.html            # ★ <> WebUI
├── scripts/build-magisk.sh
├── .github/workflows/build.yml       # 推代码构建；打 v* tag 自动发 Release 附 APK
├── CHANGELOG.md / LICENSE / README.md
```

---

## 编译与构建

环境：Android Studio（Koala 及以上）或 JDK 17 + Android SDK 34。

```bash
./gradlew assembleDebug
./scripts/build-magisk.sh AdCleaner-v1.0.2.apk
```

- 推送 `main`：Actions 自动构建 APK
- 打 `v*` tag：自动创建 Release 并附上 APK，模块内「检查更新」直接下载
- 若 `de.robv.android.xposed:api:82` 拉不下来：把 `api-82.jar` 放 `app/libs/`，切换 `build.gradle` 里的 `compileOnly` 注释

---

## 常见问题

**Q：设置了没效果？**
LSPosed 里模块启用 + 目标 App 勾选；设置页点「打开 LSPosed 管理器」核对；打开调试日志看 `生效 -> 包名`；改完重启目标 App。

**Q：界面被误伤？**
关掉对应规则，或点「恢复推荐设置」。「屏蔽广告弹窗」「精简推荐位」默认关就是为了防误伤。

**Q：`Hook 跳过 xxx` 很多？**
正常。规则是通用匹配，目标 App 里不存在的类会被跳过。

---

## 说明

- 仅供个人设备上的学习研究与界面精简使用，请遵守目标应用条款与所在地法规
- 工程内不含任何访问令牌；更新检查访问公开仓库，无需凭证
- 许可证：MIT
