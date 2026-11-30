# 轻净 · 广告精简（LSPosed 模块）

> 规则驱动的 LSPosed 去广告 / 界面精简模块。带设置页、作用域限定、调试日志与 GitHub 更新检查。
> 仓库：https://github.com/lyu323/LSPosed-AdCleaner

**v1.0.1 已修复「刷写失败 / 模块空空如也」**，并附可直接安装的 APK 与可刷写的模块包。

---

## ⚠️ 先读：怎么装（两张报错截图的原因）

**LSPosed 模块本质是一个 APK，不是刷写包。正确做法是直接安装 APK。**

| 你遇到的现象 | 原因 | 现在怎么解决 |
| --- | --- | --- |
| 刷写失败 `Error code: 1` / `specified file not found in archive` | 拿去刷的是 **源码工程 zip**，里面没有 `META-INF/com/google/android/update-binary`，刷写工具找不到安装脚本 | 直接装 `AdCleaner-v1.0.1.apk`；若确实想用管理器本地刷入，改用 `AdCleaner-Magisk-v1.0.1.zip` |
| 模块页「空空如也」 | 还没有安装任何 LSPosed 模块 APK（刷 zip 不会装 APK） | 装上 APK 后，模块页就会出现；另外检查顶部筛选标签是否误选了某个分类，切回「全部」 |

**最简三步**

1. 安装 `AdCleaner-v1.0.1.apk`
2. LSPosed 管理器 → 模块 → 勾选「轻净 · 广告精简」→ **勾选目标 App 作用域**
3. 强制停止并重新打开目标 App

> 刷写包里的 `customize.sh` 会自动 `pm install` APK，但它只是兼容路径，**不能代替在 LSPosed 里启用模块和勾选作用域**。

---

## 功能一览（7 条可开关规则）

| 能力 | 说明 |
| --- | --- |
| 隐藏广告位 | 按 View 资源 id 名识别 Banner / 推广位，强制 `GONE`（带 id 缓存） |
| 阻止广告位挂载 | v1.0.1 新增：`ViewGroup.addView` 阶段直接拦下，补上只改 visibility 的盲区 |
| 清理广告文案 | `TextView.setText` 命中广告词时置空 |
| 拦截广告请求 | `WebView.loadUrl` 命中广告域名时跳过 |
| 屏蔽广告弹窗 | 类名含广告特征的 `Dialog.show` 拦掉（默认关） |
| 跳过开屏插屏 | 拦截跳往广告 Activity 的 `Intent`（v1.0.1 修掉误伤启动页） |
| 精简推荐位 | 推荐流 Adapter 的 `getItemCount` 归零（默认关，可能误伤） |
| 命中词扩展 | 设置页追加 id / 域名 / 文案关键词，对全部规则生效，不用改代码 |
| 自定义拦截 | 设置页填 `类名#方法名`，无需重新编译 |
| 作用域限定 | manifest 推荐作用域 + 设置页包名白名单双重限定 |
| 调试日志 | 开关控制，命中记录输出到 LSPosed 日志 |
| 更新检查 | 读本仓库 latest Release，有新版本直接下载 APK |
| 界面 | Material 卡片式设置页，深浅色自适应 |

---

## 交付物与版本

| 文件 | 用途 |
| --- | --- |
| `AdCleaner-v1.0.1.apk` | **主交付**：直接安装到设备 |
| `AdCleaner-Magisk-v1.0.1.zip` | 可选：Magisk / KernelSU / APatch 本地刷入，自动装 APK |
| `LSPosed-AdCleaner-v1.0.1-source.zip` | 完整 Android Studio 源码工程 |
| `LSPosed-AdCleaner-v1.0.0-source.zip` | **保留的旧版**源码快照 |

版本策略：**每个版本一个独立 tag 与 Release，旧版本不覆盖、不删除**。
`v1.0.0` 的 tag、Release、源码包继续可用；`v1.0.1` 为新增版本。

---

## 工程结构

```
LSPosed-AdCleaner/
├── app/
│   ├── build.gradle                 # AGP 8.5.2 / JDK 17 / minSdk 27 / versionCode 2
│   └── src/main/
│       ├── AndroidManifest.xml      # xposedmodule / xposedscope 声明
│       ├── assets/xposed_init       # 入口类
│       ├── java/com/yuanbao/adcleaner/
│       │   ├── HookMain.java        # IXposedHookLoadPackage 入口
│       │   ├── core/
│       │   │   ├── Rule.java        # 规则数据结构
│       │   │   ├── AdRules.java     # ★ 规则表，加功能改这里
│       │   │   ├── RuleEngine.java  # ★ 引擎，一般不用动
│       │   │   ├── ModPrefs.java    # XSharedPreferences 读取 + 扩展词
│       │   │   ├── PrefsBridge.java # ★ 修复：让配置对 Hook 侧可读
│       │   │   └── L.java           # 日志
│       │   └── ui/
│       │       ├── MainActivity.java
│       │       └── UpdateChecker.java
│       └── res/                     # 布局 / 颜色 / 主题 / 图标
├── magisk/                          # ★ 可刷写模块包模板
│   ├── META-INF/com/google/android/update-binary   # Magisk 官方 module_installer.sh
│   ├── META-INF/com/google/android/updater-script
│   ├── module.prop
│   └── customize.sh
├── scripts/build-magisk.sh          # 把 APK 打成刷写 zip
├── .github/workflows/build.yml      # 推代码构建；打 v* tag 自动发 Release 附 APK
├── CHANGELOG.md
├── LICENSE                          # MIT
└── README.md
```

---

## 编译与构建

环境：Android Studio（Koala 及以上）或 JDK 17 + Android SDK 34。

```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

- 推送到 `main`：Actions 自动构建，Artifacts 里可下载 APK
- 打 `v*` tag：Actions 自动构建并**创建对应 Release、附上 APK**，模块内更新检查即可直接下载
- 生成刷写包：`./scripts/build-magisk.sh AdCleaner-v1.0.1.apk`

> 若 `de.robv.android.xposed:api:82` 拉不下来：下载 `api-82.jar` 放到 `app/libs/`，
> 注释 `app/build.gradle` 里的 `compileOnly` 那行，启用下面的 `fileTree` 那行即可。

---

## 配置说明

打开模块设置页：

- **模块总开关**：一键关掉全部规则
- **作用域限定**：填目标包名，每行一个，也可逗号分隔
  同时建议把 `AndroidManifest.xml` 里 `xposedscope` 的 `com.example.targetapp` 改成真实包名，管理器里的推荐作用域才准确
- **规则开关**：逐条启停，设置即存
- **命中词扩展**：发现新广告位 / 域名 / 文案直接加词，所有规则共用，`//` 开头为注释
- **自定义拦截**：每行 `类名#方法名` 或 `类名#方法名#参数类型`
- **调试日志**：打开后在 LSPosed 日志里看 `[AdCleaner]` 开头的命中记录
- 改完点「保存设置」，**重启目标 App** 才生效

v1.0.1 起，每次保存都会自动把配置文件重新设为可读，解决「设置页改了但 Hook 不生效」的问题。

---

## 怎么持续加功能

**只改 `AdRules.java`**：

- 加一条规则 → 往 `RULES` 里 `new Rule(...)` 一行，设置页会自动多出一个开关
- 调整命中范围 → 改关键字数组，或直接在设置页「命中词扩展」里加词
- 需要全新 Hook 行为 → 在 `RuleEngine` 里加一个 `case` + 一个 `private void xxx(Rule r)`

`action` 现有取值：`HIDE_VIEW` / `SKIP_ATTACH` / `FILTER_TEXT` / `BLOCK_URL` /
`BLOCK_DIALOG` / `BLOCK_INTENT` / `ZERO_COUNT`。

---

## GitHub 更新是怎么连的

- 设置页「检查更新」请求公开接口 `api.github.com/repos/lyu323/LSPosed-AdCleaner/releases/latest`
- 与模块内 `APP_VERSION` 比对；解析 Release 里的 `.apk` 附件后直接给下载直链
- 发版流程见 `CHANGELOG.md`：改版本号 → 补日志 → 推送 → 打 tag → CI 自动发 Release
- 仓库地址常量在 `ui/UpdateChecker.java`，换仓库只改 `REPO` 一处

**工程里没有任何访问令牌**：更新检查访问的是公开仓库，不需要凭证；所有凭证都不要写进源码或提交记录。

---

## 常见问题

**Q：刷写失败 `Error: specified file not found in archive`？**
你刷的是源码工程 zip。装 `AdCleaner-v1.0.1.apk` 即可；需要刷入就换 `AdCleaner-Magisk-v1.0.1.zip`。

**Q：模块页「空空如也」？**
没装 APK。装上后如果还看不到，检查顶部筛选标签是否选中了某个分类，切回「全部」；再确认 LSPosed 框架已激活。

**Q：设置了但没效果？**
确认模块已启用且目标 App 已勾选；确认作用域包名填对；打开调试日志看是否有 `生效 -> 包名`；改完一定要重启目标 App。v1.0.1 已修复配置读不到的隐患，若仍异常，在设置页点一次「保存设置」。

**Q：`Hook 跳过 xxx` 日志很多？**
正常。规则是通用匹配，目标 App 里不存在的类/方法会被跳过，只有异常才需要关注。

**Q：界面被误伤了？**
关掉对应规则即可；「屏蔽广告弹窗」「精简推荐位」默认关闭就是因为可能误伤，按需开启。

---

## 说明

- 仅供个人设备上的学习研究与界面精简使用，请遵守目标应用的用户条款与所在地法规
- 许可证：MIT
