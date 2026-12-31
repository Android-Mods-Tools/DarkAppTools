# Dark App Tools v0.4.64

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · 简体中文 · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · [Bahasa Indonesia](README.id.md) · [Türkçe](README.tr.md) · [Español](README.es.md)

Dark App Tools 是一款非官方 Xposed 模块，用于为 povo 和 UgreenConnect 添加深色模式。你可以按应用分别开启或关闭外观修改，并从**跟随系统主题**、**始终深色**和**原始浅色外观**中选择主题。

**运行要求：** Android 15（API 35）或更高版本、64 位 ARM（`arm64-v8a`）设备，以及支持 Xposed API 102 的框架（如 Vector 或 NPatch）。无需安装其他 Android Mods Tools 应用。

## 安装与更新

可通过 [GitHub Releases](https://github.com/Android-Mods-Tools/DarkAppTools/releases) 中的已签名发行版 APK，或通过 [Android Mods Manager](https://github.com/Android-Mods-Tools/AndroidModsManager) 进行安装与更新。自 0.3.0 起，正常更新可直接覆盖安装并保留设置。如果你仍在使用 0.2.x 及更早版本，请在卸载旧版前先阅读下方的迁移步骤。

### 搭配 Vector 使用

1. 在 Vector 中启用 Dark App Tools，然后从 povo 和 UgreenConnect 中选择需要调整配色的应用，将其加入作用域。
2. 在 Dark App Tools 中打开目标应用的标签页，开启外观修改并选择主题。
3. 点击**目标应用信息**，强行停止目标应用后再重新打开。无需重启设备或 SystemUI。

常规更新后无需重新启用模块。每次更改目标应用的外观设置或系统主题后，同样请强行停止并重新打开目标应用。若要恢复原有配色，请关闭外观修改或选择**原始浅色外观**。

### 搭配 NPatch 使用（无需 root）

已在 [NPatch 1.1.0](https://github.com/7723mod/NPatch/releases/tag/v1.1.0)（API 102）上完成验证。无需 root 和 Shizuku。

**签名不同的 APK 无法直接覆盖安装。** 若需要先卸载原版应用，请提前备份重要设置和设备信息。[NPatch 使用指南](https://npatch.nkbe.top/en/guide/usage)

1. 安装已签名版本的 Dark App Tools。
2. 在 NPatch 中使用本地模式（Local）修补目标应用，并将 Dark App Tools 添加到其模块作用域中；若使用集成模式（Integrated），请嵌入相同版本的 Dark App Tools。
3. 安装修补后的目标应用，在 Dark App Tools 中选择主题后重新打开目标应用。

在本地模式下已验证 povo 1.72.0-JP 的首次启动界面。Google Play 版 UgreenConnect 1.6.0.6 在集成模式下能够加载本模块，但在模拟器上会停留在应用自身的许可证校验处。

## 支持的应用与外观调整

模块会对背景、文字、单色图标及已验证的内置 UI 图标进行深色配色适配，同时保留povo 的黄色强调色和 UgreenConnect 的设备状态指示色。

| 应用 | 已验证版本 | 主要调整内容 |
| --- | --- | --- |
| povo | 1.71.0-JP、1.72.0-JP | 将个人资料背景设为不透明，提升各条目、白色箭头以及地址和支付方式编辑图标的清晰度。在通知列表中，滚动时新出现的行会在显示前完成重新着色。 |
| UgreenConnect | 1.6.0.6（69）、1.7.0.9（78） | 设备列表、充电器端口输出、“我的”页面，以及从“我的”页面打开的语言设置、权限管理、隐私保护、反馈与应用信息页面。 |

在 Android 17 实机上已验证 povo 1.71.0-JP 的首页、povo 的流量包列表与个人资料页、通知列表滚动效果，以及关闭后恢复原始配色的表现。在同一台设备上也验证了 UgreenConnect 1.6.0.6 的设备列表、“我的”页面与充电器端口输出。povo 1.72.0-JP 的渲染逻辑已与官方原版 APK 核对确认。

**UgreenConnect 的启动画面**由 Android 在应用启动前绘制，因此更改主题后需先打开一次应用，下次启动时才会显示新的启动画面配色。在将 UgreenConnect 移出 Vector 作用域之前，请先关闭外观修改并打开一次应用，以使启动画面也恢复原始配色。

## 设置界面与开源许可

Dark App Tools 的设置界面支持全部 10 种语言，并基于标准蓝色 Material 3（DayNight）主题在浅色与深色模式之间切换。可在**配置 / 关于**标签页中访问以下设置与信息：

- **Material You**（在支持的设备上默认开启）：开启后会通过动态取色（Dynamic Color）将壁纸色彩应用到设置界面及各应用标签页的配色预览中；关闭或设备不支持时则使用标准蓝色主题。预览仅作配色示例。
- **开源许可**：打开全屏清单页面，分类展示应用本体与各开源库。可通过搜索栏按名称、ID、许可证类型或版本筛选条目。进入详情页后，若存在声明信息，可在**许可协议正文**与**归属与声明**之间切换；点击**复制**即可复制当前显示的正文内容。
- **设备开机后自动启动**（默认开启）：在开机首次解锁后准备配置。已保存的关闭状态会被保留；即使关闭，在打开受支持的目标应用时仍可按需获取配置。自动启动仅恢复已配置的功能，不会更改任何开关、权限或锁屏限制。

凡涉及读取设置或已缓存扫描结果的初始化操作，均会等待开机首次解锁后再执行。后续正常锁屏不会重复初始化。解锁通过系统事件监听完成，不额外添加常驻服务或定时轮询，同时保留息屏时的省电与安全行为。

## 支持语言

支持以下 10 种语言：

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

你可以通过应用内语言选择器（跟随系统语言 + 全部 10 种语言），或通过 Android 13 及以上系统的“应用语言”设置（`locales_config.xml`）切换显示语言。

## 更新后的兼容性与崩溃保护

**更新目标应用后**，请先打开一次 Dark App Tools 完成准备，再重新打开目标应用。你可以在对应应用的标签页中查看**模块状态**。

- **兼容性检测**通过 DexKit 检查基础 APK 与拆分 APK（Split APK）中的渲染代码。探测结果会按目标应用分别缓存于 Dark App Tools 内部存储中，只要配置未发生变化便直接复用。
- **在目标应用的新版本中**，只要界面结构仍可匹配，UgreenConnect 的“我的”页面等仍会继续应用配色调整。UgreenConnect 更新后会重新建立与设置的连接，并对标准页面应用所选配色。本模块不设定固定的 Android 版本上限，但若某项功能无法唯一确定目标位置，则会自动跳过该功能。不保证兼容每一次系统或应用更新。

### 崩溃保护（CrashGuard）

当同一应用在 **2 分钟内确认崩溃 3 次**时，崩溃保护将仅停止该应用的外观修改。正常退出与手动重载不计入次数。

- 若要**手动解除**，请在受影响应用的标签页点击**清除保护**，然后重新打开目标应用。
- 当模块或目标应用版本发生变化，或系统更新导致 `Build.FINGERPRINT` 变化时，保护会**自动解除**。

## 从 0.2.x 迁移设置

0.3.0 及以上版本的包名为 `net.ryuya_dev.darkapps`，与 0.2.x 及之前使用的 `dev.ryuya.sesameui` 会作为不同应用并存安装，因此需要迁移设置。

1. 保留旧版不卸载，直接安装新版的已签名发行版 APK。
2. 手动将 povo 的启用状态、主题以及 Dark App Tools 的语言设置同步到新版。如果有 root 和 ADB 环境，也可以使用[配置迁移指南（日语）](migration.md)中的辅助脚本完成备份、迁移与校验。
3. 在 Vector 中停用旧模块，并启用新的 Dark App Tools 模块。
4. 强行停止并重新打开 povo，检查界面显示与**模块状态**。如果使用 UgreenConnect，请在新版模块中设置其主题。
5. 确认新版工作正常后，仅卸载旧模块即可。

## 限制与隐私

本模块无法覆盖所有页面或自定义绘制逻辑，也不会无差别反转照片、视频、广告横幅或二维码。照片和网页内容中可能仍残留亮色区域。网页配色还取决于 Android System WebView 及页面本身的适配情况。外部浏览器和其他应用不在本模块作用范围内。

设置应用不包含网络权限，无使用情况上报，也无任何广告。所有设置、兼容性扫描结果与崩溃保护状态均保存在设备本地。本模块不会新增或修改设备控制、购买或合约变更等功能。本项目为非官方项目，与 KDDI 或 UGREEN 无关。

## 发布产物与构建规格

GitHub Releases 每次发布均包含已签名发行版 APK、对应提交的源码 ZIP、SHA256SUMS 以及签名验证结果。本项目基于 [MIT License](../LICENSE) 协议发布。

- 构建配置为 `minSdk 35`、`targetSdk 37`、`compileSdk 37.2`、Android SDK Build Tools `37.0.0`。
- **为精简 APK 体积**，原生库仅包含 `arm64-v8a`，翻译资源仅保留受支持的 10 种语言；通过 R8 混淆压缩代码，并移除未使用的资源与多余元数据。
- **JNI 库**以未压缩形式打包，便于直接从 APK 加载。DexKit 会依次尝试标准加载（`System.loadLibrary`）、模块的 `nativeLibraryDir`，以及 APK 内的 `lib/<abi>/libdexkit.so`。

[开发者架构与测试记录（日语）](development.md) · [构建环境](build-environment.md) · [发布流程（日语）](releasing.md)

## 支持开发

如果这个项目对你有帮助，欢迎通过 [GitHub Sponsors](https://github.com/sponsors/ryuya0124) 支持我的开发工作。

[![支持开发](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
