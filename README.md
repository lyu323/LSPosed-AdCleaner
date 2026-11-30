# 轻净 · 广告精简（LSPosed 模块）

> 一个规则驱动的 LSPosed 去广告 / 界面精简模块。带设置页、作用域限定、调试日志与 GitHub 更新检查。
> 仓库：https://github.com/lyu323/LSPosed-AdCleaner

**规则表 + 自定义拦截** 是核心设计：新增屏蔽目标大多只改数据、不改 Hook 代码，方便持续迭代。

---

## 功能一览

| 能力 | 说明 |
| --- | --- |
| 隐藏广告位 | 按 View 资源 id 名识别 Banner / 推广位，强制 `GONE`（带 id 缓存） |
| 清理广告文案 | `TextView.setText` 命中广告词时置空 |
| 拦截广告请求 | `WebView.loadUrl` 命中广告域名时跳过 |
| 屏蔽广告弹窗 | 类名含广告特征的 `Dialog.show` 拦掉（默认关） |
| 跳过开屏插屏 | 拦截跳往广告 Activity 的 `Intent` |
| 精简推荐位 | 推荐流 Adapter 的 `getItemCount` 归零（默认关，可能误伤） |
| 自定义拦截 | 设置页填 `类名#方法名`，无需重新编译 |
| 作用域限定 | manifest 推荐作用域 + 设置页包名白名单双重限定 |
| 调试日志 | 开关控制，命中记录输出到 LSPosed 日志 |
| 更新检查 | 读取本仓库 latest Release，提示新版本并跳转下载 |
| 界面 | Material 卡片式设置页，深浅色自适应 |

---

## 工程结构

```
LSPosed-AdCleaner/
├── app/
│   ├── build.gradle                 # AGP 8.5.2 / JDK 17 / minSdk 27
│   └── src/main/
│       ├── AndroidManifest.xml      # xposedmodule / xposedscope 声明
│       ├── assets/xposed_init       # 入口类
│       ├── java/com/yuanbao/adcleaner/
│       │   ├── HookMain.java        # IXposedHookLoadPackage 入口
│       │   ├── core/
│       │   │   ├── Rule.java        # 规则数据结构
│       │   │   ├── AdRules.java     # ★ 规则表，加功能改这里
│       │   │   ├── RuleEngine.java  # ★ 引擎，一般不用动
│       │   │   ├── ModPrefs.java    # XSharedPreferences 读取
│       │   │   └── L.java           # 日志
│       │   └── ui/
│       │       ├── MainActivity.java
│       │       └── UpdateChecker.java
│       └── res/                     # 布局 / 颜色 / 主题 / 图标
├── .github/workflows/build.yml      # 推代码自动构建 Debug APK
├── CHANGELOG.md
├── LICENSE                          # MIT
└── README.md
```

---

## 快速开始

### 1. 编译

环境：Android Studio（Koala 及以上）或 JDK 17 + Android SDK 34。

```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

也可以直接用 Android Studio 打开本目录，等待 Gradle Sync 后点 Run。
仓库已配置 GitHub Actions：推送到 `main` 会自动构建，在 Actions 的 Artifacts 里下载 APK。

> 若 `de.robv.android.xposed:api:82` 拉不下来：下载 `api-82.jar` 放到 `app/libs/`，
> 注释 `app/build.gradle` 里的 `compileOnly` 那行，启用下面的 `fileTree` 那行即可。

### 2. 安装并激活

1. 安装 APK 到已装 LSPosed 的设备
2. 打开 LSPosed 管理器 → 模块 → 勾选「轻净 · 广告精简」
3. 在模块的作用域里**勾选目标 App**（这一步必须做，否则框架不会把模块注入目标进程）
4. 强制停止并重新打开目标 App

### 3. 配置

打开模块设置页：

- **模块总开关**：一键关掉全部规则
- **作用域限定**：填目标包名，每行一个，也可逗号分隔
  同时建议把 `AndroidManifest.xml` 里 `xposedscope` 的 `com.example.targetapp` 改成真实包名，管理器里的推荐作用域才准确
- **规则开关**：逐条启停，设置即存
- **调试日志**：打开后在 LSPosed 日志里看 `[AdCleaner]` 开头的命中记录，排查规则是否生效
- 改完点「保存设置」，**重启目标 App** 才生效

---

## 自定义拦截格式

设置页「自定义拦截」每行一条，`//` 开头为注释：

```
com.foo.AdManager#loadAd
com.foo.AdView#showAd#boolean
com.foo.SplashHelper#tryShow
```

- 第一段：完整类名（含 `$` 内部类写法）
- 第二段：方法名
- 第三段（可选）：参数类型，逗号分隔；支持 `int` / `boolean` / `long` 等基本类型或类名全称
- 命中后直接 `setResult(null)` 跳过原方法；类或方法不存在会自动跳过并写日志，不影响其它规则

---

## 怎么持续加功能

**只改 `AdRules.java`**：

- 加一条规则 → 往 `RULES` 里 `new Rule(...)` 一行，设置页会自动多出一个开关
- 调整命中范围 → 改 `AD_ID_WORDS` / `AD_TEXT_WORDS` / `AD_URL_WORDS` 等关键字数组
- 需要全新 Hook 行为 → 在 `RuleEngine` 里加一个 `case`，实现一个新的 `private void xxx(Rule r)`，其余不动

`action` 现有取值：`HIDE_VIEW` / `FILTER_TEXT` / `BLOCK_URL` / `BLOCK_DIALOG` / `BLOCK_INTENT` / `ZERO_COUNT`。

---

## GitHub 更新是怎么连的

- 设置页「检查更新」请求公开接口 `api.github.com/repos/lyu323/LSPosed-AdCleaner/releases/latest`
- 与模块内 `APP_VERSION` 比对，不一致就显示「前往下载」，跳到 Release 页面
- 发版流程见 `CHANGELOG.md`：改版本号 → 补日志 → 推送 → 打 tag（如 `v1.0.1`）→ 发 Release 并附上 APK
- 仓库地址常量在 `ui/UpdateChecker.java`，换仓库只改 `REPO` 一处

**工程里没有任何访问令牌**：更新检查访问的是公开仓库，不需要凭证；所有凭证都不要写进源码或提交记录。

---

## 常见问题

**Q：设置了但没效果？**
确认 LSPosed 里模块已启用且目标 App 已勾选；确认设置页作用域包名填对；打开调试日志看是否有 `生效 -> 包名`；改完一定要重启目标 App。

**Q：XSharedPreferences 读不到设置？**
LSPosed 环境下模块自身 `shared_prefs` 可被读取。若仍为空，先在设置页点一次「保存设置」生成文件，再重启目标 App。

**Q：`Hook 跳过 xxx` 日志很多？**
正常。规则是通用匹配，目标 App 里不存在的类/方法会被跳过，只有异常才需要关注。

**Q：界面被误伤了？**
关掉对应规则即可；「屏蔽广告弹窗」「精简推荐位」默认关闭就是因为可能误伤，按需开启。

---

## 说明

- 本仓库是**源码工程**，不含预编译 APK；请用 Android Studio / Gradle 或 GitHub Actions 构建
- 仅供个人设备上的学习研究与界面精简使用，请遵守目标应用的用户条款与所在地法规
- 许可证：MIT
