# PCP ToolKit 重构复核与游戏启动修复报告

## 基线与环境

- 基线源码：对应用户提供的 `pcp(3).zip` 的工作树，修复前提交 `f5c32c6`（含上一轮 A–F 重构及手动更新 Toast 修复）。
- 本轮提交：见 `git log` 最新 `fix(sandbox): stabilize game task lifecycle and resume state`。
- 主机：Windows，MSYS2 UCRT64 g++ 15.2.0，Temurin JDK 21.0.11，Gradle Wrapper / AGP 9.5.3 / Kotlin 2.2.10。
- 真机：HUAWEI `MLY-AN00`，Android 17 / API 37，物理 1236×2664，density 560。
- 真机安装：Debug APK 已用 `adb install -r` 成功覆盖（保留数据）。
- 用户此前要求“只写代码和安装、不截图不调试”，因此本轮**未采集真实黑屏 logcat、未执行真机后台清理 G-03 人工操作**；相关项均如实标为 NOT RUN / 待用户验收。

## 上一轮重构独立复核（本轮实际执行）

| 项目 | 结果 |
|---|---|
| `scripts/run-native-tests.ps1`（`powershell -ExecutionPolicy Bypass -File`） | PASS：`all script tests passed` / `all converter tests passed` / `all JNI progress tests passed` |
| `:Bcore:testDebugUnitTest` | PASS：`GameTaskLivenessTest` 3、`BundleArchiveDetectionTest` 2 |
| `:app:testDebugUnitTest` | PASS：共 33 tests（FileSelection 3、PcpFileUtils 7、EditorHistory 5、EditorZoom 3、GameTaskState 1、SandboxPrimarySelection 3、VisionGeometry 11） |
| `:app:assembleDebug`（含 Bcore AIDL/Java、NDK、JNI 链接） | PASS |
| PCS、`libs/script`、加密/格式源码 | 未修改（git diff 仅涉及 Bcore/Android Kotlin/资源/测试/报告/脚本） |
| 跨设备图像识别、旧数据升级、真机 G-01～G-12 | NOT RUN / 待用户验收 |

## G1：后台清理后黑屏修复

### 静态定位与本轮实现

黑屏原因按任务书为静态高风险点修正，**未声称已用本机黑屏日志证明唯一原因**：

1. **进程注册表身份与存活（`BProcessManagerService.java`、`ProcessRecord.java`）**
   - `ProcessRecord` 记录 `attached/dead/clientBinder/deathRecipient`。
   - 统一 `mProcessLock` 保护 `mProcessMap/mPidsSelfLocked` 相关读写；`processKey` 统一为 `BUserHandle.getUid(userId, appId)`。
   - `isCurrentLiveProcess`：必须是当前注册实例、`attached`、非 `dead`、client Binder 非空且 `isBinderAlive()`。
   - `startProcessLocked` 仅复用确认存活的旧实例，否则移除旧记录并按原 PID/slot 规则新建；新建前清理同名旧记录和同 slot 旧记录。
   - `attachClientL` 在 `linkToDeath` 或 `getActivityThread` 失败时释放 Binder/recipient 并返回失败，`initAppProcessL` 失败释放记录并打开 `initLock`。
   - 死亡回调 `onProcessDie` 只删除仍指向旧实例的 map/list 条目（迟到回调不删同名新实例），解绑 death recipient，不重复 `kill`；proc 文件/通知仅在同 bpid/同包用户已无活实例时清理；**释放 process lock 后**调用 `BActivityManagerService.onVirtualProcessDied`，保持 stack→process 单向锁序。
   - `killPackageAsUser/killAllByPackageName` 主动解除注册并携带确切旧实例通知 stack；`getPackageProcessAsUser` 只返回当前 live client。

2. **任务栈清除死记录与 pending 生命周期（`ActivityStack.java`、`ActivityRecord.java`、`GameTaskLiveness.java`）**
   - `isLiveActivity` 通过共享纯规则校验：未 finished、token 非空、processRecord 同 user、ActivityInfo 包名与 process 包名完全相等、当前 client 存活（不再依赖 affinity/PID 单条件）。
   - `startActivityLocked` 在 `synchronizeTasks` 后 `pruneDeadActivitiesLocked`，复用任务前要求 top 仍是有效活 Activity；否则进入 `startActivityInNewTaskLocked`，不再 `moveTaskToFront` 后 early return 死任务。
   - 死 Activity 从 task 移除，空 task 移除；`getTopActivityRecord` 返回 null 有兜底。
   - `startActivityProcess` 成功后立即关联 `record.processRecord = targetApp`；失败移除自己的 launching 记录并标记 finished。
   - `mLaunchingActivities` 的增删、超时回调统一同步；`mHandler` 超时只按记录身份移除；pending 有效窗口 `LAUNCH_TIMEOUT_MS = 15000ms`（单调 `elapsedRealtime`）；重复启动同包同组件且有 pending 时不再新建任务。
   - `onProcessDied(dead)` 只清理 `processRecord == dead` 的 Activity/launching（身份精确，幂等）。
   - `onActivityCreated` 先核对调用进程仍存活且属于该 record 的 process 实例，迟到/死亡实例回调不再把死记录挂回任务栈。
   - `synchronizeTasks` 读取 recent tasks 失败不清空 `mTasks` 并返回 false；query/bring 此时返回 UNKNOWN，不误杀/误冷启。

3. **启动中转与“成功”语义（`BlackBoxCore.java`、`LauncherActivity.java`、`BActivityManager.java`）**
   - 新增 `BActivityManager.startActivityDispatch` 返回请求是否送达服务端；`LauncherActivity` 使用该结果，失败时结束中转页；`BlackBoxCore.launchApk` 返回真正 dispatch 结果而非无条件 true。
   - 新增 `startActivityResult`；`launchApk` 成功仅表示 **LaunchAccepted**，不写 RETURNABLE。
   - `isRunningApplication` 改为委托新可靠 IPC 查询 `== RETURNABLE`，删除主进程反射 ActivityStack。

### 真机复现状态

- 需要用户实际执行：启动游戏 → 回主页（应显示“回到游戏”/回退箭头）→ 系统后台清理游戏 → 回 PCP（应显示“启动”）→ 点击启动验证 fresh launch 不黑屏。
- 本轮未采集 logcat，无法确认黑屏黑在 LauncherActivity/ProxyActivity/目标 Activity；若修复后 fresh task 仍黑屏，需按任务书下一步采集真实 Activity resume/渲染日志，不继续盲改 kill/delay。

## G2：可返回活任务与“回到游戏”

### 服务端与 IPC

- AIDL 末尾新增：`int queryGameTaskState(String packageName, int userId); int bringGameTaskToFront(String packageName, int userId);`（不改旧 transaction 顺序）。
- 统一状态码：`GameTaskStateCode`（NOT_RUNNING=0、PROCESS_ONLY=1、STARTING=2、RETURNABLE=3、UNKNOWN=4）；`BringGameTaskCode`（MOVED=0、NO_RETURNABLE_TASK=1、STARTING=2、UNKNOWN=3、FAILED=4）。
- `BActivityManagerService` 在对应 UserSpace 的 `mStack` 锁内执行 query/bring；`BActivityManager` 客户端处理 DeadObjectException/缓存清理/有界重试并返回 UNKNOWN，不把 IPC 失败当 NOT_RUNNING。
- `ActivityStack.queryGameTaskStateLocked` 与 `bringGameTaskToFrontLocked` 共用 `isLiveActivity`、`pruneDeadActivitiesLocked`、`findReturnableGameTaskLocked`、`verifyOwnedSystemTaskLocked`：
  - 只有同 user、ActivityInfo 包名完全相等的 live top 才算 RETURNABLE；
  - 有 pending 为 STARTING；有 live 进程无有效 Activity 为 PROCESS_ONLY；确认无有效进程/任务才 NOT_RUNNING；
  - bring 在服务端同步区重新校验并只调用 `moveTaskToFront(task.id,0)`，不 launchApk、不经过 LauncherActivity、不 kill；移动异常时复查，若已有明确无任务返回 NO_RETURNABLE_TASK，否则 FAILED。
  - 任务快照不可用（getRecentTasks 失败/空异常）返回 UNKNOWN，不按空列表清空全部 `mTasks`。

### Repository 与主页

- `SandboxRepository.kt` 新增 `GameTaskState`、`OpenGameResult`、`mapGameTaskState`、`gameTaskState(packageName)`、`openOrResume(packageName)`。
  - `openOrResume` 先实时 `bringGameTaskToFront`；MOVED→Returned；STARTING→AlreadyStarting；仅 NO_RETURNABLE_TASK 才走原 `launch` 安全检查；其他失败不冷启不强杀。
- `SandboxPage.kt`：
  - 增加 `screenActive`（PcpShell 按主页可见且无文件管理/设置/关于/编辑器覆盖时传入）。
  - `LaunchedEffect(targetPackage, screenActive, stateRefreshTick, lifecycleOwner)` 通过 `repeatOnLifecycle(RESUMED)` 每 1.2s 在 IO 查询目标包状态；离开/不可见即停止；旧包结果用 `rememberUpdatedState` 与 target 比对，切包/预览空状态不查询、不覆盖。
  - 本地 `actionInFlight` 在点击瞬间置位防连点；IPC 返回只释放 in-flight；LaunchAccepted/AlreadyStarting 进入 `launchPending` 并保持 STARTING，直到轮询确认 RETURNABLE 或 20s 有界超时（Toast `sandbox.launch_timeout`）。
  - UNKNOWN 超过 5s 变为可重试状态：按钮文字“无法获取游戏状态，请重试”，点击只重新查询（`stateRefreshTick++`），不冷启、不杀；未超时显示“检查游戏状态…”spinner。
  - 按钮分支：RETURN→复用 `PcpBackIcon`（20dp）并显示“回到游戏”；启动中/pending→20dp 进度 + “启动中…”；检查中→spinner+“检查游戏状态…”；普通→原 `PlayCircleIcon` + 原 `sandbox.launch` 文案；空应用导入状态保留。
  - 更新/卸载在启动/返回 busy 时禁用；更新/导入中禁用启动；恢复已有任务不重启已运行悬浮窗，保留原自动开启配置与权限分支。
  - 中英文新增 5 个 key：`sandbox.return_to_game`、`sandbox.launching`、`sandbox.checking_game`、`sandbox.game_state_unavailable`、`sandbox.launch_timeout`（原 `sandbox.launch` 未改）。
- Debug 第二应用仍通过同一 `openOrResume`；其独立状态不写入主页主游戏显示状态（Debug 流程保持）。

## R-01：目录异步加载同步失效

`SandboxFilePage.kt`：

- 主列表新增 `loadedIdentity`、`currentRequest()/isLatest()/invalidateList()/directoryReady()`。
- `navigateTo/Back/Forward/switchArea` 进入动作时**同步** `listGate.invalidate() + listJob.cancel() + loadedIdentity=null + loading=true + refreshing=false`，随后仅由原 `LaunchedEffect(app.packageName, area, relativePath)` 触发一次 reload。
- reload 成功/失败/finally 均用 `isLatest(token,key)`（同时比较当前真实 package/area/path 与 gate）；只有当前请求设置 `loadedIdentity`；打开目录/编辑等操作要求 `directoryReady()`；工具栏增加 enabled 约束。
- `FileTransferSheet` 新增 `active = transferVisible`：关闭动画开始（active=false）时同步 invalidate/cancel/loadedIdentity=null/loading=true，不再等 dispose 延时。
- transfer 的 `changeTarget()` 同步失效并清空旧的 targetEntries/targetBookmarks/冲突选择，设置 loading；category、上一级、进入子目录全部走它；`targetReady()` 要求 active、loadedIdentity==当前 key、无 loading、无活动 job。
- `canConfirm` 与“新建文件夹”按钮/操作均要求 `targetReady()`；`onDispose` 仍保留 invalidate+cancel 兜底。
- 真实 fake repository/Compose 集成测试：NOT RUN；纯 `LatestRequestGate` 测试沿用并加强并发 job 目录测试。

## R-02：转换并行/取消

- `ConvertViewModel` 保留上轮独立 `createJobDirectory(cache/conversion, kind+UUID)`；新增 `requireDirectory()` 对 `in/out/input` mkdirs 结果检查，失败抛 IOException 走原错误收尾，只删除本次创建的 work。
- `PcpFileUtilsTest` 新增 64 路并发创建/写入/删除互不影响测试（PASS）。
- 真实 Android/SAF 并行 RTON/HotUpdate、取消其中任务、导出失败再次启动：NOT RUN（未在真机执行）。
- Kotlin/JNI `cancelled` 检查与 native `gCancel=false` 初始化之间丢失取消的既有时序：**未修改**（无复现证据，遵守“先有证据才处理”）；保留独立 cancel flag、格式/加密/部分结果导出逻辑。

## R-03 / R-04

- R-03：未继续拆 AndroidScriptHost/图像识别链；Vision 算法、ROI/timeout/尺度顺序/缓存/坐标源码未改。
- R-04：回退图标复用 `PcpBackIcon(color, modifier, iconSize)`，顶栏默认尺寸不变；FileTransferSheet 保持原文件未拆；新增可重复 `scripts/run-native-tests.ps1` 实际运行三组 native 测试全部 PASS；精简源码 ZIP 由交付文件提供（排除 build/.gradle/.cxx/.idea/.kotlin/.git/pcp.zip，保留 wrapper、vendor、预编译依赖、测试 fixture、docs）。

## 自动化测试结果

| 测试/构建 | 结果 |
|---|---|
| `powershell -ExecutionPolicy Bypass -File scripts/run-native-tests.ps1` | PASS（script/converter/JNI 三组） |
| `.\gradlew.bat :Bcore:testDebugUnitTest` | PASS（5 tests） |
| `.\gradlew.bat :app:testDebugUnitTest` | PASS（33 tests） |
| `.\gradlew.bat :app:assembleDebug` | PASS（含 AIDL 生成、Bcore Java、CMake/NDK、dex、APK） |
| `adb install -r app-debug.apk`（MLY-AN00，API 37） | PASS（保留数据） |
| G-01～G-12 真机行为矩阵（尤其 G-03 系统后台清理） | NOT RUN / 待用户验收 |
| 真机/跨设备图像识别回归 | NOT RUN / 待用户验收 |

## 未验证/风险

1. **G-03 黑屏未在本轮真机复现验证**：已修容器死进程/旧 task 复用/启动失败传播的静态缺陷，但用户真实系统清理与游戏版本渲染仍需人工验收；若 fresh task 已创建仍黑，需要真机 logcat/Activity 栈证据再定位游戏兼容。
2. `ActivityStack` 的“自有系统任务”校验目前使用 recent task 快照 id 归属 + 精确 top 包/user + 当前 live process/bpid；未引入额外 OEM AppTask API（避免权限/兼容风险）。
3. R-01 真实 Compose fake repository 集成测试未跑；纯同步门卫/并发目录测试已通过。
4. R-02 真机并发/取消测试未跑；取消初始化时序未改。
5. 真机安装仅完成 APK 覆盖，未声称任何真机 UI/识别/黑屏已通过。

## 回滚点

- 本轮改动集中在 `git log` 最新提交；回滚：`git revert <最新提交>`。
- 上轮重构基线回滚点：`3a5a319`；上一轮最终提交：`e9fc270`/`f5c32c6`。
