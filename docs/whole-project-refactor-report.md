# PCP ToolKit 全工程重构实施报告

## 基线版本与环境

- 基线提交：`e9aa608`（应用户要求先把此前未提交的主页/配色改动固定为 `3a5a319 baseline: ...`，再以 `3a5a319` 作为重构前 diff 基线）。
- 重构提交：`5ed2d10 refactor: share file/dialog/native logic, fix async and history bugs`；后续 F/C 阶段提交见 `git log`。
- 工具链：Windows；Temurin JDK 21.0.11；Gradle Wrapper + AGP 9.5.3 + Kotlin 2.2.10；Android compileSdk 37 / minSdk 24 / targetSdk 28；NDK arm64-v8a + x86_64/armeabi-v7a 原有 target 保留；主机 g++ 15.2.0（MSYS2 UCRT64）；CMake 4.3.2。
- 基线测试（PASS）：
  - CMake `script_tests`（Debug）：1/1 passed。
  - Android `:app:testDebugUnitTest`：`EditorZoomTest` 3/3、`VisionGeometryTest` 11/11。
- 真机：HUAWEI MLY-AN00（1236×2664 物理像素），Debug APK 已安装；按用户要求不进行截图/人工真机调试。

## 实施情况

| 任务 ID | 状态 | 原文件/符号 | 公共实现或新位置 | 行为或视觉变化 | 对应测试 |
|---|---|---|---|---|---|
| A-01 重命名 | 已完成 | `RenameEntryDialog`、`RenameScriptDialog` | `ui/PcpDialogs.kt: PcpRenameDialog` | 按钮文字色统一到 Core1 | 编译、既有单测 |
| A-01 属性/属性行 | 已完成 | `PropertiesDialog`、`PropertyRow`、`ScriptPropertiesDialog`、`ScriptPropertyRow` | `PcpPropertiesDialog`、`PcpPropertyItem`、`PcpPropertyRow` | 560dp 宽度、左右 42/58、等宽权限列保持 | 编译 |
| A-01 操作菜单 | 已完成 | `FileActionDialog`/`DialogActionItem`/`FileActionGlyph`/`FileActionIcon`、`ScriptActionDialog`/`ScriptActionItem`/`ScriptActionGlyph`/`ScriptActionIcon` | `PcpActionDialog`、`PcpDialogAction(column)`、`PcpActionItem`、`PcpActionGlyph` | 保留各页面显式顺序、enabled、destructive、480dp 与行高；脚本菜单图标统一为文件菜单同款完整图标 | 编译 |
| A-01 删除/进度 | 已完成 | `DeleteEntryDialog`/`DeleteScriptsDialog` 保留薄适配；`SavingDialog`、`EditorLoadingDialog` | 继续用 `PcpBatchDeleteDialog`；新增 `PcpProgressDialog` | 阻塞式进度框文案/布局不变 | 编译 |
| A-02 文件行内容 | 已完成 | `FileEntryInfo`、`ScriptEntryInfo` | `ui/PcpFileIcons.kt: PcpFileRowContent` | 目录不显示大小；脚本显示大小；其余一致 | 编译 |
| A-02 脚本图标/开关/顶栏 | 已完成 | `ScriptEntryIcon`、`PcpSwitch`（原 PcpShell）、`PcpTopBar`、`PageTopBar` | `PcpFileIcon(TEXT)`、`ui/PcpSwitch.kt`、`ui/PcpTopBars.kt: PcpTopBar/PcpPageTopBar` | 顶栏改为导航 slot + actions slot；开关颜色/compact 触摸语义保持 | 编译 |
| A-03 图标/颜色 token | 部分完成 | Canvas 自绘图标、`0xFF2563EB` 等 | `ui/PcpIcons.kt` 集中 7 个共享图标；`PcpColors` 新增 `Selection/Bookmark/BookmarkInk`；动作蓝/收藏/图标蓝接入语义 | 常规操作蓝统一 Core1；选中遮罩、收藏色保留独立语义；非全部一次性图标强制迁移 | 编译；按要求无截图对比 |
| B-01 文件工具 | 已完成 | 两处大小/时间/权限/URI 显示名；三处查重 | `core/file/PcpFileUtils.kt`、`PcpFileShare.kt: queryDisplayName`、`availableName(split+策略 lambda)` | 保留 1024 进制、时间/Locale、未知值、脚本括号序号、沙箱 `(1)` 起始、转换下划线序号及相对路径策略 | `PcpFileUtilsTest`、`SandboxPrimarySelectionTest` |
| B-02 流/ZIP/分享 | 已完成 | ScriptStore/SandboxFileRepository 的拷贝、ZIP、分享 Intent；两页面 `shareEntries` | `copyStream`、`copyFile`、`ZipOutputStream.addZipFile/addZipDirectory/addZipTree`、`shareFiles` | ZIP 目录斜杠、walkTopDown 顺序、相对层级、单/多文件 MIME/grant/chooser 保持 | `PcpFileUtilsTest.zipTree...`、编译 |
| B-03 多选/收藏 | 已完成 | ScriptsPage/SandboxFilePage 的 `selectedPaths`/`selectionAnchor`/书签键 | `FileSelection`、`BookmarkStore` | 保留 SharedPreferences 名 `script_bookmarks`/`sandbox_file_bookmarks` 与原 key；区间/反选/全选/清理锚点/有效项交集语义保持 | `FileSelectionTest`、`PcpFileUtilsTest` |
| B-04 根路径 containment | 已完成 | Repository `resolveRoot/ensureInside`、`AndroidScriptHost.sandboxFile` | `SandboxFileRepository.rootDirectory`、`isContained(root,target,allowRoot)` | Repository 允许 root；ScriptStore 只允许子项；防相邻前缀/`..` | `PcpFileUtilsTest.contained...`、单测 |
| C-01 遗留项 | 已完成 | `decodeTemplateScaled`/`toJavaPixels` JNI、两处单数 `prepareShareFile`、`rootDisplayPath`、`ScriptEntry.file`、`SandboxFileContent.truncated`、重复 `t` 包装、旧 colors.xml 配色 | 对应删除/合并；说明见下节 | 无业务语义变化 | Android 编译、native 测试 |
| C-02 非冗余保留 | 已核对 | `VisionCache`、三方 loader、launcher 槽位、PCS、平台分支 | 未删 | 保留 | `git diff` / 哈希未改 PCS |
| C-03 缓存交付 | 已核对 | `.gitignore`/tracked 文件 | `.gitignore` 已覆盖 `**/build`、`.gradle`、`.cxx` 等；无 tracked build 产物；未提交个人 `local.properties`/`pcp.zip` | 无需改动 | `git ls-files` 检查 |
| D-01 转换工作目录 | 已完成 | `ConvertViewModel.start()` 共用 `cache/work` | `createJobDirectory(cache/conversion, rton-/hotupdate- + UUID)` + `finally work?.deleteRecursively()` | 每任务独立目录、只清理自己的成功创建目录；cancel atomic/导出/错误路径原样 | `PcpFileUtilsTest.jobDirectories...`；异步页面级测试 NOT RUN |
| D-02 目录加载竞争 | 已完成（实现） | `SandboxFilePage.reload`、`FileTransferSheet.loadTarget` | `LatestRequestGate<FileListRequest>` + Job cancel + token/area/path/package 校验；仅当前请求读当前书签并 prune；DisposableEffect 使关闭/退出失效 | 旧成功/失败/finally 不再写 UI 或弹 toast | `PcpFileUtilsTest.requestGate...`；Compose fake-repository 集成测试 NOT RUN |
| D-03 重复扫描 | 已完成 | `SandboxPage.loadInstalledApp` + `SandboxRepository.getInstalledApp` | `selectPrimaryApp(apps, primaryPackage, canLaunch)` / `selectInstalledApp(apps)` | 一次刷新仅 `getInstalledApps()` 一次；remembered primary → 可启动 → 首项顺序保持 | `SandboxPrimarySelectionTest` |
| D-04 撤销历史上限 | 已完成 | `TextEditorPage` undoStack/redoStack | `EditorHistory`（两栈合计 100 条且估算 ≤16 MiB，UTF-16×2+128 字节估算） | 新编辑清 redo；仅光标移动不记录；超限快照清对应方向；selection 完整保留 | `EditorHistoryTest` 5 项 |
| E-01 批量转换公共化 | 已完成 | rton/hotupdate `Converter.cpp` | `libs/common/include/common/BatchConvert.h`：`scanSortedRegularFiles`、`runBatch` | 扫描/排序/invalid 先报告/total/progress/取消检查/父目录创建/异常文案保持；格式与加密分支未改 | `libs/common/tests/ConverterTests.cpp`（内嵌 golden + 22 场景字节比对） |
| E-02 JNI 回调 | 已完成 | `RtonJni.cpp`、`HotUpdateJni.cpp` | `JniUtils`: `findProgressMethod`、`notifyProgress`（现有 `toUtf8/toJString` + PushLocalFrame） | 回调签名、失败计数、独立 cancel、pending exception 传播语义保持 | `cpp/tests/JniProgressTests.cpp` |
| E-03 Native 图像整理 | 已核对/无需修改 | `TemplateCodec.cpp:73`、`TemplateMatcher.cpp:644` | 灰度公式逐字相同、未抽 helper（避免触碰 script 算法源码）；未改搜索核心 | 算法/行为零变化 | script C++ 全量 PASS |
| F-01 悬浮窗职责迁移 | 部分完成 | `FloatingWindowService` 内 `AndroidScriptHost`（含 `findMatches/match/matchAll`） | 新 `platform/overlay/AndroidScriptHost.kt`（811 行，显式 `owner` 依赖）；`FrameSnapshot/FindOutcome/视觉常量` 随迁 | 服务缩至约 1691 行；帧/几何/捕获状态仍由 Service 独占，未拆第二份 FrameProvider；算法路径未改 | Android 编译；图像真机回归 NOT RUN |
| F-02 PcpShell 拆分 | 已完成 | Settings/About/设置 row/语言/Debug/Test/RestartDialog | `feature/settings/SettingsPage.kt`（约 551 行）；Shell 约 802 行仅保留导航/主页编排/菜单 | 设置行为、Debug 测试入口、日志导出、公告占位保持 | Android 编译与单测 |
| F-03 三页面整理 | 部分完成 | SandboxFilePage/ScriptsPage/TextEditorPage | 页面接入共享 Dialog/Row/Selection/Bookmark/Utils；TextEditor 用 EditorHistory；SandboxFilePage 约 2119 行、ScriptsPage 约 740 行 | 业务仍各自负责；FileTransferSheet 未单独拆文件（任务书为可选建议） | Android 编译、单测 |
| F-04 目录形态 | 已完成（按实际需要） | — | 新增 `core/file/` 3 文件、`ui/PcpDialogs/PcpIcons/PcpSwitch/PcpTopBars`、`feature/settings/SettingsPage`、`AndroidScriptHost`；未增框架/依赖 | 目录体系保持 | 编译 |

## 已消除的重复与删除的遗留代码

1. `decodeTemplateScaled`：`ScriptVision.kt` 声明与 `VisionJni.cpp` 对应 `Java_...decodeTemplateScaled` 导出已删除；全仓无引用。
2. `toJavaPixels`：仅上述导出使用，已从 `VisionJni.cpp` 删除，保留 `toPixels`、`decodeTemplateImage` 等。
3. `ScriptStore.prepareShareFile`、`SandboxFileRepository.prepareShareFile`：无调用，删除；保留复数接口。
4. `SandboxFileRepository.rootDisplayPath`：无调用，删除。
5. `ScriptEntry.file`：仅构造赋值，无实际读取，字段/赋值移除。
6. `SandboxFileContent.truncated`：恒 false 且无消费，字段移除，`readText` 仍保持大小/文件校验。
7. `MainActivity` 非 vararg `t(k)`：与 vararg 无参等价，合并到唯一 vararg `t(k, vararg args)`。
8. `res/values/colors.xml`：`purple_200/500/700`、`teal_200/700`、`black`、`white`、`pcp_top_bar` 在源码/XML 中均无引用，删除；保留 launcher 使用的 `ic_pcp_launcher_background`。
9. 翻译键：所有 `sandbox.test_*`、`settings.*`、脚本/文件动态 key 可能由 native 或字符串拼接读取，未删除任何翻译键（保守保留）。
10. 删除重复页面弹窗/图标/文件工具实现：SandboxFilePage/ScriptsPage 的 7 个重复 dialog/glyph/item 族、PcpShell 中设置与图标块、两处大小/时间格式化与权限格式化。

## 潜在 Bug 修复及证据

- **D-01**：任务目录从共同 `cache/work` 改为独立 `cache/conversion/<kind><uuid>`；`createJobDirectory` 原子 `mkdirs` 并带失败上限；`finally` 仅清理自己的引用。单测验证目录独立且删除一个不影响另一个；并行 ConvertViewModel/SAF 集成 NOT RUN。
- **D-02**：主列表与 transfer 各自持有独立 `LatestRequestGate` 和 Job；IO 仅返回文件列表，接受时按当前书签读/裁剪/排序，旧结果、旧异常、旧 finally 都被 identity+token 拦截；页面销毁/transfer 关闭 invalidate+cancel。纯门卫测试覆盖 stale/invalidate；真实 fake repository 集成测试 NOT RUN。
- **D-03**：`SandboxPage` 一次调用 `getInstalledApps()` 后用 `selectInstalledApp(apps)`；`SandboxRepository.getInstalledApp()` 也复用相同纯选择函数。测试覆盖已选主包、失效/缺失、首个可启动、回退首项、空列表；Debug 第二应用仍由同一 `installed` 列表取首个不同包。
- **D-04**：`EditorHistory` 两栈合计计数/字节上限；新增编辑 `recordBeforeEdit` 清 redo；大快照不能入栈时清该方向；`undo/redo` 完整保留 TextFieldValue selection。5 项单测覆盖 101 次淘汰、字节预算、超大快照、选区保留、清 redo、零/空边界。

## 图像识别、PCS、加密、Debug、公告及用户数据不变性

- PCS 文件、模板与编码字符串、ScriptEngine/Vision 算法源码未改（仅删除 `decodeTemplateScaled` 未使用桥接）；native 搜索/打分/阈值/候选/ROI/坐标逻辑未改。
- RTON/HotUpdate 加密、CBC、填充、压缩、格式头未改；仅批量扫描/执行框架与 JNI 回调 helper 公共化。
- Debug 入口保留在 Settings“其他”的 `DebugTestRow`（仅 `BuildConfig.DEBUG` 可见），界面测试弹窗、第二应用、未导入预览与日志导出保留；公告占位入口保留。
- 用户数据：SharedPreferences 名/key、脚本目录、沙箱路径、应用 ID、FileProvider authority、权限、服务生命周期均未改；未执行真机旧数据升级验收（NOT RUN）。

## 新旧转换输出比对

- 子代理在基线源码与公共化后源码上使用同一 probe 脚本执行 22 个场景（RTON 11 + HotUpdate 11：目录递归/非递归、密钥/无密钥、Unicode 路径、直接文件、forced mode、in-place、空目录/空文件、marker、同名覆盖、缺失/未知扩展、父目录冲突、预置取消、首回调后取消）。
- 输出逐项 RESULT/EVENT/文件完整 hex 的 SHA-256 相同：`67B9374E1CEDB8D8C8EC3ADC1303204C9B8C29901B427C321ADD06204EBF59C2`。
- 主代理实际重跑 `ConverterTests.cpp`：`all converter tests passed`。

## 构建、自动化及真机测试结果

| 检查 | 结果 |
|---|---|
| CMake 基线 script_tests（Debug config） | PASS 1/1 |
| g++ 重编译并运行 `libs/script/tests/ScriptTests.cpp` | PASS：`all script tests passed` |
| g++ `libs/common/tests/ConverterTests.cpp`（rton/hotupdate/common 全源 + zlib） | PASS：`all converter tests passed` |
| g++ `JniProgressTests.cpp`（JDK 21 头 + JniUtils.cpp） | PASS：`all JNI progress tests passed` |
| common/rton/hotupdate `-Wall -Wextra -fsyntax-only` | PASS 无警告/错误 |
| Android `:app:testDebugUnitTest` | PASS 31 tests：FileSelection 3、PcpFileUtils 6、EditorHistory 5、EditorZoom 3、SandboxPrimarySelection 3、VisionGeometry 11 |
| Android `:app:assembleDebug`（含 CMake/JNI、Bcore/pine NDK） | PASS；生成 `apps/android/app/build/outputs/apk/debug/app-debug.apk` |
| 真机安装 | PASS（HUAWEI MLY-AN00，`adb install -r`） |
| 图像真机回归 V-01～V-08 / 跨机型 / 人工 UI 截图对比 | NOT RUN（按用户要求只改代码并安装，不调试/不截图） |

## 代码行数/文件数前后对照（首方源码，不含 vendor/生成产物）

- 基线 `3a5a319`：85 个首方源码文件，约 27,682 行。
- 完成后：95 个首方源码文件，约 24,436 行（生产代码；不含测试约 +566 行新增测试另计）。
- 主要文件：SandboxFilePage 2671→2119；ScriptsPage 1239→740；PcpShell 1735→802；FloatingWindowService 2503→1691；新增 AndroidScriptHost 811、SettingsPage 551、PcpDialogs 512、PcpIcons 217、PcpFileUtils 149、PcpFileState 94、PcpTopBars 85、EditorHistory 88、PcpSwitch 70。

## 未完成或未验证的事项、偏离任务书处、理由及风险

1. F-01 仅抽出 `AndroidScriptHost`（含图像匹配编排）为独立文件，帧/几何/捕获状态仍由 `FloatingWindowService` 独占；未再拆 Vision 帧控制器/Matcher 新类，避免多状态迁移引入识别回归。行为逐行等价迁移，真机识别未跑，标记待验收。
2. F-03 `FileTransferSheet` 未单独拆文件（任务书“可”），页面已通过 A/B 共享逻辑瘦身。
3. A-03 未对全部一次性 Canvas 图标强行合并，只抽取真正共享/跨页复用的图标；旧页面的部分专用图标保留原样。
4. D-02/D-01 的自动化测试为核心纯逻辑单测；真实 Compose/SAF 并发集成与真机升级/识别/UI 验收因用户明确“无需调试”未执行，均标记 NOT RUN。
5. 新增 `PcpDialogs.kt` 等处使文件数由 85 增至 95，属于独立职责与测试边界所需；未引入新依赖、框架或架构层。

## 各阶段提交标识、回滚方式

- `3a5a319`：重构前 UI 基线（可回滚到该提交恢复重构前状态）。
- `5ed2d10`：D/B/A/C/E 主体改动（回滚：`git revert 5ed2d10`）。
- F/C 收尾提交：见 `git log` 最新提交（回滚：`git revert <F提交>`）。
- 原始用户文件 `pcp.zip` 与 IDE 的 `apps/android/.idea/workspace.xml` 未纳入提交。
