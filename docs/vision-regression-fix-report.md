# PCP ToolKit 新版视觉回归修复报告（2026-12-20）

对应任务书：`PCP_Vision_Regression_Fix.md`  
范围：仅修复新版视觉回归；未做无差别重构，保留结构化诊断、JNI 批量接口、ZNCC、取消与旧模板兼容。

## 1. 根因与修复

1. **旧 PCS timeout 语义恢复**（`libs/script/include/script/Runtime.h`、`src/Runtime.cpp`）
   - `timeout` 恢复为“开始后允许继续轮询的窗口”；首次 fetch 无条件执行，单次识别使用独立安全上限 `kSingleAttemptBudgetMillis = 5000 ms`。
   - fetch 返回命中后先接受，再判断是否需要继续轮询；正 timeout 到期后不启动新一轮。
   - `timeout=0`/省略 timeout 仍只尝试一次（5000 ms 安全上限）。
   - 保留取消即时传递、永久错误分流、requestId 与日志。
   - 可选严格全链路预算模式：`Host::strictVisionBudget()` 默认 `false`；设为 `true` 时 timeout 作为 fetch 剩余预算并丢弃迟到成功，用于显式严格模式回归。

2. **自适应分阶段搜索，首选尺度短路**（`libs/script/src/TemplateCodec.cpp`、`include/script/TemplateCodec.h`）
   - `searchMultiScale` 默认按候选顺序顺序搜索：缓存尺度或 base（当前设备 base=1.0 即原始尺寸）优先；完整搜索首选尺度命中即停止，备用尺度仅占位（`bestScore=-2`、`complete=false`），不再因未搜索的备用尺度把总状态标成 Timeout/SearchIncomplete。
   - 首选未命中时才回退到后续候选（`candidateSizes` 顺序：缓存 → base/1.0 → ±5%/±10% → ±20%/±30%，按实际像素尺寸去重）；错误/未知参考高度可回退到 1.0 锚点。
   - 原生批量调用仍共享一次模板解码缓存与一次已准备 ROI 平面。
   - 新增 `allScales=true` 显式全量参数，保留异尺度穷举与 Kotlin `mergeCrossScaleMatches` 跨尺度 NMS 能力。

3. **Android 结果接受与帧几何校验**（`apps/android/app/src/main/java/com/pcptoolkit/app/platform/overlay/FloatingWindowService.kt`）
   - 不再仅因总状态 `FOUND(0)` 才提取结果：在非取消、非永久错误时，接受已完成尺度（`complete=true`）中的有效命中；未完成的单尺度、取消、过期帧不触发点击。
   - 返回前校验 `geometryGeneration` 与当前帧几何一致；过期帧返回 `INVALID_FRAME`。
   - `match` 仍取最高分；常规 `match_all` 返回完整首选尺度的全部匹配；穷举未命中才写失败缓存。
   - 截图限流等待计入 `captureWaitMs`，不做假未命中；350 ms 系统限流未取消。
   - 诊断补充字段：`bestScore`、`searchScope`、`allScalesComplete`、`strategyComplete`、`nativeStatus`、`captureWaitMs`，保留 `candidates`/`scales`/`captureMs`/`searchMs`/`screenshotSize`/`content`（后续重构提交 `ef77ad9` 已按用户要求删除视觉调试诊断实现及其设置开关，DebugLogExporter 恢复原文本导出）。

4. **调试开关入口**（`apps/android/app/src/main/java/com/pcptoolkit/app/ui/PcpShell.kt`、`assets/lang/zh_CN.json`、`en_US.json`）
   - 设置页开发者工具新增“视觉调试诊断”开关，读写 `settings` 的 `vision_debug`，默认 `false`；开启后限额记录 JSONL、并在用户主动导出调试日志时附带最近截图/ROI/模板/候选图片与模板原文（后续重构提交 `ef77ad9` 已整体删除，详见 `vision-refactoring-report.md`）。

5. **文档**（`docs/script-document_ZH.md`、`docs/script-document_EN.md`）
   - 更新 timeout 说明：轮询窗口 + 5000 ms 单次安全上限 + 首选尺度短路 + 可选严格模式；说明未完成尺度默认不采纳、已完成尺度可返回、跨尺度全量策略。

## 2. 修改文件

- `libs/script/include/script/Runtime.h`
- `libs/script/src/Runtime.cpp`
- `libs/script/include/script/TemplateCodec.h`
- `libs/script/src/TemplateCodec.cpp`
- `libs/script/tests/ScriptTests.cpp`
- `apps/android/app/src/main/java/com/pcptoolkit/app/platform/overlay/FloatingWindowService.kt`
- `apps/android/app/src/main/java/com/pcptoolkit/app/ui/PcpShell.kt`
- `apps/android/app/src/main/assets/lang/zh_CN.json`
- `apps/android/app/src/main/assets/lang/en_US.json`
- `apps/android/app/src/test/java/com/pcptoolkit/app/feature/script/VisionGeometryTest.kt`
- `docs/script-document_ZH.md`、`docs/script-document_EN.md`、本报告

## 3. 测试与实测输出

### 3.1 任务书复现 probe（合成 ROI，非真机截图）

复现命令（使用任务书 `regression_probe.cpp`，仅用于本地原生验证；内置 `碎片挑战.pcs` 仅提供模板文本，不作为产品行为参考）：

```powershell
g++ -std=c++17 -O2 -I libs/script/include libs/script/src/TemplateCodec.cpp libs/script/src/TemplateMatcher.cpp build/regression_probe.cpp -o build/regression_probe.exe
.\build\regression_probe.exe 'apps/android/app/src/main/assets/scripts/碎片挑战.pcs'
```

修复前（本机基线，时间受机器负载影响）：

```text
REMAIN_ZERO budget=100  elapsed=100  status=11 completed=3/8   scale0 hit best=1
FRAG        budget=1000 elapsed=1000 status=11 completed=5/9   scale0 hit best=1
FINISH      budget=300  elapsed=300  status=11 completed=1/9   scale0 hit best=1
START_BATTLE budget=8000 elapsed=1172 status=0 completed=9/9
CLOSE       budget=3000 elapsed=1822 status=0 completed=9/9
```

修复后：

```text
REMAIN_ZERO budget=100  elapsed=32  status=0 completed=1/8   scale0 32x39 complete=1 best=1 matches=1 first=(546,4) expected=(546,4)
FRAG        budget=1000 elapsed=200 status=0 completed=1/9   scale0 46x45 complete=1 best=1 matches=1 first=(659,36) expected=(659,36)
FINISH      budget=300  elapsed=155 status=0 completed=1/9   scale0 240x77 complete=1 best=1 matches=1 first=(546,147) expected=(546,147)
START_BATTLE budget=8000 elapsed=128 status=0 completed=1/9  scale0 132x32 complete=1 best=1 matches=1 first=(174,46) expected=(174,46)
CLOSE       budget=3000 elapsed=218 status=0 completed=1/9   scale0 77x32 complete=1 best=1 matches=1 first=(614,46) expected=(614,46)
```

结论：首选尺度完整命中即短路；原来因备用尺度未完成而 `TIMEOUT` 的三个短 timeout 用例恢复 `status=0` 且命中位置正确；耗时下降；负样本与错误参考回退由下面单元测试覆盖。

### 3.2 单元测试

```text
cmake --build build\core --config Release
  script_tests.vcxproj -> ...\build\core\bin\Release\script_tests.exe
.\build\core\bin\Release\script_tests.exe
  all script tests passed
  exit=0
```

新增/更新的原生测试覆盖：旧 timeout=100/300、0、省略、首次识别超过轮询窗口仍可成功、轮询窗口内重试命中、永久错误、取消、可选严格模式丢弃迟到成功；首选尺度短路、错误参考/首选未命中回退、负样本全部完整未命中、灰度/RGB、同尺度多目标 `match_all`、异尺度多目标显式全量、取消占位；失真/旧模板 corpus 保持通过。

```text
cd apps/android
.\gradlew.bat :app:testDebugUnitTest --console=plain
  BUILD SUCCESSFUL
  exit=0
.\gradlew.bat :app:assembleDebug --console=plain
  BUILD SUCCESSFUL
  exit=0
```

Kotlin 测试新增候选尺度阶段顺序断言（缓存优先 → base → 1.0 → ±5%/±10%/±20%/±30%，像素尺寸去重）。

## 4. 未运行 / 未验证

- **Android 真机验证 NOT RUN**：本环境未连接真机；2664×1236 真机上的截图等待、方向、实际内容区、手势与真实游戏画面需按任务书第 4 节临时延长 timeout 对照验证。
- 任务书所述“用户上传 ZIP 未被修改”：本次未修改 `pcp.zip`（工作区保持未跟踪）。
- 若真机出现命中但点击偏移，再按任务书检查 `FrameGeometry.contentToDisplay` 与截图/显示尺寸、方向证据，不盲目恢复启发式 90° 旋转。
- 真实截图同设备旧版 vs 新版对照、首选成功率、错误点击率、总耗时分位统计为 **NOT RUN**；probe 合成时间为原生 `-O2` 单机结果，不代表 Android + JNI 真机数据。

## 5. 回滚

本阶段修改可按文件回滚；核心最小回滚点为 `Runtime.h`/`Runtime.cpp` 的轮询语义、`TemplateCodec.cpp` 的短路循环、`FloatingWindowService.kt` 的接受逻辑；文档与设置开关可独立回滚。
