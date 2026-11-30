# 刷写包模板（magisk/）

这个目录是 **Magisk / KernelSU / APatch 模块格式**的刷写包模板，用来解决
「把源码工程 zip 拿去刷，报 `specified file not found in archive`」的问题。

⚠️ **LSPosed 模块本质是 APK，正确做法是直接安装 APK**，不需要刷任何东西。
这个刷写包只是给习惯用管理器「本地刷入」的用户一条兼容路径：刷入后自动执行
`pm install` 把 APK 装上，之后仍要在 LSPosed 管理器里启用并勾选作用域。

## 生成可刷写 zip

```bash
./scripts/build-magisk.sh /path/to/AdCleaner-v1.0.1.apk
# 产物：AdCleaner-Magisk-v1.0.1.zip
```

脚本会把 APK 放进模板并重打包，包内结构：

```
META-INF/com/google/android/update-binary   # Magisk 官方 module_installer.sh
META-INF/com/google/android/updater-script  # #MAGISK
module.prop
customize.sh                                # 执行 pm install
AdCleaner-v1.0.1.apk
```

## 为什么之前会报错

旧的 `LSPosed-AdCleaner.zip` 是 **Android Studio 源码工程**，里面只有
`app/`、`gradle/`、`README.md` 等，没有 `META-INF/com/google/android/update-binary`。
刷写工具在归档里找不到安装脚本，就报 `specified file not found in archive`。
