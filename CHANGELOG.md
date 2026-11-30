# 更新日志

> 版本策略：每个版本对应一个独立 tag 与 Release，旧版本一律保留、不覆盖、不删除。
> v1.0.0 的 tag / Release / 源码包均继续可用。

## v1.0.1（2026-11-30）

修复与优化：

- **修复刷写失败**：新增 `magisk/` 刷写包模板与 `scripts/build-magisk.sh`。
  旧版交付的是 Android Studio 源码工程 zip，没有 `META-INF/com/google/android/update-binary`，
  拿去刷会报 `Error: specified file not found in archive`；现在提供真正可刷的模块包。
- **修复设置不生效的隐患**：新增 `core/PrefsBridge.java`，模块自身进程在每次保存后
  把 `shared_prefs` 目录与 xml 设为全局可读。Android 7+ 已废弃 `MODE_WORLD_READABLE`，
  目标 App 进程里的 `XSharedPreferences` 原本可能读不到配置。
- **修复误伤启动页**：`AD_CLASS_WORDS` 移除过宽的 `splash`，改为 `adsplash` / `ad_splash`，
  避免「跳过开屏 / 插屏」把目标 App 自己的 SplashActivity 一起拦掉。
- **新增规则「阻止广告位挂载」**：`SKIP_ATTACH`，在 `ViewGroup.addView` 的三个常用重载
  阶段拦下广告 View，补上只改 `visibility` 的盲区（规则数 6 → 7）。
- **新增「命中词扩展」**：设置页可直接追加广告位 id / 域名 / 文案关键词，
  对所有规则生效，不用来改代码也不用重编译。
- **更新检查直连 APK**：`UpdateChecker` 解析 Release 的 `.apk` 附件，
  有新版本时按钮变成「下载新 APK」，直接下载而不是跳页面。
- 命中词统一小写并缓存，减少每次 Hook 的重复字符串转换；清理更新按钮的旧点击监听。
- CI 支持 tag 触发：打 `v*` tag 自动构建并把 APK 发布到对应 Release。

## v1.0.0（2026-11-30）· 已保留

- 首个可用版本，规则驱动的 LSPosed 去广告 / 界面精简模块
- 内置 6 条可开关规则：隐藏广告位、清理广告文案、拦截广告请求、屏蔽广告弹窗、跳过开屏插屏、精简推荐位
- 支持自定义拦截（类名#方法名），新增目标无需改代码
- 设置页：总开关、调试日志、作用域限定、规则开关，深浅色自适应
- 接入 GitHub Release 更新检查
- 附带 GitHub Actions 自动构建 Debug APK

## 后续发版约定

1. 修改 `app/build.gradle` 顶部的 `appVersion`（会自动同步 `versionName` 与模块内版本号）和 `versionCode`
2. 在本文件补一条变更记录，推送到 `main`
3. 打新 tag（如 `v1.0.2`），CI 会自动构建并发布带 APK 的 Release
4. 需要刷写包时执行 `./scripts/build-magisk.sh <APK>`，把产物附到 Release
5. 模块内点「检查更新」即可看到新版本并直接下载 APK
