# PCP 内置沙箱子系统

## 第八阶段：业务遗留、运行时精简及性能优化（当前版本）

- 基于第七阶段交付源码。删除主页游戏数据 ZIP 导出按钮、专属归档和校验实现、
  专用目录聚合及仅由该功能调用的宿主 API。不影响通用 ZIP 工具、文件管理、
  脚本导入导出、诊断分享、实际沙箱目录或用户过去导出的文件。
- TrieTree 查找不再构造临时 TrieNode/LinkedList，每个字符直接一次子节点查找；
  插入时仅在需要时分配子节点列表，终止节点才保存前缀文本，保留空字符串、
  最先匹配前缀、重复添加及未找到时的行为。ArrayUtils 保留精确类型匹配及序号语义。
- MethodParameterUtils 简化空值判断和接口集合转换，不引入 Binder 安装状态缓存。
  FileUtils 直接写入字节数组，文件复制 transferTo 无进展时回退到限长缓冲复制，
  不能完整复制时报告 IOException；不修改删除目录、符号链接或存档格式。
  JarUtils 保留临时文件写入后重命名的策略并优化流关闭、SHA-256 转换；
  Md5Utils UTF-8 摘要输出不变。AbiUtils 在导入检查时重新读取 APK，
  避免同路径被替换后沿用旧 ABI 判断，并修复 ARM ABI 目录前缀匹配。
- TransactionThrottler 不再对没有失败/节流状态的普通 reset 输出 DEBUG 日志，
  保留节流阈值、计时单位及其他诊断；不关闭全局日志，不修改厂商识别或设备指纹。
- 移除 CrashMonitor、NativeCrashPrevention、SimpleCrashFix、StackTraceFilter。
  消除重复默认异常处理器、丢失堆栈的过滤、定时健康检查和强制 GC。
  现有 CrashHandler 负责每进程一次安装、保留完整异常堆栈、写入原 crash_logs 目录、
  调用既有回调和原默认处理器；对日志/回调/处理器失败均兜底，
  原处理器缺失、抛错或返回时终止当前故障进程，避免黑屏挂起。
  不承诺恢复原生信号导致的崩溃。保留 ContextWrapper 原有反射准备逻辑，
  不新增底层 Hook；诊断导出包含 CrashHandler 日志标签。
- 移除 DexCrashPrevention 与 DexFileRecovery：其启动监控大多只打印日志，
  旧恢复路径可能把不相关的其他 APK、宿主 APK 或系统 APK 作为 DEX 替代。
  ClassLoaderProxy.getWho() 原本返回 null，ClassInvocationStub 因此未注入；
  保留该类、注册及其他类加载逻辑，仅移除无效 DEX 检查和替换分支。
  不再把 APK 的固定大小或 classes.dex 是否存在作为统一合法性门槛；
  正常安装、DEX 加载和 Split APK 路径仍交由现有引擎、Android 类加载器及原生实现。
- AIDL、Pine、Reflection Processor、Manifest、原生代码、数据模型、16 槽位、
  既有游戏 Hook、登录支付/厂商兼容、存储及多应用导入不变。
- 本阶段新增普通单元回归测试 UtilityRegressionTest，不打包到生产源码。
  宿主 JDK 使用临时 Android stub 编译并运行工具及异常处理测试：
  30,000 次随机 Trie 查找和数组匹配对照、新旧参数/MD5 结果一致性、文件复制、
  SHA-256、失败的临时文件复制保留原目标、同路径 APK 替换后的 ABI 检查、
  节流 reset、异常日志和原处理器委托/失败兜底。未在 Android 设备执行这些回归测试；
  APK 构建因 Gradle 9.6.0 下载网络不可达而未完成。

升级：同签名覆盖安装，不删除或清空宿主/游戏数据，不需要新迁移。
重点真机验证现有存档、官方包与可用渠道包启动、文件读写、APK/Split 更新、
脚本与文件管理、诊断导出，以及正常退出和异常退出后再次启动。
上述优化的实际启动速度、帧时间、GC 和内存收益尚未做真机性能测量。

以下是历史阶段记录，并不代表当前版本仍含所列旧代码。

## 第七阶段：历史命名清理与工具类精简（历史记录）

- 基于用户已完成真机验证的第六阶段。用户确认历史存档、账号、位置配置和导入记录
  已迁移成功，且不需要恢复旧格式。移除 LegacyParcelNames、两种历史数据模型别名及
  读后重写逻辑，回归 Android Parcel 原生读取。现有字段顺序、文件名和数据目录不变。
  不删除磁盘上的任何用户存档或早期备份。早于第六阶段的旧格式不能直接导入本版。
- 移除不再使用的 QQUtils、HackAppUtils、ReflectionClass、SystemHookManager、
  GlobalContextWrapper、SafeContextWrapper、UIDSpoofingHelper；移除 QQ 日志入口及
  无用导入。Reflector 统一使用 sandbox.reflection.utils 下的实现，保留原
  findMethodByFirstName 方法和其它调用行为。
- 精简文件、数组、组件、JAR、MD5、设备检测、存储权限及少数辅助类无引用方法。
  保留对未来 Android 版本适配有价值的组件解析、权限提示、厂商识别和反射辅助方法；
  保留当前应用调用、崩溃诊断和 DEX 恢复机制。
- 主题名称统一为 SandboxTheme、内部 UID 获取方法统一为 getSandboxUid；
  日志及虚拟用户/设备策略显示名称改为 PCP Sandbox，虚拟 Wi-Fi SSID 按用户确认
  改为 PCP_Sandbox_Wifi。删除已结束的旧名称兼容分支；现有设备指纹和序列号
  不变（包含 BBX 字样的固定数据值不是代码命名）。保留历史来源记录与相应许可证义务。
- AIDL、Pine、反射处理器、16 槽位、当前游戏 Hook、导入多应用测试能力及其他
  已保留的登录/支付适配逻辑不作修改。
- Android 测试中的历史迁移用例替换成当前 Parcel 模型回归用例。所有 540 个 Java 文件
  通过 JDK 语法解析，17 个 XML 可正常解析。Reflector、ArrayUtils 和 Md5Utils
  通过宿主 JDK 编译和运行测试。Gradle Wrapper 仍因 Network is unreachable
  无法下载 Gradle 9.6.0，未完成 APK 编译；Android 回归用例尚未在设备运行。

升级：保留第六阶段完整备份，同签名覆盖安装，不卸载或清除数据。
优先验证原导入列表、存档加载、登录、关卡、文件读写及退出再启动。
如需恢复旧格式数据，应在独立环境使用旧版本先转换，不要将旧配置直接覆盖本版。

以下均为历次阶段的历史说明，不代表本阶段仍含所列旧名称或迁移逻辑。

## 第六阶段：数据模型与反射命名规范化（历史记录）

- 基于已由用户完成真机验证的第五阶段。13 个遗留 B/Bz 数据模型改为 Sandbox 前缀，
  包括 SandboxPackage、SandboxPackageSettings、SandboxUserInfo、SandboxAccount、
  SandboxLocation、SandboxSyncLedger、SandboxRoutePassport 等。
- 5 个 AIDL Parcelable 声明文件和 3 个接口文件的模型类型引用同步改名；
  `IB*` 接口本身的名称、方法、顺序、参数结构以及 Binder 描述符不变。
  不改变数据目录、文件名、数据库表、Manifest、Pine、系统代理功能或游戏 Hook。
- Reflection 运行时为 SandboxReflection，处理器为 SandboxReflectionProcessor，
  15 个注解改用 Mirror 前缀（如 MirrorClass、MirrorField）；生成包装类改为
  Mirror 前缀（如 MirrorActivityThread），Context、Static 接口后缀不变。
  更新 Mirror 模型类名映射及 R8 keep 规则；Gradle 注解处理器仍为独立模块。
- 持久化兼容：LegacyParcelNames 增加明确的旧模型全限定类名映射（含嵌套类型），
  原有历史包前缀仍保留。Parcel 字段顺序与写入格式不变。
  对仍含第五阶段模型名的记录，读取前保存 `*.pre-stage6-models` 原始字节，
  包记录正常扫描时重写；账号与位置配置成功完整读取后使用原 AtomicFile 写入机制保存新名字。
  两个极小旧名适配类 BUserAccounts、BLocationConfig 仅供 Android readHashMap
  读取先前记录，读取后转换为新类型。请暂时保留它们与 LegacyParcelNames。
- 位置模型旧读取顺序与原写入顺序存在 speed/bearing/accuracy 错位；
  修正读取顺序以匹配原有写入顺序，避免迁移时再次交换字段。历史已错位的数据无法凭空恢复。
- 不修改先前保留的虚拟设备/用户返回值或上游来源信息、历史识别字符串。
  16 槽位、媒体存储、多应用导入、Google、三星及登录支付兼容均保留。

### 升级、验证与后续清理

备份宿主私有数据及外部沙箱数据，完全退出 PCP 和游戏，同签名覆盖安装。
不要卸载、清除数据或直接降级到第五阶段；旧版无法读取新类名记录。
验证导入列表、原存档、账号、登录、关卡、数据读写及重启。
迁移后的备份文件可在确认不再回退后清理，当前 `package.conf`、`accounts.conf`、
`fake-location.conf` 等正常文件不可删除。两个旧名适配类只有在确认所有历史
Parcel map 都已成功重写且不再需要导入旧记录后才宜移除。

验证：全部 551 个 Java 文件通过 JDK 语法解析；静态核对注解生成命名及导入、
AIDL 等价性、XML 和旧引用。Reflection 运行库在宿主 JDK 编译并执行构造、静态/
实例字段读取、字段设置及方法调用测试；借助宿主 Parcel stub 验证旧类名映射、拒绝未列明类型及原始备份字节。新增 Android Parcel 兼容测试，尚未在
Android 设备上执行。Gradle Wrapper 下载仍因 Network is unreachable 失败，
没有完成 APK 编译或第六阶段真机验证。

## 第五阶段：内部命名规范化和低风险精简（历史记录）

- 第四阶段的数据迁移已由用户在真机验证，现移除一次性迁移类、启动入口及专用测试。
  不执行额外磁盘迁移，不删除用户已有数据、备份或媒体索引；`sandbox` 根目录和
  `SandboxGallery` 路径不变。旧版 Parcelable 类名兼容仍保留。
- 26 个普通 Java 类改为 Sandbox 前缀或直接使用功能名称，例如
  `SandboxEnvironment`、`SandboxActivityThread`、`SandboxPackageManager`、
  `SandboxProcessManagerService`、`FileUtils`。同步内部调用及进程判定，
  未改变 AIDL 描述符、持久化模型、Mirror 生成体系、Pine、游戏逻辑。
- 宿主服务进程为 `:sandbox`；三个私有 Provider authority 使用
  `.sandbox.SystemCallProvider`、`.sandbox.FileProvider`、`.sandbox.MediaProvider`，
  内部 AppConfig 键为 `Sandbox_client_config`，私有媒体 URI 参数为 `sandbox_user_id`。
  公共的 Android `media` authority、真实应用包名、数据库表及列均不变。
  通知渠道 ID 已改名；升级后系统可能按新渠道默认设置通知，旧私有 Provider URI
  不再有效，重新分享或生成 URI 即可。未主动更改游戏可读的虚拟设备/用户值。
- 移除 ContextHub、PersistentDataBlock、RoleManager、StorageStats、WifiScanner
  五个代理及专属无引用镜像类；普通 Wi-Fi、存储管理、联网等保持不变。
- 移除未启用的宿主 VPN 服务、专属 VPN 代理、其在 ConnectivityManager 上的
  VPN 方法扫描、配置开关、Manifest 服务及 BIND_VPN_SERVICE 权限；常规网络代理不变。
  移除已无引用的 `getXPModuleConf()`。未删除设备上的任何配置文件。
- 16 槽位、多应用导入、媒体存储、Google 账号、三星及其他支付/登录兼容保留。
  反射框架仍有 BlackReflection、B/BR 等历史名称，Parcelable 模型和 AIDL IB 接口
  保持原名以避免改变序列化和 IPC；来源记录沿用原工程与用户备份。

### 升级与验证

仅从已经完成第四阶段迁移的版本升级。备份数据后，以相同签名覆盖安装 APK；
不要卸载或清除数据。真机依次检查游戏启动及退出、原存档、导入列表、资源下载、
登录、媒体保存/分享、后台切换、重复启动和多应用导入测试。
若仍保留 `.pcp-storage-v4.state`、`.pcp-storage-v4.lock` 与
`package.conf.pre-stage4-storage`，无需删除；确认不再回退后可自行清理，
绝不能删除当前 `package.conf`。

本阶段对所有 Java 源文件进行了 JDK 语法解析及静态引用、Manifest 对照检查。
当前环境缺少 Android SDK、完整 Gradle 依赖，Gradle Wrapper 下载失败
（Network is unreachable）；未验证完整构建、AIDL/注解处理或本阶段真机运行。

## 第四阶段：一次性存储迁移及遗留功能精简（历史记录）

- 内外部数据根目录统一为 `sandbox`，虚拟媒体目录改为
  `DCIM/SandboxGallery/`、`Movies/SandboxGallery/`。
  不改变其他 Provider Authority、进程名、通知渠道 ID、IPC 键名及旧 Parcel 类名兼容。
- `SandboxStorageMigration` 在 `PcpApplication.attachBaseContext` 的沙箱初始化前执行。
  使用宿主 files 下的跨进程锁和可重入状态文件；同级目录 rename，不覆盖已有目标，
  不删除用户数据。通过原 Parcelable 格式修正本地 APK、split、ApplicationInfo 等路径，
  原记录另存 `package.conf.pre-stage4-storage`；媒体索引保留行 ID，更新根路径及图库路径，
  仅清除可重建的扫描摘要。迁移错误时停止启动而不是创建空丢档沙箱。
- 完整移除远程日志上传类、配置、调用及相关回调；保留本地异常日志和 PCP 日志导出。
  移除无业务调用的生产测试类 `JarManagerTest.java`。
- Pine、AIDL、reflection-processor、keepRules、Manifest、多应用导入及 16 槽位不变。

### 升级与迁移后清理

1. 备份当前数据并完全退出游戏和 PCP；以相同签名覆盖安装本版（不要卸载或清除数据）。
2. 在外部存储可用时启动 PCP，Logcat 过滤 `PcpStorageMigration`；
   查找 `Storage migration complete: sandbox roots and gallery paths ready`。
   检查新根、应用列表、APK/APKS、存档及登录状态。出现异常时保留新旧目录，不手动合并、
   覆盖或删除；先查看迁移日志。中途失败时状态文件允许重新启动续跑，
   不保证直接降级旧 APK 可恢复，必要时恢复升级前的完整备份。
3. 仅在上述真机检查完成后，删除 `SandboxStorageMigration.java`、
   `androidTest/.../SandboxStorageMigrationTest.java`，
   并移除 `PcpApplication.kt` 对迁移类的 import、标记注释和单行调用。
   其他永久新路径和既有 `LegacyParcelNames` 不改。
4. 确认不再回退后，可选清除宿主私有 files 下的 `.pcp-storage-v4.state`、
   `.pcp-storage-v4.lock` 及各安装记录目录中的 `package.conf.pre-stage4-storage`；
   无需删除这些小文件才能正常运行。不可删除当前 `package.conf`。

验证：566 个 Java 文件通过 JDK 语法解析；本机模拟 Android 文件 API 的隔离测试
验证根目录、跨用户图库、冲突、重试、重复执行和新安装行为。已增加独立 Android
设备测试用于实际 Parcel、SQLite 和迁移流程，未能在本机执行。Gradle 下载不可用，
尚未验证完整编译或用户设备上的真实数据迁移。

## 第三阶段：目录与内部命名规范化（历史记录）

基于第二阶段交付版，移动 147 个 Java 源文件，移除一个无调用的扩展示例；
不拆分类、不新增模块、不重写 Hook 或游戏兼容逻辑。

```text
com.pcptoolkit.sandbox/
├── SandboxEngine.java
├── PcpSandboxRuntime.java
├── app/
├── compat/
│   ├── android/
│   └── pvz2/
├── core/
├── entity/
├── framework/
│   ├── client/
│   ├── hook/
│   ├── service/
│   │   ├── context/
│   │   └── libcore/
│   ├── delegate/
│   ├── device/
│   ├── location/
│   ├── provider/
│   └── view/
├── media/
├── mirror/
├── nativebridge/
├── proxy/
├── reflection/
└── utils/
```

- `util` 合并至 `utils`；`utils/compat` 迁至 `compat/android`，
  `compatibility/pvz2` 迁至 `compat/pvz2`；原 `compat/content` 与
  `compat/location` 的两个 Parcelable 类移至 `entity` 与 `entity/location`。
- `fake` 改为 `framework`，`frameworks` 改为 `client`，
  `service/base` 并入 `hook`，`service/context/providers` 并入 `service/context`。
- 移除 `closecode/Entry.java` 及无调用的 `closeCodeInit()`。
- 内部名称 `BlackManager`、`initBlackManager`、`isBlackBoxApp`
  分别改为 `SandboxServiceClient`、`initServiceClients`、`isHostApp`；
  规范资源标识、日志、通知文字及本地 C++ 头文件保护宏。
- `mirror` 和 `reflection` 保持原目录，仅同步 `BzRoutePassportL` 的目标类名。
  实际进程名、Provider Authority、通知渠道 ID、旧版 Parcel 类名映射、
  沙箱/媒体路径及应用身份相关字符串不变。保留所有现有上游许可证和来源文件。
- 16 槽位、多应用导入、三星和其余 SDK 处理保持不变。
- 静态路径、引用、Manifest、资源值及 Hook 注册核对通过；
  566 个 Java 源文件通过 JDK 语法解析。Gradle 下载受网络限制，完整编译和真机测试尚未完成。

下文为早期阶段的历史记录，旧目录名和统计数不代表当前版本。

## 第二阶段补充：移除无关应用兼容

- 移除 15 个社交/娱乐应用的专属崩溃预防类及异常识别分支。
  通用 Context、WebView、GMS、AttributionSource 和 activity-alias 处理保留。
  引擎仅移除该类的导入和静态初始化调用；未重构引擎。
- 本次源码检索没有发现 PayPal 或银联云闪付专属兼容，不删除共享支付服务。
  三星、其他账号/支付服务、多 APK 导入、16 槽位及游戏生命周期保持不变。
- 基线已由用户完成真机测试；本次改动尚待重新编译和回归测试。

## 第二阶段：面向 PvZ2 的精简

- PvZ2 专属 WebView 兼容、小米渠道服务策略和诊断统一位于
  `sandbox/compatibility/pvz2/`；保持原调用时机和策略。
- 移除桌面小组件、快捷方式和系统更新三个服务代理及其专用镜像/AIDL。
  其他代理（包括 Google 账号服务）、SDK 策略、引擎、工具类和数据模型不变。
- 代理进程槽位为 16（P0–P15），七类代理各 16 个；沙箱 Manifest
  组件数由 358 减至 120，镜像接口 219 个，AIDL 文件 52 个。
  不改变应用导入限制或进程退出/恢复策略。
- 已对照此次上传的基线检查源文件差异及 Manifest，保留组件属性均一致。
  未能下载 Gradle 9.6.0，尚未验证实际编译或真机行为。
- 下文为首次整合时的历史记录，数量及旧工具、NOTICE 路径不代表当前目录；
  用户已将部分上游文档移至备份，发布时应按适用许可证保留所需文件。

## 架构

本版以原 PCP(6) 源码及前一版整合稿为基础，将虚拟化引擎、Java 反射运行库、
JNI 桥接及反射接口声明都编译到 PCP 的 Android app 模块。
这是源码保留型重构，不是从零重写虚拟化引擎。上游来源和许可证仍见
`apps/android/third_party/Blacks-BlackBox/NOTICE.md` 与同目录 LICENSE。

```text
PCP/
├── apps/android/
│   ├── app/
│   │   ├── build.gradle.kts
│   │   └── src/main/
│   │       ├── java/com/pcptoolkit/
│   │       │   ├── app/                       # 原 PCP UI、业务、平台层
│   │       │   └── sandbox/                   # PCP 沙箱子系统
│   │       │       ├── PcpSandboxRuntime.java  # 宿主业务入口
│   │       │       ├── SandboxEngine.java     # 虚拟化引擎
│   │       │       ├── app/                   # 虚拟进程及生命周期
│   │       │       ├── core/                  # 系统服务、环境管理
│   │       │       ├── compatibility/pvz2/    # PvZ2 专属兼容
│   │       │       ├── entity/                # IPC / 数据模型
│   │       │       ├── proxy/                 # Android 代理组件
│   │       │       ├── reflection/            # 反射运行库和注解
│   │       │       ├── mirror/                # Android 反射接口声明
│   │       │       ├── nativebridge/          # JNI 桥接
│   │       │       ├── fake/                  # 原虚拟服务/代理实现
│   │       │       ├── compat/
│   │       │       └── utils/
│   │       ├── java/android/                  # 原系统隐藏接口编译桩
│   │       ├── aidl/com/pcptoolkit/sandbox/    # PCP IPC 接口
│   │       ├── aidl/android/                  # 原系统 AIDL 接口
│   │       ├── cpp/sandbox/                   # PCP 沙箱 native target
│   │       ├── res/
│   │       └── AndroidManifest.xml
│   ├── reflection-processor/                 # 仅构建时运行的 javac 注解处理器
│   ├── pine-core/                            # 独立第三方 native 依赖
│   └── third_party/Blacks-BlackBox/
└── tools/verify_sandbox_layout.py
```

Android Gradle 工程现在只有三个实际模块：
`:app`、`:reflection-processor`、`:pine-core`。原 `Bcore`、
`black-reflection`、`compiler` 和前一版的 `sandbox-tools` 均不再独立存在。
处理器使用 app 内的同一套注解声明编译，只依赖 JavaPoet 和 AutoService；
不会把处理器或 JavaPoet 打包进 APK。系统接口桩保持 Android 原命名空间，
否则对 Android framework 的方法签名及 Binder 接口会不匹配。

## 变更

- 作者仍为 VacancyoTP；实际运行时全都使用 PCP 项目的 `com.pcptoolkit.sandbox` 命名空间。
- 原 BlackBoxCore、BlackBoxSystem 统一为 SandboxEngine、SandboxSystem；
  media 核心类名也统一为 SandboxMedia*。
- 原反射镜像 `black.*` 均归入 `com.pcptoolkit.sandbox.mirror.*`，
  反射运行库归入 reflection，JNI bridge 归入 nativebridge。
- JNI FindClass、AIDL、Manifest、反射生成器和 R8 规则同步更改。原生库统一命名
  `libpcp_sandbox.so`；与原 PCP JNI 库保持两个 ELF 目标以避免 JNI_OnLoad 冲突。
- ProxyManifest 从实际代理类的 Class.getName() 推导内部代理组件名称，
  减少写死字符串和后续包名变更维护成本。
- PcpApplication、SandboxRepository、SandboxFileRepository、SandboxStorage、
  FloatingWindowService、诊断日志和文件分享通过 PcpSandboxRuntime API 接入沙箱。
  API 封装了安装、停止、卸载、任务状态、变速、数据目录和 URI 分享，
  宿主代码不再直接获取引擎单例或 Binder 管理器。
- 移除旧版仪器化委托中对源码内不存在的可选 ResultsStorage 的反射调用，
  保留其原本始终执行的 SharedPreferences 结果存储。
- 原应用包名、ABI 过滤、provider authority、进程名、存档目录和 UI 操作流程保持，
  不主动改动底层 Hook 算法、权限策略或游戏兼容逻辑。

## 数据兼容

历史版本中的 Parcelable 类名可能来自 top.niunaijun.blackbox 或
top.vacancyotp.blackbox。LegacyParcelNames 接受这两种历史前缀，但只对已知
直接 Parcelable 记录使用具体 CREATOR，不定义旧 Java 包。
旧安装记录读取失败时不自动删除应用目录；识别到历史前缀的记录会先备份成
`.pre-pcp-namespace` 文件。旧账号、共享用户及位置配置的 Parcel HashMap
完整迁移仍未实测。两个原有外部包名匹配字符串保留历史行为，不作为代码包名使用。

原有 `blackbox` 目录及 provider authority 字符串故意保留，以免破坏存储及
IPC 兼容性。它们不是独立 BlackBox 模块的依赖。

覆盖安装前务必通过旧版导出应用数据和存档并保留旧 APK，在独立测试设备验证。
新旧签名不同的 APK 无法直接覆盖，不要为了测试升级先卸载旧版。

## 构建和检查

Android SDK 37、JDK 25、Gradle 9.6.0、NDK 30.0.16248370（app）、
NDK 25.2.9519653（Pine）与原工程一致。

Windows：

```powershell
cd apps/android
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:assembleRelease
```

Linux/macOS 使用 `./gradlew`。Debug APK 位于
`apps/android/app/build/outputs/apk/debug/app-debug.apk`。

静态检查（无需 SDK）：

```sh
python tools/verify_sandbox_layout.py
python tools/verify_sandbox_layout.py --baseline "/path/to/PCP(6).zip"
```

## 本次验证

- 三个 Gradle 模块；19 个反射运行库源码在 app、6 个处理器源码在构建模块。
- 622 个 PCP Java/Kotlin/AIDL 声明与源码文件路径一致。
- 221 个反射镜像接口、53 个 AIDL 文件完整保留。
- 358 个沙箱组件与原 Manifest 逐项对照，迁移类名、taskAffinity 后结构一致；
  权限及 feature 保留。
- JNI 查找路径及自有反射类名对应实际源文件；R8 与 native loader 一致。
- 原 528 个运行时 Java 文件、47 个 native 文件、6 个资源、2 个原测试、
  19 个反射运行库及 6 个处理器源码均可在新目录定位。
- 原 native 源码列表、预编译静态库及 Apache LICENSE 保存。
- 主业务层对沙箱的调用全部有对应 API 方法；不直接获取引擎管理器。

当前环境未安装 javac/Android SDK，Gradle Wrapper 启动下载 Gradle 9.6.0
时报告 Network is unreachable。静态检查已通过，但 Java/AIDL 编译、注解处理、
CMake 链接、单元测试、APK 和真机功能均尚未验证，不应视为发行成品。

建议本地依次测试：首次启动、旧版覆盖安装、APK/APKS 导入启动/停止/返回、
存档文件和分享、备份/恢复、悬浮窗及变速、Debug/Release 构建。
