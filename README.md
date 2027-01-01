# vivo Auxiliary

为搭载 **OriginOS** 的 vivo / iQOO 设备设计。一个 KernelSU 模块搭配原生 Android 管理应用，集中管理开关机动画、系统更新、APK 打开方式、Iris 显示服务、窗口截图与 DRM 限制、CPU 核心和蓝牙低延迟。

[下载正式版](https://github.com/CHENMWawa/vivo-auxiliary/releases/latest) · [安装与升级](#安装与升级) · [功能指南](#功能指南) · [常见问题](#常见问题) · [从源码构建](#从源码构建)

**全新安装时所有功能默认关闭。** 重启和覆盖升级均保留已有设置。

## 安装与升级

### 下载哪些文件？

在 [正式版](https://github.com/CHENMWawa/vivo-auxiliary/releases/latest) 的 **Assets** 中下载同一版本的**管理 APK 和模块 ZIP**。只有生成数据包时才需要 Toolkit，它使用独立的版本号。

| 文件 | 用途 | 安装位置 |
| --- | --- | --- |
| `vivo_Auxiliary-版本.apk` | 管理应用，配置功能并查看状态 | Android |
| `vivo_auxiliary-版本.zip` | KernelSU 模块，执行配置 | KernelSU 管理器 |
| `vivo_Auxiliary_Toolkit-版本.apk` | 可选，离线生成窗口或 DRM 数据包 | Android |

KernelSU 只安装 `vivo_auxiliary-版本.zip`，不要选 GitHub 的 `Source code (zip)` 或 Toolkit 导出的 `*.vap.zip`。

### 环境要求

- **基础环境**：运行 OriginOS 的 vivo / iQOO 设备，已安装 KernelSU。管理应用和 Toolkit 要求 Android 14 或更高版本。
- **系统挂载**：动画和「系统增强」中的功能需要挂载组件。OTA / COTA 屏蔽还要求组件支持目录替换。
- **蓝牙低延迟**：需要兼容的 vivo A2DP 接口。模块提供 ARM64 和 ARM 32 位两种入口，仅作用于主用户的系统蓝牙主进程。只有这项功能依赖 Zygisk，无需 LSPosed 或 Shizuku。

开发与实测环境：iQOO 9（V2171A），OriginOS 5 / Android 15，固件 `PD2171_A_15.3.19.0.W10`，KernelSU 3.3.2，Hybrid Mount 6.2.5（VFS），Zygisk Next 1.5.2。其他机型或固件的兼容性取决于具体功能。

### 首次安装

1. 安装管理 APK，在 KernelSU 管理器中安装同版模块 ZIP，然后重启。
2. 打开 **vivo Auxiliary**，在 KernelSU 中授予管理应用 Root 权限。
3. 按需开启功能。动画和系统增强项目可以一次配置多项，最后统一重启。

<details>
<summary>覆盖升级、旧版迁移与模块冲突</summary>

- **常规升级**：先关闭当前的蓝牙低延迟直切，再覆盖安装管理 APK 和模块 ZIP，然后重启，让蓝牙进程加载新版。模块配置和导入的资源保存在 `/data/adb/vivo_auxiliary/`，独立于模块安装目录。
- **从 pre.2 或更早版本升级**：安装脚本会保留旧版默认生效的项目，优先采用你明确保存的开关值。
- **从 v1.0.0 升级**：先另存旧模块 `system/media/` 下需要保留的动画 ZIP。新版不内置动画，也不自动迁入旧资源或独立 CPU 模块的配置。
- **使用独立 CPU 控制模块**：停用旧模块的开机控制，避免两边同时操作核心。
- **使用独立 TWS Latency**：先暂停自动化，退出直切或游戏场景，确认编码恢复，再取消它在 LSPosed 中的系统蓝牙作用域。两个管理应用可以共存，但同一时间只使用一个执行端。
- **使用 FlagSecureDisabler 或其他覆盖 `services.jar` 的模块**：如需使用窗口截图或安装器功能，先停用冲突模块并重启。窗口数据包在重启后分析。这一步可以和安装 Auxiliary 合并，只需重启一次。

</details>

## 功能指南

| 应用分区 | 功能 | 何时生效 |
| --- | --- | --- |
| 个性化 | [设置或导出开关机动画](#开机与关机动画) | 应用、停用或删除后重启 |
| 系统增强 | [屏蔽云控](#屏蔽云控) | 两项独立设置，重启生效 |
| 系统增强 | [Iris 缓存复用](#iris-缓存复用) | 确认开启或关闭后重启 |
| 系统增强 | [解除默认安装器限制](#解除默认安装器限制) | 实验功能，确认开启或关闭后重启 |
| 系统增强 | [窗口截图限制、DRM 限制](#窗口截图限制与-drm-限制) | 各自使用本机数据包，变更后重启 |
| 硬件控制 | [CPU 核心控制](#cpu-核心控制) | 立即应用，或在下次开机时应用 |
| 硬件控制 | [蓝牙低延迟](#蓝牙低延迟) | 手动切换或由自动化规则触发 |

### 开机与关机动画

在「个性化 → 设置或导出开关机动画」中选择「开机动画」或「关机动画」，再点「导入 ZIP」，核对分辨率、帧率和帧数。可以先播放预览，确认后再点「应用动画」。**仅导入或预览不会替换当前动画。**

- 使用根目录含 `desc.txt` 的 Android 动画 ZIP。预览支持 `p`、`c`、`f` 分段、重复和停顿，不模拟完整的系统渲染效果。
- 关闭「使用自定义动画」可恢复系统默认并保留文件。需要备份时选择「导出 ZIP」；只有「删除动画」会移除已保存的资源。
- 应用和导出均保留原始 ZIP，不转码。开机与关机资源分别保存为 `media/bootanimation.zip` 和 `media/shutanimation.zip`。

### 屏蔽云控

进入「系统增强 → 屏蔽云控」。目前提供 OTA 和 COTA 更新两个独立开关。模块通过目录替换让系统扫描应用时看不到目标 APK，不修改系统安装器，也不拦截网络请求。

| 开关 | 目标目录 |
| --- | --- |
| 屏蔽 OTA 更新 | `/system/app/Updater` |
| 屏蔽 COTA 更新 | `/system/app/COTA` |

屏蔽不检查机型。其他安装路径、`/data/app` 中的更新副本和独立更新入口不在这两条规则内。已在 Hybrid Mount 6.2.5 的 **VFS** 模式下验证；模块不会强制切换挂载模式。

### Iris 缓存复用

调节亮度时，如果系统已经持有 Pixelworks Iris 的 HIDL 服务引用，就直接复用，避免重复查询 AIDL 服务。没有缓存时仍按原流程查找。实测设备上观察到了引用复用，**未测量功耗或延迟收益**。

安装时，[IrisPatch](iris/IrisPatch.java) 在本机 `vivo-services.jar` 中匹配 `DisplayEnhanceIrisConfig.getService()` 的字段与分支，生成本机副本。匹配依据是方法结构，不是机型或固定固件版本。无法匹配时仅跳过 Iris；系统框架变化后需要重新安装模块。

每次开启前需阅读风险提示 5 秒，再点「确定」。关闭无需等待。其他固件即使匹配成功，也可能出现亮度异常、系统不稳定或无法启动。

### 解除默认安装器限制

**实验功能，默认关闭。** 先停用 InxLocker 等安装重定向功能，再打开「系统增强 → 解除默认安装器限制」右侧的开关并重启。打开普通 APK，勾选「设为默认」再选择安装器。只想使用一次就不要勾选。

**更换默认安装器**：点这一行的名称或箭头展开，找到当前安装器，点「去系统设置清除默认值」。在系统「默认打开方式」页清除默认设置，再打开 APK 重新选择。系统清除操作也可能移除该应用的其他默认关联。限制已解除时，更换默认安装器不需要重启。

- [本机补丁](framework/InstallerPatch.java) 只移除 OriginOS `ComponentResolver.PRIORITY_PKG_LIST` 中的原厂安装器例外，保留拨号器。由系统处理候选和首选项，不增加运行时 Hook、后台服务或第三方安装器依赖。关闭并重启可恢复原厂优先级规则，不会清除已保存的系统首选项。
- 作用于所有用户。对研究机型还会影响 `*/apk.1` 的打开优先级。不会替换系统特权安装器，也不会强制改道明确指定组件的请求、卸载或安装会话确认。分包安装等仍可能使用原厂界面。
- 开启时检查本机安装器声明与框架结构，匹配后生成 `services.jar` 副本，无需 Toolkit。与窗口功能共用一个挂载点，已有窗口数据包无需重新导入。若在此功能已生效时新生成窗口数据包，请使用 **Toolkit 1.1.1 或更高版本**。变更系统框架后需重新生成失效的补丁。
- 在上述 iQOO 9 上，Via 和系统文件管理器打开普通 APK 时都使用 `INSTALL_PACKAGE`，设一次默认即可。使用其他打开方式的应用由系统按实际请求匹配。框架不兼容可能影响系统启动，必要时用 KernelSU 安全模式停用模块。

### 窗口截图限制与 DRM 限制

两项功能独立，使用不同的数据包。**Auxiliary Toolkit 1.1.2** 在本机离线分析，不需要 Root、网络或常驻服务。完成导入后可以卸载 Toolkit。

| 项目 | Toolkit 操作 | 导出文件 | 影响范围 |
| --- | --- | --- | --- |
| 窗口截图限制 | 反编译并分析 | `Window-xxxxxxxx.vap.zip` | 全局窗口策略。原受 `FLAG_SECURE` 保护的内容可能出现在截图或录屏中 |
| DRM 限制 | 扫描并分析 | `Drm-xxxxxxxx.vap.zip` | 可能导致受保护媒体降级或无法播放，兼容性问题也可能影响系统启动 |

1. 在 Toolkit 中选择对应项目，分析成功后点「导出 Auxiliary 数据包」。
2. 在管理应用的「系统增强」中点同名项目展开，点「导入 Toolkit 数据包」，选择刚导出的文件。
3. 阅读提示，确认开启后重启。日后停用会保留本机数据，删除才会清除对应补丁。

窗口功能本身不改变 DRM、截图事件通知、设备策略或敏感内容检查，不保证所有界面都能录制。窗口分析仅支持符合当前匹配规则的未压缩标准 DEX，不支持 DEX 041 容器。

<details>
<summary>数据包里有什么？</summary>

窗口数据包记录两个 SHA-256 摘要和三项定位数据。DRM 数据包记录目标库的存在状态和 SHA-256 摘要。两者都不包含厂商代码、完整 JAR、库文件或可执行脚本。

管理应用会核对本机文件，模块在挂载前再次检查兼容性。系统更新后若提示「补丁未加载」，请在当前系统上重新生成对应数据包。相关资源分别保存在 `/data/adb/vivo_auxiliary/window/` 和 `/data/adb/vivo_auxiliary/drm/`。

</details>

### 控制中心磁贴

在主页「硬件控制」中，点 CPU 或蓝牙行右侧的**方格加号**，确认后按系统提示添加。点行内的名称或状态仍会进入详情页。

- **CPU 核心控制**：收起控制中心并打开核心控制页，不会直接改动核心或开机配置。
- **蓝牙低延迟**：切换当前 A2DP 设备的低延迟状态。已添加的蓝牙磁贴沿用原组件，无需重新添加。

### CPU 核心控制

**勾选表示要禁用的核心，不表示当前在线。** 核心按最高频率分组，实际状态以刷新后的「在线 / 离线」为准。只有提供 `online` 节点的核心可以切换，最终由内核决定是否允许。

| 操作 | 结果 |
| --- | --- |
| 保存配置 | 只保存核心选择和「开机自动应用」开关，不改变当前状态 |
| 保存并立即应用 | 保存配置，并立即按选择切换核心 |
| 清空配置并恢复 | 删除配置，仅恢复本次启动中由 Auxiliary 关闭的核心 |

开启「开机自动应用」并保存后，模块在 Android 启动完成 15 秒后执行一次，不持续锁核。若等待期间 KernelSU 触发软重启，模块会等新一轮启动完成后重新计时。最近一次开机应用的目标、失败项和执行后在线列表见 `/dev/vivo_auxiliary_cpu.log`。

### 蓝牙低延迟

打开系统蓝牙，将 A2DP 耳机设为当前媒体输出，再进入「硬件控制 → 蓝牙低延迟」。可在页面内切换，也可使用[控制中心磁贴](#控制中心磁贴)。蓝牙未开启时，页面提供「蓝牙设置」入口，磁贴不可用。通话和 LE Audio 不使用这条路径。

在「设置规则」中可选择：

- 始终开启
- 指定应用在前台时开启（需要「使用情况访问」权限）
- 低延迟意外掉落时恢复
- 蓝牙音频设备成为媒体输出时开启

**手动关闭会暂停自动化。** 点「恢复自动化」或手动开启即可继续。

切换时，模块结合厂商低延迟标志、切换状态和实际 SBC 编码判断结果。首次使用建议记下原编码，关闭后在同一耳机上核对是否恢复。

## 常见问题

| 现象 | 先检查什么 |
| --- | --- |
| 首页开关灰色，出现「读取模块配置」 | 确认模块已启用且安装后已重启。在 KernelSU 中给 **vivo Auxiliary** 授予 Root 权限，再点「读取模块配置」。Toolkit 不需要授权。 |
| 蓝牙未开启 | 点「蓝牙设置」打开系统蓝牙，再将耳机设为媒体输出。 |
| 蓝牙服务未应答 | 已开启蓝牙但模块没有应答。确认处于主用户、已安装同版模块并重启。若详情提示未收到回执，检查 Zygisk 是否加载到 `com.android.bluetooth`；若提示超时，刷新后再看。排查时可查看 `AuxBluetooth` 标签的启动日志。 |
| 暂不可切换 · 未识别到 vivo 蓝牙接口 | 模块已应答，但当前固件的 A2DP 接口与预期不符。自 v1.2.1 起按公开成员和声明类型解析，需具备连接状态查询及进入、退出接口；未匹配时不切换。 |
| OTA / COTA 开启后仍能检查更新 | 核对[更新应用的目录](#屏蔽云控)，检查元模块是否支持目录替换。使用 Hybrid Mount 时可将本模块切换为 VFS 后重启。 |
| 窗口截图限制显示「其他模块占用」 | 停用其他覆盖 `services.jar` 的模块并重启，再重新分析。 |
| 重启后 CPU 状态与勾选不同 | 确认已开启并保存「开机自动应用」。进入桌面约 30 秒后先刷新，再对照启动日志，避免手动应用覆盖现场。 |
| 系统更新后补丁不再匹配 | Iris 重新安装模块；安装器关闭后再开启；窗口或 DRM 项目用 Toolkit 重新生成本机数据包。 |

**如果设备无法正常启动，请进入 KernelSU 安全模式，停用 vivo Auxiliary 后重启。**

## 从源码构建

<details>
<summary>工具链、环境变量与构建命令</summary>

将 JDK 17+、Python 3、`aapt` 和 `zipalign` 加入 `PATH`，再配置以下环境变量：

| 变量 | 内容 |
| --- | --- |
| `ANDROID_JAR` | Android SDK 35 的 `android.jar` |
| `RES_JAR` | 可选，供 `aapt` 打包资源，默认使用 `ANDROID_JAR`；开发环境使用 SDK 34 |
| `D8_JAR` | 包含 D8 的 R8 JAR，开发环境使用 8.7.18 |
| `APK_SIGNER` | `apksigner.jar` |
| `CXX` | Android ARM64 C++ 编译器，例如 NDK 的 `aarch64-linux-android34-clang++` |
| `CXX32` | Android ARM 32 位 C++ 编译器，例如 NDK 的 `armv7a-linux-androideabi34-clang++` |
| `APK_KEYSTORE`、`APK_PASS_FILE` | 自备单条目密钥库和口令文件的路径。放在仓库外，覆盖升级需使用相同签名 |

在仓库根目录执行：

```sh
python3 build.py
```

构建脚本会重新生成 `build/`，运行蓝牙自动化策略、动画时间线和两类 VAP 数据包测试，然后将管理 APK、Toolkit APK 和模块 ZIP 输出到 `dist/`。模块与管理应用共用 [module.prop](module/module.prop) 中的版本，Toolkit 版本在 [build.py](build.py) 中独立设置。

若有本机未修改的 `services.jar`，可设置 `TEST_SERVICES_JAR` 为其路径，额外验证安装器补丁往返、窗口 VAP 一致性与组合输出。不要将框架文件提交到仓库。

另可运行 `sh tests/BootTest.sh`（需要 `flock`），通过临时文件模拟配置、挂载前处理和 CPU 启动时序。

</details>

<details>
<summary>源码目录</summary>

| 目录 | 职责 |
| --- | --- |
| [app/](app/) | 原生管理界面、快捷磁贴、Root 命令与资源传输 |
| [module/](module/) | KernelSU 安装、挂载前处理、配置与 CPU 控制 |
| [toolkit/](toolkit/) · [framework/](framework/) | 离线分析、数据包格式与本机校验 |
| [installer/](installer/) | 仅在配置时生成安装器与窗口组合副本 |
| [iris/](iris/) | 安装时生成 Iris 补丁 |
| [native/](native/) · [bluetooth/](bluetooth/) · [shared/](shared/) | Zygisk 入口、蓝牙执行端、通信协议与自动化策略 |
| [tests/](tests/) | Java 单元测试与 Shell 启动模拟 |

- 模块 ID：`vivo_auxiliary`
- 管理应用 ID：`io.github.chenmwawa.vivoauxiliary`
- Toolkit ID：`io.github.chenmwawa.vivoauxiliary.toolkit`

</details>

## 致谢与许可

- 感谢 BlassGO 的 [Android FlagSecure Disabler](https://github.com/BlassGO/Android-FlagSecure-Disabler) 为窗口功能提供灵感和 DRM 处理方案。Toolkit 和 VAP 数据包由本项目独立实现，窗口分析参考 [AOSP DEX 格式](https://source.android.com/docs/core/runtime/dex-format)。
- [Zygisk API v4](https://github.com/topjohnwu/zygisk-module-sample/tree/7bb941ac8edfcffd1d23761e401c45ca95409dc1) 头文件保留原作者声明与许可。

组件来源、修改说明及相关许可见 [NOTICE.txt](NOTICE.txt) 和 [LICENSE-TWS.txt](LICENSE-TWS.txt)。
