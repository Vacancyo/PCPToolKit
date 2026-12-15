# PCP ToolKit 图像识别兼容性实施报告 V1.0

对应任务书：`PCP_ToolKit_Vision_V1.0.md`  
实施范围：`libs/script/`、`apps/android/app`（含 JNI、Kotlin、单元测试、资源文案、脚本文档）  
基线提交：`8b26417`（任务文件在其后加入工作区）

## 1. 阶段与提交

| 阶段 | 提交 | 内容 | 可独立回归 |
|---|---|---|---|
| 1 原生核心 | `8bae820` | 稳健评分、透明采样、粗细搜索、批量多尺度、模板基础缓存、编解码健壮性/质量报告、Runtime 预算/取消、Parser 省略 timeout、原生测试 | `cmake --build build/core --config Release` + `build/core/bin/Release/script_tests.exe` |
| 2 Android 集成 | `276d637` | JNI 校验/批量接口/会话取消、结构化截图结果与 CaptureSlot、几何/ROI/内容区/坐标、缓存与跨尺度合并、悬浮窗调度与恢复、编码页、诊断导出、Kotlin 单元测试、脚本迁移文档 | `.\gradlew.bat :app:testDebugUnitTest`、`:app:assembleDebug`、`:app:assembleRelease` |
| 3 报告 | 本文件提交 | 实施报告与未验证项 | 文档 |

回滚方式：`git revert <commit>`。阶段 2 依赖阶段 1 的 Runtime/JNI 协议，单独回滚阶段 1 需同时回滚阶段 2。

## 2. 修改文件与关键函数

### 2.1 原生匹配/编码（libs/script）

- `include/script/VisionScore.h`（新增）：`robustScore`、`stratifiedSampleIndices`。匹配器与编码质量共用评分；低方差按全部通道逐点误差，一侧平坦另一侧有纹理返回 0；使用归一化方差，避免纯红/纯黄同分。
- `include/script/VisionControl.h`（新增）：`SearchControl`、`makeSearchControl`。基于 `steady_clock` 的截止时间与会话 `std::atomic<bool>` 取消标志。
- `include/script/TemplateMatcher.h`、`src/TemplateMatcher.cpp`：
  - `prepare` 改为实际宽高范围内的两遍分层采样，1..maxSamples 严格上限，修复固定网格漏采样。
  - `prepareRegion` 生成可复用 ROI 灰度/RGB planes；彩色模式只建 3 平面。
  - `findBest` / `findAllIn`：`axisPositions` 覆盖末行末列；粗搜索保留空间分散 Top-K；findAll 收集粗候选后细化、按分数排序、重叠去重并截断，不在达到 maxResults 时提前丢弃其他候选；返回 `SearchResult{bestScore, complete, timedOut, cancelled}`。
  - `scoreAt` 复用模板 sums/sumSquares；旧 `find`/`findAll` 保留兼容契约。
- `include/script/TemplateCodec.h`、`src/TemplateCodec.cpp`：
  - `encodeTemplateImageReport`：即使粗筛未通过也会对最佳粗候选真实重建评分，不再返回空文本；报告相似度、是否达标、缩略级别/尺寸；移除“文本长度随尺寸单调”假设；`encodeTemplateImage` 保持原签名。
  - 解码拆为一次 `decodeBase`（带 4 MiB / 64 条有界缓存）+ 按需 `resampleBase`；每尺度从同一基准重建，不连续缩放。
  - 透明边缘 alpha-aware 双线性插值，掩码仍用最近邻坐标约定；旧格式/版本 0..3 保留。
  - 畸形输入限制：文本 2,000,000 字符、模板尺寸 8192、像素 16,777,216、varint 位数、解码位预算与候选越界。
  - `searchMultiScale`：一次解码模板、一次准备 ROI，逐候选尺寸搜索；未搜索尺度 `bestScore=-2`，返回结构化状态码。
- `include/script/Runtime.h`、`src/Runtime.cpp`：
  - `Host::match/matchAll` 追加 `budgetMillis`、`requestId`；`MatchResult.status`。
  - `pollUntil` 按参考轮询模型改为接收剩余预算，fetch 前检查截止、fetch 后再次核对剩余时间，超时丢弃迟到成功；永久错误立即退出；取消优先。
  - 省略 timeout / timeout=0：一次尝试，独立安全上限 5000 ms；正 timeout：严格总预算。
  - `duration` 转 int64 前检查上限（`INT32_MAX`），deadline 加法饱和。
- `src/Parser.cpp`：`match`/`match_all` 允许省略 timeout（后接 threshold 仍兼容）。
- `tests/ScriptTests.cpp`：新增纯色/低方差/同均值异纹理、奇数列透明采样、粗步长末行末列、批量多尺度与取消、畸形输入/截断/随机文本、旧脚本模板 corpus 解码、Runtime 预算/永久错误/迟到成功/取消/超大 duration/requestId 等测试。

### 2.2 JNI 与 Android（apps/android）

- `cpp/VisionJni.cpp`：
  - 校验 null/正尺寸/64 位乘积/像素上限/数组长度/阈值有限；`GetIntArrayRegion` 异常检查；C++ 异常不越过 JNI。
  - 旧 `find`/`findAll` 作为兼容 wrapper 调用新匹配器。
  - 新增 `encodeTemplateInfo`、`searchMulti`、`createSession/cancelSession/releaseSession`。
- `cpp/ScriptJni.cpp`：同步新 `match/matchAll` 描述符 `(Ljava/lang/String;ZDDDDDJJ)`，读取 `MatchResult.getStatus()`，传递预算与 requestId。
- `feature/script/ScriptVision.kt`、`ScriptEngine.kt`、`VisionTypes.kt`：新 JNI 声明、`MatchResult.status`、状态码与原生结果解析。
- `feature/script/VisionGeometry.kt`：`IntRect`、`FrameGeometry`、`roiOf`、`normalizeMatch`、`defaultContentRectOf`、`calibratedContentRectOf`、`candidateSizes`、`pickBestScaleMatch`、`mergeCrossScaleMatches`、`baseScaleFor`、`referenceHeight`。与原任务书示例一致：内容区 (100,50)-(2100,1050)、ROI 原点 (300,150)、局部匹配 (200,100,100,50) → (0.2,0.2,0.05,0.05)，中心 → 显示 (550,275)。
- `feature/script/VisionCache.kt`：字节计费 `ByteLruCache` 与有界 `ScalePreferenceCache`（键含模板文本、颜色、内容区尺寸、geometry generation、参考高度；完整搜索连续失败 2 次移除缓存尺度）。
- `feature/script/VisionDiagnostics.kt`、`VisionDebugArtifacts.kt`、`platform/diagnostics/DebugLogExporter.kt`：调试开关 `vision_debug` 默认关闭；JSONL 限额 512 KiB 轮转；最近一份原始截图/ROI/解码模板/最佳候选区域；主动导出 ZIP（报告、视觉诊断、图片、模板原文）。
- `platform/accessibility/VisionCapture.kt`、`AutomationAccessibilityService.kt`：
  - `CaptureStatus/CaptureResult` 保留 Android 错误码；`CaptureSlot` 处理关闭、重复提交、迟到回收与中断。
  - 截图回调在专用 `pcp-capture` 线程复制；`HardwareBuffer.close()` 在所有路径执行；服务销毁取消在途槽。
  - 截图前后比较 display 尺寸/旋转，变化丢弃并在预算内重试；删除启发式 90° 旋转，保留原始方向与尺寸元数据。
  - 手势 `dispatchGesture` 检查 `await` 返回值与中断；超时返回失败但不自动重试点击。
- `platform/overlay/FloatingWindowService.kt`：
  - `AndroidScriptHost` 使用结构化 `findMatches`：模板校验、帧共享（不同模板可共享足够新且几何一致的帧，同一 requestId 不复用旧帧）、350 ms 初始限流与系统错误指数退避上限 2 s、点击/滑动后失效旧帧。
  - 内容区归一化输出、`tap/swipe` 内容区逆归一化后按截图→显示比例映射并限制有效像素。
  - 候选尺度缓存优先但始终保留基准/1.0/偏移候选；`match` 取跨尺度最高分；`match_all` 跨尺度合并 + NMS + 64 上限。
  - 悬浮窗隐藏/恢复：有界等待主线程隐藏、Choreographer 帧同步（替代固定 sleep 16 ms）、保存原 visibility、请求代号防迟到隐藏、恢复有界等待。
  - 正确释放 native session、取消标志与脚本线程中断。
- `feature/script/ImageEncodePage.kt`：移除设备短边推断，新增“来源内容高度”手动输入（留空=0 未知）；CPU `Dispatchers.Default`；尺寸/像素上限校验；导入/编码失败提示；try/finally 恢复 busy，CancellationException 重抛；`encodeTemplateInfo` 低质量明确警告，不再静默输出空字符串。
- `assets/lang/zh_CN.json`、`en_US.json`：新增编码页提示文案。
- `test/.../VisionGeometryTest.kt`：任务书回归示例、显示映射与裁剪、默认/校准内容区、参考高度、候选尺寸、跨尺度合并/相邻目标、结构解析、诊断 JSON、LRU 与尺度缓存失效。
- `docs/script-language.md`：坐标迁移说明、超时语义、内容区校准、多尺度/编码/诊断说明。

## 3. 兼容性影响与迁移

- 全屏设备：内容区仍为全屏，归一化坐标与旧脚本一致。
- 非全屏（上下黑边）设备：匹配输出改为相对内容区归一化，点击/滑动同样按内容区逆映射；旧脚本若依赖整屏归一化坐标需按内容区调整，见 `docs/script-language.md`。
- 旧模板：版本 0..3 解码保留，仓库 `碎片挑战.pcs` 中 7 个模板已纳入原生 corpus 解码测试；参考高度桶/字面值与 0 未知值兼容。
- PCS 公开语法、`$FOUND`/`$MATCHES` 五元组、默认阈值 0.82、毫秒单位不变；仅额外允许省略 timeout。
- JNI 旧 `ScriptVision.find/findAll` 保留 wrapper；新增预算字段同步修改 Kotlin ScriptHost 与 JNI 描述符。

## 4. 测试命令与真实输出

基线（修改前）：

```text
build/core/bin/Release/script_tests.exe -> all script tests passed (exit 0)
.\gradlew.bat :app:testDebugUnitTest -> BUILD SUCCESSFUL (exit 0)
```

修改后实际执行：

```text
cmake --build build/core --config Release
  script_tests.vcxproj -> ...\build\core\bin\Release\script_tests.exe (编译成功)
build/core/bin/Release/script_tests.exe
  all script tests passed
  exit=0

cd apps/android
.\gradlew.bat :app:testDebugUnitTest
  BUILD SUCCESSFUL
  exit=0
.\gradlew.bat :app:assembleDebug
  BUILD SUCCESSFUL
  exit=0
.\gradlew.bat :app:assembleRelease
  BUILD SUCCESSFUL
  exit=0
```

Release APK 检查：`app-release.apk` 含 `lib/arm64-v8a/libpcpjni.so`（1,354,416 bytes），与 app `abiFilters=arm64-v8a` 一致。  
编译后 `javap` 核对 Kotlin `ScriptHost.match/matchAll` 描述符为 `(Ljava/lang/String;ZDDDDDJJ)...`，`MatchResult.getStatus()I` 与 `ScriptJni.cpp` 一致。

## 5. 基线/修改后指标

| 项 | 基线 | 修改后 |
|---|---|---|
| 原生测试覆盖 | 解析/运行时/匹配/编解码基础 | 新增稳健评分、透明奇数列、边缘覆盖、多尺度、畸形输入、旧模板 corpus、预算/取消/迟到成功等 |
| 每尺度模板解码/ROI 复制 | Kotlin 每尺度解码再 copy + JNI 每尺度复制模板与 ROI | 每帧一次 ROI 裁剪；一次 `searchMulti` 解码模板一次（另设 4 MiB 原生基础缓存）、ROI 平面共享 |
| 截图回调线程 | 主线程复制 | 专用 `pcp-capture` 线程 |
| 失败状态 | 多为 null/空数组 | 15 种内部状态码 + 诊断字段 |
| 性能数字 | 未冻结实测基线 | **NOT RUN**（无真机与完整性能采集；未凭空指定毫秒 SLA 或提升百分比） |

## 6. 未验证与剩余风险（UNVERIFIED / NOT RUN）

- **真机回归 NOT RUN**：本环境 `adb devices` 列表为空，未安装 APK 到真机；单真机测试需在设备上执行。
- **UNVERIFIED**：`AccessibilityService.takeScreenshot` 在当前真机/Android 版本上的原始方向是否始终与 display 一致；已删除启发式旋转并记录 rotation，若真机出现 90/270 方向差，需要按实测结果启用 0/90/180/270 变换（当前仅做几何变化重试，不做旋转像素变换）。
- **UNVERIFIED**：PVZ2 实际布局是否严格按设计高度 600 等比缩放、当前默认 4:3/全屏规则在目标真机是否有左右黑边或非对称内容区；未用单帧黑色像素猜测，提供 `vision_content_rect` 手动校准，但未在真机校准。
- **UNVERIFIED**：纯色/抗锯齿/亮度/UI 缩放/透明边缘在真实游戏截图与真实设备上的评分阈值与召回率；合成样本通过不能等同真机通过。阈值 `flatVariance=4.0`、`rmse/45`、NMS 0.5/0.25 为实验初值，待真实正负样本校准。
- **UNVERIFIED**：编码质量目标 0.82 在真实模板上的识别损失、可选更高质量/无损模式（本次未新增可选档，保持旧默认格式）；已新增质量报告与低质量提示。
- **NOT RUN**：新增可选校准 UI（目前通过 SharedPreferences `vision_content_rect="l,t,r,b"` 配置）；多分辨率/多刷新率/30/60/90/120Hz/长时稳定性/峰值内存/耗时分位统计。
- **可能风险**：`captureGameScreen` 对悬浮窗溢出/主线程长时间阻塞的有界等待在极端场景会返回 `CAPTURE_FAILED/TIMEOUT`，需要真机观察；`matchAll` 永久错误通过抛 `ScriptException` 使脚本停止，单目标 `match` 通过状态码记录并停止轮询，行为差异见实现。
- 本任务书文件 `PCP_ToolKit_Vision_V1.0.md` 保持工作区未跟踪（未改动用户文档）；本次代码修改提交见阶段 1/2。
