# ⬇️ 下载（v3.1.0 最新版）

> 两个 App 都是**固定签名 + 固定包名**，新版直接覆盖旧版，
> 不会新增第二个 App、不会多出桌面图标，旧版本不再保留在设备上。

## 1. 轻净 · 广告精简（LSPosed 模块 App）

| 文件 | 用途 | 完整直链 |
| --- | --- | --- |
| `AdCleaner-v3.1.0.apk` | 模块 App，直接安装 | https://github.com/lyu323/LSPosed-AdCleaner/releases/download/v3.1.0/AdCleaner-v3.1.0.apk |
| `AdCleaner-Magisk-v3.1.0.zip` | KSU / Magisk 刷写包（▶ 执行 / <> WebUI / ↑ 更新） | https://github.com/lyu323/LSPosed-AdCleaner/releases/download/v3.1.0/AdCleaner-Magisk-v3.1.0.zip |
| `LSPosed-AdCleaner-v3.1.0-source.zip` | 完整源码 | https://github.com/lyu323/LSPosed-AdCleaner/releases/download/v3.1.0/LSPosed-AdCleaner-v3.1.0-source.zip |

Release 页面（始终最新版）：https://github.com/lyu323/LSPosed-AdCleaner/releases/latest

## 2. 轻净 LSPosed（定制版管理器）

| 文件 | 用途 | 完整直链 |
| --- | --- | --- |
| `LightClean-Manager-v3.apk` | 定制版 LSP 管理器，覆盖安装 | https://github.com/lyu323/LSPosed-Vector-Custom/releases/download/v3.0.0-custom/LightClean-Manager-v3.apk |

Release 页面：https://github.com/lyu323/LSPosed-Vector-Custom/releases/latest

> ⚠️ 这只是 **Manager**，不含 Zygisk 框架本体。设备官方 LSPosed 2.2.2 已激活的话
> 继续用官方管理器就行，别混装、覆盖装。

## 3. 自动更新源（给程序用，不用手动下载）

| 用途 | 地址 |
| --- | --- |
| KSU / Magisk 模块更新检测 | https://raw.githubusercontent.com/lyu323/LSPosed-AdCleaner/main/update.json |
| 在线识别库（模块启动自动拉） | https://raw.githubusercontent.com/lyu323/LSPosed-AdCleaner/main/rules.json |
| 模块 App 内更新检查 | https://api.github.com/repos/lyu323/LSPosed-AdCleaner/releases/latest |
| 历史归档 | https://github.com/lyu323/LSPosed-AdCleaner/releases |

## 4. 生效三步

1. 装 `AdCleaner-v3.1.0.apk`（或刷 zip 后点 ▶ 执行补装）
2. LSPosed 管理器 → 模块 → 勾选「轻净 · 广告精简」→ 勾选目标 App
3. 强制停止并重新打开目标 App；到模块设置页「拦截日志」确认命中

若日志为空：确认已给模块 App 授权 root（KSU 超级用户），
或在设置页「诊断信息」看当前配置通道。
