# xrime 应用身份与发布状态

xrime 的 Android application ID 为 `com.x2m7.xrime`，显示名称为 `xrime`。代码命名空间保持 `com.osfans.trime`；这是代码类名，不是安装包身份。新 ID 使系统将 xrime 与旧 Trime 视为独立应用，应用私有数据不会自动迁移。Android 15 模拟器已同时安装 xrime 调试包与 X2M7/trime v3.3.13-t9.18，系统包列表和输入法列表均显示两个独立应用；该验证未清除应用数据或更改默认输入法。旧用户词典、配置和同步资料需单独导出并导入，迁移尚未完成设备验证。若两个应用手动选用同一外部数据目录，仍可能共享或互相改写数据。

## 升级到正式版 1.0.10

1.0.10 沿用正式版应用 ID 和签名，版本代码从 `20261223` 升至 `20261224`。已安装 1.0.0 至 1.0.9 正式版的用户可从[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.10)选择对应架构的 APK 覆盖安装。升级后可在设置中安装或更新 [xrime-latex 1.0.1](https://github.com/X2M7/xrime-latex/releases/tag/v1.0.1)，使用高清 JPEG 和行间公式居中排版。插件 1.0.0 可继续输出 PNG。

### 应用内更新

在设置底部点「检查更新」，xrime 会查询 [xrime](https://github.com/X2M7/xrime/releases) 和已安装的 [xrime-latex](https://github.com/X2M7/xrime-latex/releases) 的最新正式版。版本号在本地按主版本、次版本和修订号依次比较。你可以单独更新主程序或插件。

主程序新增联网和请求安装应用的权限。只有主动检查更新或同意安装插件后，主程序才会通过 HTTPS 联系 GitHub。详见[隐私说明](../PRIVACY.md)。应用通知由设置中的开关控制。

确认更新后，xrime 选择与设备架构匹配的主程序 APK，插件则使用通用 APK。下载完成后，xrime 核对文件大小、SHA-256、包名、版本和签名，并检查主程序是否包含对应架构的原生库。更新包必须与已安装的主程序签名一致，版本号和版本代码都要高于待更新的应用。通过校验后，Android 会提示用户确认安装。使用不同签名的调试包无法通过这个入口安装正式版。

## 升级到正式版 1.0.9

1.0.9 沿用原应用 ID 和正式签名，版本代码从 `20261222` 升至 `20261223`。已安装 1.0.0 至 1.0.8 正式版的用户可从[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.9)选择对应架构的 APK 覆盖安装。数学模式继续兼容 xrime-latex 1.0.0，已安装插件的用户无需重装。[新版使用说明](latex-plugin.md)介绍了本地拼音和实时预览开关。

## 升级到正式版 1.0.8

1.0.8 沿用正式版应用 ID 和签名证书，版本代码从 `20261221` 升至 `20261222`。已安装 1.0.0 至 1.0.7 的用户可以从[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.8)选择对应架构的 APK 覆盖安装。可选的 [xrime-latex 1.0.0](https://github.com/X2M7/xrime-latex/releases/tag/v1.0.0) 使用独立包名 `com.x2m7.xrime.latex`，需要与主程序签名一致。升级不会自动安装或启用插件。

## 升级到正式版 1.0.7

1.0.7 沿用正式版应用 ID 和签名证书，版本代码从 `20261220` 升至 `20261221`。已安装 1.0.0 至 1.0.6 正式版的用户可从[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.7)选择对应架构的 APK 覆盖安装。本次排序调整复用原有用户词库，无需重新导入。

## 升级到正式版 1.0.6

1.0.6 沿用原正式版应用 ID 和签名证书，版本代码从 `20261219` 升至 `20261220`。已安装 1.0.0 至 1.0.5 正式版的用户可在[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.6)选择对应架构的 APK 覆盖安装。常规版和人名原文版数学物理词库均可单独下载，更新应用不会自动导入。

## 升级到正式版 1.0.5

1.0.5 沿用此前正式版的应用 ID 和签名证书，版本代码从 `20261218` 升至 `20261219`。已安装 1.0.0 至 1.0.4 的用户可从[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.5)选择对应架构的 APK 直接覆盖安装。数学物理词库可按需单独下载，应用更新不会自动导入词库。

## 升级到正式版 1.0.4

1.0.4 沿用此前正式版的应用 ID 和签名证书，版本代码由 `20261217` 升至 `20261218`。已安装 1.0.0 至 1.0.3 的用户可从[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.4)选择与设备架构匹配的 APK 直接覆盖安装。

## 升级到正式版 1.0.3

1.0.3 沿用此前正式版的应用 ID 和签名证书，版本代码由 `20261216` 升至 `20261217`。已安装 1.0.0、1.0.1 或 1.0.2 的用户可在[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.3)选择与设备架构匹配的 APK 直接覆盖安装。

## 升级到正式版 1.0.2

1.0.2 沿用 1.0.0 和 1.0.1 的应用 ID 和签名证书，版本代码从 `20261215` 递增至 `20261216`。已安装这两个正式版的用户可从[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.2)选择适合设备的 APK 直接覆盖安装。

## 从正式版 1.0.0 升级到 1.0.1

1.0.1 沿用 1.0.0 的应用 ID 和签名证书，版本代码从 `20261214` 升至 `20261215`。在[下载页](https://github.com/X2M7/xrime/releases/tag/v1.0.1)选择与设备架构匹配的 APK 直接安装即可，无需卸载。

## 从 Alpha 迁移到正式版

**请先备份再卸载。** 1.0.0 沿用 `com.x2m7.xrime`，并启用新的发布证书。Android 无法将正式版直接安装在 Alpha 版之上。请先启用备用输入法，导出词典和配置到应用目录以外的位置，并确认备份可以读取。卸载 Alpha 后安装正式版，再导入备份。卸载会清除应用私有数据。请参考 [Android 应用签名说明](https://developer.android.com/studio/publish/app-signing)。

## 正式版签名

`release.properties` 记录发布仓库、应用 ID、版本和证书 SHA-256 指纹。自 1.0.0 起，两个架构的 APK 均使用同一正式版证书。后续更新应沿用此密钥。私钥和密码仅保存在仓库外，并应单独加密备份。构建时可通过 `KEYSTORE_PROPERTIES` 指定签名配置的完整路径。发布前使用 `apksigner verify --verbose --print-certs` 核对两个 APK 与 `certificateSha256` 一致。

旧的 `trime.forkReleaseIdentity` 签名选项仍被拒绝。历史 Trime 发布记录可在 [X2M7/trime 仓库](https://github.com/X2M7/trime)查阅。

旧 `script/quality` 及 `script/baseline` 中的一些设备工具仍硬编码 `com.osfans.trime.debug`，用于历史 Trime 评估；不要将它们作为 xrime 验收脚本运行。移植这些脚本前需逐项检查目标包、ADB 操作和旧应用数据保护。Android 类名、JNI 和 Gradle 插件中保留的 `com.osfans.trime` 与安装 ID 不同，不应机械替换。
