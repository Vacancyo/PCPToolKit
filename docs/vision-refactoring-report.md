# PCP ToolKit 图像识别专项重构与优化报告（2026-12-20）

对应任务书：`PCP_Vision_Refactoring_Plan.md`  
基准提交：`5cb962b`（已恢复正常识别和点击）  
范围：仅视觉相关死代码清理、内存/诊断优化、模板元信息解析缓存与原生热路径优化；未改 PCS 语义、阈值、采样上限、缩放范围、NMS 参数或模板格式。

## 1. 阶段、提交与变更文件

| 阶段 | 提交 | 变更文件 | 内容 / 删除接口 / 回滚点 |
|---|---|---|---|
| P0 清理 + 用户要求的调试诊断删除 | `ef77ad9` | `ScriptVision.kt`、`VisionJni.cpp`、`DebugLogExporter.kt`、删除 `VisionDiagnostics.kt`、删除 `VisionDebugArtifacts.kt`、`VisionTypes.kt`、`PcpShell.kt`、`zh_CN.json`、`en_US.json`、`VisionGeometryTest.kt`、`FloatingWindowService.kt`、`VisionCapture.kt`、`AutomationAccessibilityService.kt`、`ImageEncodePage.kt`、`VisionGeometry.kt` | 删除无生产调用者的 `ScriptVision.find/findAll/encodeTemplate` 及对应 JNI 导出/helper；删除视觉调试诊断全套实现（设置页开关、`vision_debug`、JSONL、调试图片、ZIP 附加）并恢复原 `DebugLogExporter` 文本导出；删除 `CaptureResult.visionCode()` 与只写字段；`SourceGeometry` 简化为 `referenceHeight(Int?)`；`FrameSnapshot.frameTimestamp/errorCode`、`FindOutcome.bestScore` 等只写字段删除；`lastCaptureAttemptAt` 改局部变量；脚本 finally 释放帧/ROI 大缓冲并先于 `running=false`。回滚 `git revert ef77ad9` |
| P1 预处理平面内存 | `375095b` | `TemplateMatcher.h`、`TemplateMatcher.cpp` | `PreparedRegion.gray/color` 由 `vector<int>` 改为 `vector<uint8_t>`（0..255 显式 cast；统计量/索引/分数仍 double/int）。灰度全屏平面约 12.56 MiB → 3.14 MiB，RGB 约 37.68 MiB → 9.42 MiB（仅预处理平面，不是总内存）。回滚 `git revert 375095b` |
| P2 模板元信息单次解析与有界缓存 | `27cecdc` | `TemplateCodec.h/.cpp`、`VisionJni.cpp`、`ScriptVision.kt`、`VisionCache.kt`、`VisionGeometryTest.kt`、`ScriptTests.cpp`、`FloatingWindowService.kt` | C++ 拆出 `parseHeader` / `parseTemplateText` / `decodeBase(ParsedTemplate)`，缓存命中复用 `DecodedBase::header`，未命中仅一次 `fromText`；新增 C++ `templateInfo()` 与 JNI `templateInfoRaw()` 一次返回 `[w,h,ref]`；Kotlin `ScriptVision.templateInfo()` 使用复用 `ByteLruCache` 的有界 `TemplateInfoCache`（64 项 / 256 KiB 文本估算上限），校验 `w>0,h>0,ref>=0`，非法模板不缓存为 ref=0；删除旧 JNI `templateSize/templateReferenceHeight` 导出与 Kotlin 声明（C++ 原函数保留供测试/兼容）。回滚 `git revert 27cecdc` |
| P3 原生热路径 | `96e75d9` | `TemplateMatcher.cpp` | `findBest` 在 `coarseStep==1` 时边遍历边保存最高分，不再分配候选数组或二次扫描；`findAllIn` step==1 只保存 `score>=threshold` 的匹配，仍全程算分/维护 `bestScore`/取消/超时语义；step>1 的空间分散 Top-K、精修、排序与去重不变。回滚 `git revert 96e75d9` |

### 删除/保留 API 影响

- 删除的 Kotlin/JNI 公开入口：`ScriptVision.find`、`findAll`、`encodeTemplate`、`templateReferenceHeight`、`templateSize`（已确认 Android 生产代码无调用者；C++ 侧 `TemplateMatcher::find/findAll`、`encodeTemplateImage`、`templateSize/templateReferenceHeight/templateInfo` 保留）。
- 删除的 Kotlin 视觉调试诊断：`VisionDiagnostics.kt`、`VisionDebugArtifacts.kt`、设置页“视觉调试诊断”开关及 `settings.vision_debug` 文案；`DebugLogExporter` 恢复为原纯文本诊断导出，现有导出调试日志与图像工具继续可用。
- 无界风险控制：原生 `DecodedBase` 缓存仍为 4 MiB / 64 项；Kotlin `TemplateInfoCache` 64 项 / 256 KiB；`ScalePreferenceCache` 128 项；均线程安全（同步锁/互斥锁）。
- 未变更：15 个视觉状态数值与 JNI 扁平数组协议、`searchMultiScale` 分阶段顺序短路、旧 PCS timeout 轮询语义、350 ms 截图间隔、180 ms 帧复用条件、取消/过期帧检查、max 采样 2048 / maxCandidates 60000 / NMS 参数、MAX_MATCH_RESULTS=64。

## 2. 测试与实测结果

实际执行命令与输出：

```text
cmake --build build\core --config Release
  script_tests.vcxproj -> ...\build\core\bin\Release\script_tests.exe
.\build\core\bin\Release\script_tests.exe
  all script tests passed
  exit=0
```

原生测试包含旧模板 corpus（7 个内置旧模板，新增 `templateInfo` 与 `templateSize/referenceHeight` 一致性断言）、非法 Base81/截断/伪随机畸形输入、透明奇数列采样、边缘覆盖、低方差/纯色评分、多尺度首选短路/回退/负样本/RGB/同尺度多目标/异尺度显式全量、兼容 timeout（100/300/0/省略/首次迟到成功/重试命中/永久错误/取消）及严格模式。

```text
cd apps/android
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease --console=plain
  BUILD SUCCESSFUL
  exit=0
```

JVM 测试新增 `parseTemplateInfo` 非法数组校验、未知 ref=0 保留、`TemplateInfoCache` LRU 淘汰/清空与边界断言；原有几何/ROI/归一化/候选顺序/跨尺度合并/尺度缓存测试全部通过。

复用任务书 probe（合成 ROI，使用 `碎片挑战.pcs` 仅取模板文本；本机 `-O2` 桌面计时，非真机/非实战截图）：

```text
版本              REMAIN_ZERO(100ms)  FRAG(1000ms)  FINISH(300ms)  START_BATTLE(8000ms)  CLOSE(3000ms)
重构前/修复后首轮   status=0 31~34ms    status=0 200~230ms status=0 151~170ms status=0 129~158ms status=0 218~245ms
                    completed=1/8      completed=1/9  completed=1/9  completed=1/9       completed=1/9
```

所有场景首选尺度 `score=1.0`、命中坐标与预期一致；`budget=20000` 与短预算结果一致。桌面波动范围内未发现显著耗时回归或增益。

## 3. 未运行 / 未验证

- **Android 真机 / 真实截图 A/B NOT RUN**：未在本次重构后做同机旧版 vs 新版真实截图对照、p50/p95、峰值内存或 ARM64 实测；任务书要求的 2664×1236 真机与多分辨率设备验证待执行。
- Android JNI 新 `templateInfoRaw` 已通过 Android debug/release 原生编译与 R8 构建，但未在真机上实际运行 JNI 调用验证；R8 keep 规则仍通过 `ScriptVision` native methods 保留。
- P3 5.2 `PreparedTemplate` 缓存与 5.3 ROI/JNI 拷贝优化未实施（任务书要求先 profile/实测后再决定；本次无真机 profile 数据，不添加未验证热点缓存）。
- P2 文件职责仅完成模板元信息/缓存抽取及原 inner host 清理（任务书允许保留现有 inner host）；未把 `FloatingWindowService` 整体拆成独立 `VisionEngine`/`FrameProvider` 文件，避免高风险大搬迁。
- 本轮未修改 `pcp.zip`（工作区保持未跟踪）；未修改 `apps/android/.idea/workspace.xml`。
