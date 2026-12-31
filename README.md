# vivo Auxiliary

面向 vivo / iQOO OriginOS 的 KernelSU 增强模块，配套独立的原生 Android 管理应用。一个模块管理动画、系统更新、Iris 缓存、窗口截图限制、CPU 核心和蓝牙低延迟。

**当前为公开预测试版。** 前往 [Releases](https://github.com/CHENMWawa/vivo-auxiliary/releases) 下载同一版本的模块 ZIP 和管理 APK。可选的 **Auxiliary Toolkit** 有独立版本号，只在生成窗口数据包时需要。GitHub 自动生成的 Source code ZIP 不是安装包。

## 安装与升级

- 开发环境：V2171A，OriginOS / Android 15，`PD2171_A_15.3.19.0.W10`，KernelSU 3.3.2，Hybrid Mount 6.2.5（VFS），Zygisk Next 1.5.2。管理应用 Android 14 起，蓝牙执行层为 ARM64，依赖 vivo 蓝牙接口。其他固件未验证。
- 由 KernelSU 授予管理应用 Root 权限，供读取模块配置、管理动画和操作 CPU 使用。系统挂载需要挂载组件；只有蓝牙功能需要 Zygisk。

1. 从 v1.0.0 升级前，先另存模块 `system/media/` 中要保留的两个动画 ZIP。新版不内置动画，不自动迁入旧资源或旧 CPU 配置。
2. 如果使用独立的 TWS Latency，先暂停自动化，关闭已开启的直切或游戏场景，确认编码恢复，再取消它在 LSPosed 中的系统蓝牙作用域。两个应用可以并存，同一时间只使用一个执行端。旧 CPU 开机控制模块也应停用。
3. 安装 `vivo_Auxiliary-版本.apk`，在 KernelSU 中安装或覆盖 `vivo_auxiliary-版本.zip`，重启后打开应用。模块 ID 为 `vivo_auxiliary`，应用 ID 为 `io.github.chenmwawa.vivoauxiliary`。

## 功能

**全新安装时所有功能默认关闭。** 仅在用户开启开关或确认应用资源后生效。重启保留选择。覆盖安装会保留已有配置；从 pre.2 及更早版本升级时，安装脚本会把旧版默认开启的项目记入配置，已有开关值优先。

| 项目 | 初始设置 | 操作 |
| --- | --- | --- |
| 开机、关机动画 | 系统默认 | 各自导入、预览、应用、启停、导出和删除 |
| 屏蔽 OTA、COTA | 分别关闭 | 仅覆盖 `system/app/Updater` 和 `system/app/COTA`，不改 PackageInstaller |
| Iris 缓存复用 | 关闭 | 复用调节亮度时的 Iris HIDL 服务，未匹配时仅跳过此项 |
| 窗口截图限制 | 未导入、默认关闭 | Toolkit 离线分析，管理应用导入后可启停、删除 |
| DRM 限制 | 未导入、默认关闭 | Toolkit 离线分析，管理应用导入后可启停、删除 |
| CPU 核心控制 | 无禁用配置，开机应用关闭 | 按最高频率分组，刷新状态、保存、立即应用和恢复 |
| 蓝牙低延迟 | 不主动切换，自动化全关 | A2DP 直切、快捷磁贴和四项自动化 |

### 动画与系统增强

选择带根目录 `desc.txt` 的现成 Android 动画 ZIP，确认分辨率、帧率、帧数和大小，可在应用前播放缩略预览。支持按 `p`、`c`、`f` 段的帧序列、重复和停顿预览，不模拟完整系统渲染效果。应用和导出均保留 ZIP 原始字节，不制作动画或转码。关闭「使用自定义动画」可恢复系统默认并保留 ZIP；删除才会移除已保存的资源。

动画、OTA、COTA 和 Iris 设置在重启后生效。配置与动画保存在 `/data/adb/vivo_auxiliary/`，独立于模块目录。`post-fs-data.sh` 和 `late-load.sh` 共用挂载前处理，按配置生成 `.replace` 和硬链接。开机和关机动画分别使用 `media/bootanimation.zip`、`media/shutanimation.zip`，无需常驻进程。

开启 OTA 或 COTA 屏蔽时，会提示元模块需要支持目录替换。已在 Hybrid Mount 6.2.5 的 VFS 模式下验证；其他模式若无效，可尝试将本模块切换为 VFS 后重启。模块不改动元模块设置，不检查机型。目标仅为 `/system/app/Updater` 和 `/system/app/COTA`。其他安装路径、独立的更新入口或 `/data/app` 中的更新副本不在这两条规则内。

### Iris 缓存复用

每次从关闭切换到开启时，先阅读风险提示 5 秒，再点「确定」。关闭不需等待。调节亮度时，若已持有 Pixelworks Iris 的 HIDL 引用，则复用该引用，避免反复查询 AIDL 服务；无缓存时保留原查找流程。仅在 iQOO 9（V2171A）OriginOS 5 / Android 15 `PD2171_A_15.3.19.0.W10` 上观察到复用，未测量功耗或延迟收益。未验证的设备或固件可能出现亮度异常、系统不稳定或无法启动；必要时通过 KernelSU 安全模式停用模块。

不按机型、版本号或固定固件摘要放行。安装时由 [IrisPatch](iris/IrisPatch.java) 在本机 `vivo-services.jar` 的未压缩标准 DEX 中识别 `DisplayEnhanceIrisConfig.getService()`、服务字段和分支。匹配后生成本机副本，安装结束移除辅助 DEX。无法匹配时仅跳过 Iris，不向未知偏移写入。启动时只挂载与本机输入或产物对应的副本；系统框架改变后需重新安装模块。仓库和发行包均不含厂商 JAR。

### 窗口截图限制 · Toolkit 1.1.0

1. 若有 FlagSecureDisabler 或其他覆盖 `services.jar` 的模块，先在 KernelSU 停用，再重启。可以与安装 Auxiliary 模块共用这次重启。
2. 安装可选的 `vivo_Auxiliary_Toolkit-v1.1.0.apk`，打开「反编译并分析」。匹配后选择「导出 Auxiliary 数据包」，通过系统文件选择器保存 `Window-xxxxxxxx.vap.zip`。Toolkit 不使用 Root、无需网络、无常驻服务。
3. 在主应用的「系统增强 → 窗口截图限制」导入该文件。确认开启并重启。导入后可卸载 Toolkit。停用保留本机补丁，删除清除补丁；修改重启生效。数据包不是 KernelSU 安装包。

此项为**全局窗口策略**，启用后原本受 `FLAG_SECURE` 保护的窗口内容可能进入截图或录屏。它不修改 DRM、截图事件通知、设备策略和敏感内容检查，不保证所有界面都能录制。框架不兼容可能影响启动；若无法正常开机，使用 KernelSU 安全模式停用模块。

### DRM 限制

安装 Toolkit 1.1.0 后，在「DRM 限制」中点击「扫描并分析」。Toolkit 检查 `/system/lib/liboemcrypto.so`、`/system/lib64/liboemcrypto.so`、`/vendor/lib/liboemcrypto.so`、`/vendor/lib64/liboemcrypto.so`，记录存在文件的 SHA-256，并可导出 `Drm-xxxxxxxx.vap.zip`。在主应用的「系统增强 → DRM 限制」导入，确认开启并重启。停用保留本机数据包，删除清除补丁；修改重启生效。导入后可卸载 Toolkit，数据包不是 KernelSU 安装包。

此功能以空文件覆盖本机的 `liboemcrypto.so`，使 DRM 保护失效，受保护媒体可能降级或无法播放。此方式为强制替换，并非原生修复；系统不兼容可能影响启动。若无法正常开机，使用 KernelSU 安全模式停用模块。数据包只记录四个路径的存在状态和 SHA-256，不含库文件。模块在挂载前核对本机库；系统更新后若不再匹配，需重新生成数据包。

Toolkit 是专用离线分析工具：窗口部分只还原目标窗口判断、显示对应的指令和表达式；DRM 部分只检查上述四个路径并显示文件大小。窗口 VAP 只记录两个 SHA-256 和三项定位数据；DRM VAP 只记录四个路径的存在状态和 SHA-256。数据包不含厂商代码或库文件，也不接受脚本、任意写入指令或整包 JAR。管理应用在本机核对方法、字段或库哈希，生成并校验产物，模块在挂载前检查框架版本、库哈希和窗口模块冲突。系统更新后若不再匹配，需重新生成对应数据包。

窗口匹配目前验证样本为上述 OriginOS 5 / Android 15 固件，支持符合当前匹配规则的标准、未压缩 DEX；不支持 DEX 041 容器。自定义资源目录 `window/`、`drm/` 位于 `/data/adb/vivo_auxiliary/`。源码见 [toolkit/](toolkit/) 和 [framework/](framework/)。

### CPU

勾选表示**要禁用**的核心。保存配置不会更改当前状态；「保存并立即应用」按配置切换。开启「开机自动应用」后，在 Android 启动完成 15 秒后执行一次，不持续锁核。若 KernelSU 在等待期间触发软重启，上一轮回调作废，新一轮启动完成后重新计时。最近一次开机应用的目标、失败项和执行后在线列表记录在 `/dev/vivo_auxiliary_cpu.log`。

「清空配置并恢复」仅恢复本次启动中由此模块关闭的核心。有 `online` 节点的 CPU 均可选，CPU4 无特殊规则。能否切换由内核决定，以读回状态为准。

### 蓝牙低延迟

将 A2DP 耳机选为当前媒体输出。开启前记下原编码，开启后检查厂商低延迟状态和 SBC，关闭后核对原设备与原编码。通话和 LE Audio 不使用这条路径。快捷磁贴可在蓝牙页添加。

- 规则：始终开启、指定应用在前台时开启、意外掉落时恢复、成为活动媒体输出时开启。按应用规则需要系统「使用情况访问」权限。手动关闭会暂停自动化，点击恢复或手动开启可继续。
- `zygisk/arm64-v8a.so` 在 `com.android.bluetooth` 主进程中加载内嵌 DEX，通过蓝牙应用类加载器访问 `GameModeManager.mSbcLL`、`SbcLowLatancy` 和 `A2dpService`。调用厂商切换接口后结合 pending、低延迟标志和实际编码确认结果。只读取系统游戏状态，不模拟游戏场景。
- 管理页和磁贴共用状态，通过定向有序广播通信。蓝牙进程读取规则和前台命中结果，无需 LSPosed、Shizuku 或独立 Root 服务。

## 构建

JDK 17+、Python 3、`aapt` 和 `zipalign` 需在 PATH 中。设置以下环境变量，然后在仓库根目录执行 `python3 build.py`。

| 环境变量 | 内容 |
| --- | --- |
| `ANDROID_JAR` | SDK 35 的 `android.jar` |
| `RES_JAR` | 可选，供 `aapt` 打包资源，默认同上；本次使用 SDK 34 |
| `D8_JAR` | 含 D8 的 R8 JAR，本次使用 8.7.18 |
| `APK_SIGNER` | `apksigner.jar` |
| `CXX` | Android ARM64 C++ 编译器，例如 NDK 的 `aarch64-linux-android34-clang++` |
| `APK_KEYSTORE`、`APK_PASS_FILE` | 自备的单条目密钥库和口令文件路径，保存在仓库外，覆盖升级需使用同一签名 |

主版本来自 `module/module.prop`，Toolkit 独立版本在 `build.py`。构建运行蓝牙策略、动画 ZIP 时间线和 VAP 读写测试，再生成管理 APK、Toolkit APK 和内嵌蓝牙 DEX 的模块 ZIP，产物在 `dist/`。`build/` 每次重新生成。另可在仓库根目录执行 `sh tests/BootTest.sh`（需 `flock`），用临时文件模拟开关、CPU 节点和 Android 启动时序。

## 来源

- 模块作者：ChatGPT。动画和 CPU 功能源自 Chenmw 的 `custom_boot_shutdown_animation` 与 `chenmw_cpu4`，更新屏蔽和 Iris 源自 Operit 的 `vivo_ota_cota_block` 与 `iris_hidl_cache`。
- 蓝牙逻辑、磁贴及原生界面基于 [TWS Latency v0.3.0](https://github.com/CHENMWawa/tws-latency/tree/v0.3.0) 修改，保留 [Apache-2.0 许可](LICENSE-TWS.txt) 与[修改声明](NOTICE.txt)。
- 窗口与 DRM 功能的方案来自 BlassGO 的 [Android FlagSecure Disabler](https://github.com/BlassGO/Android-FlagSecure-Disabler)，感谢原作者。Toolkit、VAP 与数据包由本项目独立实现，参考 [AOSP DEX 格式](https://source.android.com/docs/core/runtime/dex-format)。
- [Zygisk API v4](https://github.com/topjohnwu/zygisk-module-sample/tree/7bb941ac8edfcffd1d23761e401c45ca95409dc1) 头文件保留原作者声明及许可。
