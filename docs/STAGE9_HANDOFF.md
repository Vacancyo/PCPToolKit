# PCPToolKit · 第九阶段交接与第十阶段计划

日期：2026-12-29。基线：已交付的 PCPToolKit_Stage8.zip。当前交付为第九阶段候选源码，尚需 Android Studio 完整构建和真机回归；不要误记为已通过真机验证。

## 项目定位与持续约束

- PCPToolKit（简称 PCP）由 VacancyoTP 维护；历史上用过 niunaijun 名称。应用是针对 PvZ2 中国版的沙箱启动器和工具箱，不是通用虚拟手机。沙箱已经集成为 `com.pcptoolkit.sandbox`，主项目不再使用旧 BlackBox 运行命名。
- 目标：减小冗余、提高可靠性和可维护性，不为追求文件数量而删除真实功能，不为优化而人为拆分/增加层级。
- 用户确认第四阶段的旧目录数据迁移完成，包括存档，后续账号/位置配置迁移也确认完成。不再支持旧格式恢复；外部数据根使用 sandbox，虚拟媒体目录 SandboxGallery，虚拟 Wi-Fi SSID 为 PCP_Sandbox_Wifi。现有存档、账号、位置、设备指纹、序列号、应用包名均不得擅改。
- 保留多应用导入测试（用户特意要求）；16 个代理进程槽保留。正式目标仍是 PvZ2 官服和渠道服。
- 保留 Pine、AIDL、reflection-processor、keepRules、现行 JNI ABI、有效系统服务和三星/小米渠道兼容。其他支付兼容和 Google 服务暂时保留。PCP 自身脚本、图像识别、PCS、Debug、公告、加密功能不随意改动。
- 上游来源记录、许可证不得删除或改写为自研声明。用户曾将若干上游 MD 放在自己的备份目录，不在提供的项目中；迁移时由用户按原有备份恢复所需记录。本阶段未改 LICENSE 或现有上游 NOTICE。
- 之前删除了 15 个社交娱乐 App 专用兼容、旧版远程日志上传、主页导出数据 ZIP；一次性历史数据迁移已清理。第八阶段主要涉及工具类与既有故障/DEX 恢复路径，之前用户多轮真机测试未发现明显 Bug。第八阶段后用户观察到悬浮窗变速偶有 1–2 秒卡顿；这不是已经确定根因的故障。

## 第九阶段实际修改

### A. 变速

- `FloatingWindowService.kt`：滑块及文本输入通过单个共享 ScheduledThreadPoolExecutor 串行下发，UI 输入约 50ms 合并，滑块松开/输入确认刷新最后值；主线程不再直接同步发送该 IPC。短时间相同请求去重，不永久记忆某次 Binder 成功。偏好值相同不重复写入。脚本线程维持顺序和同步等待，不套用 UI 合并；服务销毁后取消未发送的 UI 请求。已发送的 Binder 调用不能撤销。未改变新进程的原有默认倍率机制，不将持久化 UI 设置误认为进程已应用；Binder API 仍为 void，未增加成功确认或新进程代际协议。
- `SandboxProcessManagerService.java`：在进程注册表锁下快照活动线程，单独的变速分发锁维持顺序；IPC 前再次核实注册记录和 Binder，跨进程调用不再占据注册表锁。保持原多进程分发策略。
- `SpeedHook.cpp`：使用四个独立时钟域的锚点（MONOTONIC、MONOTONIC_RAW、BOOTTIME、REALTIME），同一版本的原子读写，变速连续，不以绝对 epoch 纳秒乘新倍率；范围保护、相同倍率短路。时钟读取不获取互斥锁，写入期间短暂重试。保留原 libSrc.so、Dobby、时钟 hook 目标和游戏调用方过滤逻辑。现存 Dobby 初始化以及系统时间调整的其他行为不做全面重构。

### B. Framework

- 删除 24 个 `getWho()` 无条件返回 null、且未覆写有效注入路径的代理。25 个原先注册的空代理中保留两个构造时存在 Android 类初始化副作用的 `ApkAssetsProxy`、`ResourcesManagerProxy`，其余删除（含一个未注册 BrowserEngineProxy）。
- 删除无外部源码引用的 SandboxResourcesManager、StubHelper。
- 清理注册和导入、重复的 IJobServiceProxy 注册、无调用的 areCriticalHooksInstalled（曾仅按名称检查，还将空 IContentProviderProxy 误列为关键项）；实际 ContentProviderStub、SystemProviderStub、VirtualMediaProviderStub 及 delegate 保留。HookManager 不再把返回等同于安装成功，ClassInvocationStub 记录空目标跳过；其他复杂 Hook 仍须实际验证。
- 保留所有有效 Hook 的原本注册代码相对顺序；原容器本身仍是 HashMap，不保证任何固定迭代顺序。

### C. Mirror

- 对删除后的源码、AIDL、Native、配置等做保守标识符扫描；包括原始接口、生成 MirrorXXX/XXXContext/XXXStatic、嵌套名、字符串，以及跨文件原名称。只删除 50 个无跨文件引用的文件。
- 初审曾发现 104 个候选，但进一步保守核查后，仍存在名称歧义或重要平台/厂商族风险的文件保留（包括 WebView、Huawei、MTK、定位和 PackageInstaller 等）。不能将静态扫描等同于完整编译或动态覆盖证明。
- reflection-processor 和 keepRules 未变；不对使用中的 Mirror 接口内部方法进行大规模修改。

### D. Core

- 删除无引用 XiaomiPermissionManager；实际小米游戏服务、支付、厂商权限代理仍保留。
- 删除 AppSystemEnv 空预安装列表及 SandboxSystem 的无效遍历；保留所有已有白名单和十个核心服务。
- 删除未使用的 JUnit JAR 配置/入口、仅供无引用诊断方法使用的 JAR 哈希/定义缓存；旧哈希仅被保存，并未比较预期哈希，故不是完整性校验。保留 empty.jar 回退、实际 JAR 文件缓存、大小与存在性校验及 SandboxActivityThread 所调用的 clearCache；不更改构建依赖或测试框架，不删磁盘上旧数据文件。

## 文件数量（仅 Java 目录）

| 目录 | Stage 8 文件/行 | Stage 9 文件/行 |
|---|---:|---:|
| mirror | 212 / 4395 | 162 / 3700 |
| framework | 118 / 22134 | 92 / 17968 |
| core | 64 / 12935 | 63 / 12498 |
| 合计 | 394 / 39464 | 317 / 34166 |

减少 77 个 Java 文件、5298 行（三目录，包含空行）；不代表整个 app 或 APK 缩减同样比例。新增一个现有 cpp/tests 目录下的宿主机回归测试，不进入 Android 构建。

## 验证记录与局限

- 源码差异核查、删除类标识符及生成类交叉引用复查无残留；未修改 Manifest、AIDL、Pine、处理器、keepRules、依赖、数据文件或 native hook 目标。
- 用 Linux g++ 编译实际 SpeedHook.cpp（仅替换 Android/JNI 日志、Dobby/xdl 外部入口为测试桩），启用 UBSan。四时钟域、多倍率、连续性、重复设置、超界保护、实际被 hook 的 libc 包装函数、非游戏调用过滤、15,000 次写入与四线程并发读取，连续六次通过。
- Android Gradle wrapper 尝试执行 `:app:compileDebugJavaWithJavac :app:compileDebugKotlin --offline`，未能启动 Gradle：9.6.0 发行包未缓存，下载镜像网络不可达；当前环境无 Android SDK/NDK、javac/Kotlin 编译器，也未能执行 Android 单元/仪器测试。未宣称完整编译通过。宿主项目 CMake 测试也因环境无 cmake 未运行。
- 仍需设备验证 UI 合并及 Binder 时序、实际 Dobby hook、渠道登录、游戏帧时间和启动退出；无法确认卡顿消失或保证无 Bug。

### 宿主机复现（Linux，g++）

在源码根目录执行（测试不用真实游戏或 Android SDK，测试桩只建立在临时目录）：

```bash
tmp=$(mktemp -d)
mkdir -p "$tmp/android"
printf 'struct JNIEnv;\n' > "$tmp/jni.h"
cat > "$tmp/android/log.h" <<'STUB'
#pragma once
#define ANDROID_LOG_ERROR 6
#define ANDROID_LOG_DEBUG 3
inline int __android_log_print(int, const char *, const char *, ...) { return 0; }
STUB
cpp=apps/android/app/src/main/cpp
g++ -std=c++17 -O2 -pthread -fsanitize=undefined -fno-sanitize-recover=all \
    -I"$tmp" -I"$cpp/sandbox" "$cpp/tests/SpeedHookClockTests.cpp" -o "$tmp/speed-test"
"$tmp/speed-test"
```

### Android Studio / Codex 新工作区回归清单

1. 保留现有第八阶段副本，别清空手机沙箱数据。完整同步 Gradle，运行 :app:assembleDebug、:app:testDebugUnitTest；按现有工具链测试 Native 构建。
2. 如发现 Java generated Mirror 名报错，先记录准确类名并检查原始 Mirror 对应文件，不要删除 keepRules 或跳过注解处理掩盖问题。
3. 原存档覆盖升级、应用启动、退出并重启、任务清理后重新启动、返回游戏、多 APK 导入/切换。
4. 官服及现有渠道服的登录/网络、存储读取、音频、微信/支付宝等仍有效的渠道依赖（有条件再验证）。
5. 悬浮窗拖动 1→5→1，快速来回、0.05、10、文本编辑及确认、相同倍率再次提交、脚本连续变速、脚本和悬浮窗混用、退出/重新打开后再设同一倍率；观察是否仍出现卡顿/时间跳变。测速可采集 frame time/Perfetto 或 Android Studio Profiler；不以宿主机测试替代真机帧率判断。
6. 检查当前 app 端显示的是请求倍率而非 Binder 成功确认；若实测重启时遇到过期请求问题，下一阶段考虑进程代际/显式目标、结果确认，与生命周期优化一起实施，不在本次扩大 AIDL。

## 第十阶段候选（需用户逐项确认，勿直接实施）

1. SandboxEngine：清理重复启动/服务查询、状态变量、无效公开方法；不盲目拆分。
2. HookManager 和反射运行时：实际初始化时序、反射查找缓存、状态检测及方法匹配性能；确认保留的两个构造型空代理是否可去除；剩余 Mirror 候选需编译和渠道测试。
3. Google 专属兼容：审查 GmsCore、GmsProxy、GoogleAccountManagerProxy、白名单，区分通用 Android 账号服务；用户以前明确要求暂时保留。
4. SandboxGallery、虚拟 MediaStore：目前仍有实际路由，先按官服/渠道服采样调用，再决定缩减；不能假定游戏没有照片或媒体访问。
5. 数据模型/Parcelable：消除重复转换和复制，保持存储格式与 AIDL/Parcel ABI；如确需不兼容更改先制定迁移。
6. 进程生命周期：退出游戏后后台进程、保活、Binder、线程和资源释放；确保返回游戏和任务清理后重启不退化。变速请求代际以及结果确认如有必要在此完善。
7. 可测量性能：Binder 查询缓存及失效、反射缓存、日志构造开销、设备环境检测缓存、I/O 与 Native/JNI 调用开销；先做 profiling 再决定。
8. 三星、其他支付、小米渠道等仅复评，不默认删除；Pine、AIDL、reflection-processor、多应用导入等并非未完成删除任务。
9. 第九阶段候选中尚未证明冗余的代码不计为缺陷；若需要进一步缩减，必须依靠构建、实际调用与设备回归。

## 新对话起始提示

“这是我的 PCPToolKit 工作区，我是 VacancyoTP。请先阅读 docs/STAGE9_HANDOFF.md，检查实际工作区版本与 Git 状态。第九阶段已经完成源码修改，但尚待我 Android Studio 构建及真机测试。不要擅自删除数据或修改既有兼容配置，不要自动展开第十阶段。待我确认真机结果及第十阶段范围后，再继续。所有修改以当前工作区为准，优先减少真实冗余，不增加不必要的目录层级。”

## 附录：第九阶段删除文件清单（相对于 sandbox/）

- `core/system/permission/XiaomiPermissionManager.java`
- `framework/client/SandboxResourcesManager.java`
- `framework/service/AndroidIdProxy.java`
- `framework/service/AudioRecordProxy.java`
- `framework/service/AuthenticationProxy.java`
- `framework/service/BrowserEngineProxy.java`
- `framework/service/ClassLoaderProxy.java`
- `framework/service/DeviceIdProxy.java`
- `framework/service/FeatureFlagUtilsProxy.java`
- `framework/service/FileSystemProxy.java`
- `framework/service/IAttributionSourceProxy.java`
- `framework/service/IContentProviderProxy.java`
- `framework/service/IDnsResolverProxy.java`
- `framework/service/ISettingsProviderProxy.java`
- `framework/service/ISettingsSystemProxy.java`
- `framework/service/ISystemSensorManagerProxy.java`
- `framework/service/IWebViewUpdateServiceProxy.java`
- `framework/service/IXiaomiAttributionSourceProxy.java`
- `framework/service/IXiaomiMiuiServicesProxy.java`
- `framework/service/IXiaomiSettingsProxy.java`
- `framework/service/LevelDbProxy.java`
- `framework/service/MediaRecorderClassProxy.java`
- `framework/service/MediaRecorderProxy.java`
- `framework/service/ReLinkerProxy.java`
- `framework/service/SQLiteDatabaseProxy.java`
- `framework/service/StubHelper.java`
- `framework/service/SystemLibraryProxy.java`
- `mirror/android/app/AlarmManager.java`
- `mirror/android/app/ClientTransactionHandler.java`
- `mirror/android/app/ContextImplICS.java`
- `mirror/android/app/LoadedApkICS.java`
- `mirror/android/app/LoadedApkKitkat.java`
- `mirror/android/app/PendingIntentJBMR2.java`
- `mirror/android/app/PendingIntentO.java`
- `mirror/android/app/ServiceStartArgs.java`
- `mirror/android/app/SharedPreferencesImpl.java`
- `mirror/android/app/servertransaction/ActivityLifecycleItem.java`
- `mirror/android/app/servertransaction/ActivityResultItem.java`
- `mirror/android/app/servertransaction/TopResumedActivityChangeItem.java`
- `mirror/android/content/ClipboardManagerOreo.java`
- `mirror/android/content/ContentProviderClientQ.java`
- `mirror/android/content/IClipboard.java`
- `mirror/android/content/PeriodicSync.java`
- `mirror/android/content/SyncAdapterTypeN.java`
- `mirror/android/content/SyncRequest.java`
- `mirror/android/content/pm/ApplicationInfoP.java`
- `mirror/android/content/pm/LauncherApps.java`
- `mirror/android/hardware/display/IDisplayManager.java`
- `mirror/android/location/GpsStatusL.java`
- `mirror/android/location/RoutePassportL.java`
- `mirror/android/net/wifi/WifiManager.java`
- `mirror/android/net/wifi/WifiScanner.java`
- `mirror/android/os/BaseBundle.java`
- `mirror/android/os/BundleICS.java`
- `mirror/android/os/DropBoxManager.java`
- `mirror/android/os/MemoryFile.java`
- `mirror/android/os/health/SystemHealthManager.java`
- `mirror/android/renderscript/RenderScriptCacheDir.java`
- `mirror/android/rms/HwSysResImplP.java`
- `mirror/android/service/notification/StatusBarNotification.java`
- `mirror/android/telephony/CellInfoCdma.java`
- `mirror/android/telephony/CellInfoGsm.java`
- `mirror/android/telephony/NeighboringCellInfo.java`
- `mirror/android/telephony/SmsManager.java`
- `mirror/android/view/CompatibilityInfoHolder.java`
- `mirror/android/view/DisplayAdjustments.java`
- `mirror/android/view/HardwareRenderer.java`
- `mirror/android/view/RenderScript.java`
- `mirror/android/view/SurfaceControl.java`
- `mirror/android/view/ThreadedRenderer.java`
- `mirror/android/widget/RemoteViews.java`
- `mirror/android/widget/Toast.java`
- `mirror/com/android/internal/content/NativeLibraryHelper.java`
- `mirror/com/android/internal/policy/PhoneWindow.java`
- `mirror/java/io/FileSystem.java`
- `mirror/java/lang/ThreadGroupN.java`
- `mirror/libcore/io/ForwardingOs.java`
