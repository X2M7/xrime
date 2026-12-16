<!--
SPDX-FileCopyrightText: 2015 - 2024 Rime community
SPDX-License-Identifier: GPL-3.0-or-later
-->

# xrime

xrime 是基于 [Trime](https://github.com/osfans/trime)、[X2M7/trime](https://github.com/X2M7/trime) 和 [Rime](https://rime.im/) 输入法引擎的独立 Android 输入法。应用 ID 为 `com.x2m7.xrime`，可与原 Trime 同时安装；旧应用的私有数据不会自动迁移。

[English](README.md) · [繁體中文](README_tc.md) · [项目主页](https://x2m7.github.io/xrime/) · [下载](https://github.com/X2M7/xrime/releases)

## 下载与状态

正式版 **[v1.0.10](https://github.com/X2M7/xrime/releases/tag/v1.0.10)** 支持 Android 5.0 及以上版本。**已安装 v1.0.9 或更早正式版的用户可直接覆盖升级，今后可在设置中检查更新。**

### v1.0.10 更新内容

- 在设置底部点「检查更新」，查看 xrime 和已安装的 LaTeX 插件是否有新正式版。选择要更新的项目后，按 Android 提示确认安装。
- 在设置中打开「LaTeX 公式插件」开关。若尚未安装，阅读说明并点「同意并安装」。安装成功后插件自动启用，联网预览仍需手动开启。也可[下载插件 APK](https://github.com/X2M7/xrime-latex/releases/download/v1.0.1/xrime-latex-1.0.1.apk)。
- 主程序新增联网和请求安装应用的权限。只有在上述操作中才会联系 GitHub，校验下载的 APK 后才请求系统安装。查询和下载不会上传输入内容。详见[隐私说明](PRIVACY.md)。
- 在设置中开关「应用通知」。打开 xrime 时不会再弹出通知权限提示。
- 数学模式中，拼音正文使用 `，。`，ABC 正文使用 `,.`，进入公式后这两个键恢复为 `_` 和 `\`。[xrime-latex v1.0.1](https://github.com/X2M7/xrime-latex/releases/tag/v1.0.1) 会居中排版无编号行间公式，并支持高清 JPEG。旧插件或只接收 PNG 的编辑器继续使用 PNG。

### 数学模式

- 输入 `/latex` 直接在本地编辑正文。用「拼音」写中文，进入公式或反斜杠命令时自动直输英文。点「ABC」可持续直输英文。单独输入公式也要加定界符，如 `$E=mc^2$`。详见[快捷键与排版示例](docs/latex-plugin.md)。
- 点「公式联网」开启实时预览，插件会把整篇草稿（含粘贴内容）发送到 tex.xumin.net。此后每次编辑停顿约 0.5 秒会再次发送。网址可能被记录或缓存，请勿输入敏感信息。
- 点预览图可在支持的应用中插入图片。点「停止联网」即可继续本地编辑。每次进入默认关闭联网。

### 快速上手

- 首次设置时，选好全拼或九键、简繁和键盘字体，点「完成」即可使用，也可以先试打。
- 在主键盘上点地球键切换中英文，长按可在全拼和九键之间切换。
- 地址栏和搜索框沿用当前输入方案。邮箱、密码、电话和应用明确要求英文的输入框会临时切换键盘，返回普通输入框时恢复。
- 全拼采用五行布局，长按数字键可输入右上角的符号。点 `!#1` 打开单页符号，顶行符号与数字键角标一一对应。
- 九键点 `123` 打开与拼音键位对齐的数字页，点 `!@#` 打开四页符号。可上下滑动浏览，也可点右侧箭头翻页。
- 全拼和九键都能左右滑动空格键移动光标，关闭普通划键手势后仍可使用。
- 键盘选项统一放在「常用设置」，候选和主题选项放在「候选与样式」。
- 可在首次设置或「用户词典」中[导入本地词库](docs/user-dictionary-transfer.md)，全拼与九键共用。
- 点「… → 键盘配色」即可换色。选择简体或繁体后，设置、弹窗和内置主题名称会同步切换。
- [下载数学物理词库（TXT）](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys.txt)，在「用户词典 → 导入本地词库」中选取该文件。可用[中英查词表（CSV）](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys-index.csv)查拼音和[数理小仓库](https://math-phys.wiki/dictionary)原词条。
  - 想用拼音打出 **Abel群**、**Schrödinger方程** 等写法，可选[人名原文版 TXT](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys-original.txt) 和配套的[查词表 CSV](https://github.com/X2M7/xrime/releases/download/v1.0.10/math-phys-original-index.csv)。两版任选一份 TXT，导入会保留已有词条。

> [!WARNING]
> **Alpha 用户请先备份，再卸载。** Alpha 与正式版的包名均为 `com.x2m7.xrime`，签名不同，无法直接覆盖升级。
>
> 1. 保留并启用备用输入法。将词典和配置导出到 xrime 应用目录之外的独立位置，确认备份可用。
> 2. 确认备份后再卸载 Alpha 版。卸载会删除应用的私有数据。
> 3. 安装 v1.0.10 并导入备份。

兼容的手机和平板请选择 [ARM64 APK](https://github.com/X2M7/xrime/releases/download/v1.0.10/xrime-1.0.10-arm64-v8a.apk)，对应架构的设备和模拟器请选择 [x86_64 APK](https://github.com/X2M7/xrime/releases/download/v1.0.10/xrime-1.0.10-x86_64.apk)。

ARM64 安装包尚未在真机上验证。部分上游问题仍待处理，完整 lint 仍有构建插件升级提示。详见[验证记录](docs/xrime-verification.md)和[上游问题清单](docs/xrime-upstream-issues.md)。

## 获取源码与构建

递归克隆以获取原生依赖：

```sh
git -c core.autocrlf=false -c core.eol=lf clone --recurse-submodules https://github.com/X2M7/xrime.git xrime
```

固定源码及本工作区 Windows 构建环境见[源码获取与构建说明](docs/source-checkout.md)。应用 ID、签名和历史工具限制见[身份说明](docs/xrime-identity.md)，数据处理方式见[隐私说明](PRIVACY.md)。

## 参与贡献与许可证

欢迎通过 [xrime Issues](https://github.com/X2M7/xrime/issues) 反馈，并参阅[贡献指南](CONTRIBUTING.md)。项目采用 [GPL-3.0-or-later](LICENSE) 许可证。感谢 Rime、Trime 社区及 [AUTHORS](AUTHORS) 中列出的贡献者；第三方声明随源码保留。
