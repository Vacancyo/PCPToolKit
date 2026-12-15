# PCP 脚本语言

脚本采用“顺序步骤 + 内置逻辑”的混合 DSL。默认按行执行，支持变量、表达式、条件、循环和图像识别。脚本不使用 `endif`、`endfor`，块由缩进结束。

## 基本规则

- 每个语句占一行。
- 块语句以 `:` 结尾，下一行开始缩进。
- 推荐使用 4 个空格缩进。制表符按 4 个空格计算。
- `#` 开始注释，可写整行注释或行尾注释。
- 所有屏幕坐标和识别区域使用相对坐标，范围为 `[0, 1]`。
- `x = 0` 表示屏幕左边缘，`x = 1` 表示右边缘。
- `y = 0` 表示屏幕上边缘，`y = 1` 表示下边缘。

## 值类型

| 类型 | 示例 |
| --- | --- |
| 整数 | `123` |
| 浮点数 | `1.05` |
| 字符串 | `"text"` |
| 布尔值 | `true`、`false` |
| 变量 | `$var` |
| 数组 | `["A", "B"]` |
| 图像对象 | `&daily_img` |

数字统一按浮点数计算，输出时省略无意义的小数位。

## 表达式

支持的运算：

```text
+  -  *  /
==  !=  <  <=  >  >=
and  or  not
&&  ||  !
```

`+` 在任一操作数是字符串时执行拼接；两个数组相加时执行数组合并。

### 函数

```text
range(<end>)
range(<start>, <end>)
range(<start>, <end>, <step>)
len(<数组或字符串>)
```

`range` 与 Python 一致，`range(5)` 得到 `[0, 1, 2, 3, 4]`，`step` 可以为负数（`range(5, 0, -2)` → `[5, 3, 1]`）。

`len` 返回数组元素个数或字符串长度，适合配合 `for` 按下标遍历：

```text
for $i in range(len($MATCHES)):
    print $MATCHES[$i][4]
```

### 连写比较与 in

```text
0.26 < $x < 0.36        # 等价于 0.26 < $x and $x < 0.36
$i in [1, 2, 3]         # 判断元素是否在数组里
"bc" in "abcd"          # 右侧是字符串时判断子串
```

数组从 `0` 开始编号，可以用方括号读取元素：

```text
let $first = $items[0]
let $width = $MATCHES[0][2]
```

运算符两侧空格不是必需。优先级从高到低：

```text
*  /
+  -
==  !=  <  <=  >  >=
!  not
&&  and
||  or
```

可以使用括号控制优先级：

```pcp
let $value = (1 + 2) * 3

if ($a == 1) && ($b != 3):
    print "both"

if !($a < 5):
    print "not less"

if $a<5:
    print "no spaces"
```

条件按以下规则判断真假：`false`、`0`、空字符串、空数组为假，其余为真。

## 语句

```text
# 注释
define <图像对象名> = "<编码文本>"
let $name = <expr>
print <expr>
wait <ms>
```

`define` 创建图像对象。`let` 用于创建变量，已存在的变量可以直接赋值，不必再写 `let`；数组元素也可以按下标赋值：

```text
$count = $count + 1
$list[0] = true
```

内置变量只读，且不能用作 `define` 的名字。

## 字符串

单行字符串用双引号，需要换行时用三个单引号把整段包起来，内部的换行和缩进原样保留：

```text
let $str = '''test1
test2
  test3'''
```

三引号字符串里不做转义处理。

## 变速

```text
speed <倍速>
```

设置沙箱内应用的速度，效果与悬浮窗里的变速一致（范围 0.05 至 10，超出会被夹到边界）。负数非法，直接报错。

```text
speed 2
let $slow = 0.5
speed $slow
```

## 文件与目录操作

```text
create file <path> <text>
create folder <path>
delete file <path>
delete folder <path>
```

- 路径必须以 `/` 开头，且只能位于 `/data/app`、`/data/user/0`、`/storage/emulated/0` 之下（即文件管理界面的三个初始目录），不支持 `..`。
- `create file` 以 UTF-8 写入，父目录不存在会自动创建；同名文件直接覆盖，不提示。
- `create folder` 会一并创建父目录，已存在则跳过。
- `delete folder` 递归删除整个目录。

```text
let $text = '''hello
world'''
create file "/data/app/a.json" $text
delete file "/data/app/a.json"
```

## 图像识别

```text

match <grey/color> rect <obj> <x> <y> <w> <h> <timeout> [threshold]
match <grey/color> coord <obj> <x0> <y0> <x1> <y1> <timeout> [threshold]
match_all <grey/color> rect <obj> <x> <y> <w> <h> <timeout> [threshold]
match_all <grey/color> coord <obj> <x0> <y0> <x1> <y1> <timeout> [threshold]
```

- `grey` 只比较灰度，`color` 比较颜色（红绿蓝三通道）。
- `match` 在超时时间内重复识别，每次识别都会检查脚本停止状态。
- Android 无障碍截图受系统频率限制，实际截图请求至少间隔 350 ms。
- `match_all` 在超时时间内轮询，返回所有非重叠命中，其余与 `match` 相同。
- `threshold` 可选，默认 `0.82`，范围为 `[0, 1]`。
- `rect` 的后四个参数是 `x y w h`，其中 `w`、`h` 是相对宽高。
- `coord` 的后四个参数是 `x y right bottom`，适合直接写矩形两个角。
- `timeout` 为毫秒，可省略。省略或写 `0` 表示只识别一次（内部有独立的安全时间上限）；正数表示包含截图等待、限流等待、模板解码、预处理、搜索和重试在内的严格总预算，预算耗尽前会核对剩余时间，不会在截止后启动新的搜索。
- 未命中、超时、取消和截图/模板错误在内部有结构化状态；`match` 超时或搜索未完成时不会把部分搜索结果当作完整命中，`match_all` 也默认丢弃不完整搜索的部分结果。
- 区域必须位于屏幕内，宽高必须为正数。
- `match coord` 使用左上角和右下角坐标，不额外指定宽高。

识别结果写入以下内置变量：

| 变量 | 含义 |
| --- | --- |
| `$FOUND` | 最近一次识别是否命中 |
| `$MATCH_COUNT` | 最近一次识别命中的数量 |
| `$MATCHES` | 全部命中结果，每项为 `[left, top, width, height, score]` |
| `$MATCH_X` | 命中模板左上角 x，相对坐标 |
| `$MATCH_Y` | 命中模板左上角 y，相对坐标 |
| `$MATCH_CX` | 命中模板中心 x，相对坐标 |
| `$MATCH_CY` | 命中模板中心 y，相对坐标 |
| `$MATCH_W` | 命中模板相对宽度 |
| `$MATCH_H` | 命中模板相对高度 |
| `$MATCH_SCORE` | 最近一次匹配相似度，范围 `[0, 1]` |

未命中时，坐标和相似度均重置为 `0`。命中坐标相对于当前内容区归一化；截图为全屏时与旧行为完全一致。

### 内容区、ROI 与坐标迁移说明

- 默认内容区沿用旧规则：截图宽高比大于或等于 `4:3` 时内容区为全屏，否则按宽度居中 `4:3` 区域；屏幕/截图尺寸变化会使几何缓存失效。
- 如需支持左右黑边或非对称内容区，可在应用设置（`settings` SharedPreferences）写入校准值 `vision_content_rect = "left,top,right,bottom"`（归一化 0..1，左闭右开），不会从单帧黑色像素自动猜测，也不会按手机型号硬编码。
- ROI 归一化坐标现在基于内容区而不是整张截图；全屏设备上坐标不变。旧脚本如果专门依赖黑边设备上的整屏归一化坐标，请改为按内容区写 ROI/点击坐标，或保持在内容区为全屏的设备运行。
- 放大/缩小搜索会自动尝试缓存尺度、基准尺度、`1.0` 以及 `±5%/10%/20%/30%` 候选；模板记录的参考高度来自模板来源截图的有效内容高度，未知时记录为 `0`，此时以 `1.0` 作为初始基准并继续搜索其他候选。

`match_all` 示例：

```text
match_all grey rect &daily_img 0 0 1 1 1000 0.88
print "count=" + $MATCH_COUNT
for $item in $MATCHES:
    let $centerX = $item[0] + $item[2] / 2
    let $centerY = $item[1] + $item[3] / 2
    tap $centerX $centerY
```

## 操作

```text
tap <x> <y>
swipe <x1> <y1> <x2> <y2> <duration>
```

坐标使用相对坐标。`duration` 为毫秒。

## 控制流

```text
if <expr>:
    ...
elif <expr>:
    ...
else:
    ...
```

```text
for $item in $list:
    ...

while <expr>:
    ...
```

`break`、`continue` 只能出现在循环内。`stop` 立即结束脚本。

## 图像对象

图像对象用 `define` 定义，值是模板图片的编码文本（在 PC 端用调试工具从截图生成，形如一段 81 进制字符）：

```text
define daily_img = "NW~e9zpjwdZ^QD9^oneV@bGB9WGRtaO:QNcXo.AzN~._k_BgDn"
```

之后用 `&名称` 引用这个对象：

```text
match grey rect &daily_img 0 0 1 1 1000 0.81
```

名称由字母、数字、下划线组成，建议全大写或加前缀避免和其他变量混淆。解码后按原图尺寸还原成模板，再与截图做归一化相关匹配。

内置模板不再随 APK 打包，需要时把文本直接写进脚本即可。文本里带着录制时的内容高度，换机型时按比例还原；文本需用当前版本的编码工具（图像编码页 / `temp/pcpimg`）生成。

## 示例

```text
define daily_img = "NW~e9zpjwdZ^QD9^oneV@bGB9WGRtaO:QNcXo.AzN~._k_BgDn"

match grey rect &daily_img 0 0 1 1 1000
if $FOUND:
    print "daily found, score=" + $MATCH_SCORE
    tap $MATCH_CX $MATCH_CY
else:
    print "daily not found"
```

## 当前实现边界

- 词法分析、语法分析、解释执行和模板匹配核心均由 C++17 实现，位于 `libs/script/`。
- Android 通过 JNI 门面 `com.pcptoolkit.app.feature.script.ScriptEngine` 调用 C++ 核心。
- 模板匹配通过 `com.pcptoolkit.app.feature.script.ScriptVision` 的 JNI 门面调用。
- `define` / `&图像对象` 的解析、求值与模板文本解码均有原生单元测试覆盖。
- 已接入悬浮窗、系统文件夹脚本读取、无障碍截屏、点击和滑动手势。
- 单个脚本最多执行 1,000,000 个语句，防止无限循环卡死。
- 现已自动进行多尺度匹配：模板解码与 ROI 预处理在每次批量原生搜索中只执行一次，跨尺度按分数合并并用重叠/中心距离 NMS 去重（`match_all` 上限仍为 64）。
- 模板编码会报告重建相似度；低于默认质量目标 `0.82` 时图像编码页会显示警告，不再静默输出低质量模板。编码页的“来源内容高度”需要手动填写来源截图的有效内容区高度，留空会编码为 `0`（未知），不再使用当前编码设备的屏幕短边。
- 旧格式模板文本继续支持解码；内部调试开关 `vision_debug` 默认关闭，开启后记录限额 JSONL 诊断与最近一份原始截图/ROI/解码模板/最佳候选区域，用户主动导出诊断日志时打包为 ZIP（含报告、诊断 JSONL、调试图片和模板原文）。
- 图像对象由脚本内的编码文本定义，APK 不再内置 PNG 模板；编码文本需在 PC 端用 `temp/pcpimg` 生成。

## Android 运行链路

- 主页“开启悬浮窗”需要系统悬浮窗权限。
- 悬浮球展开后选择“我的脚本”文件夹中的 `.pcs` 文件，并点击“运行脚本”。
- 运行脚本还需要启用“PCP 脚本自动化”无障碍服务，用于截屏和模拟手势。
- 脚本运行要求 Android 11 或更高版本。
- 运行开始后面板自动收起；悬浮球仍可重新展开并点击“停止”。
- 脚本坐标始终相对当前游戏画面。PvZ2 脚本需在横屏游戏状态下运行，竖屏时会拒绝启动。
- “打开日志”会显示半透明日志控制台：横屏固定在右下角，竖屏显示为底部通栏。
- 悬浮窗面板整体可上下滚动；日志控制台可按住日志标题移动到任意位置。
- 每次识别截屏前会短暂隐藏 PCP 悬浮层，避免把悬浮球或日志窗口识别进游戏画面。

## C++ 构建与测试

```powershell
cmake -S . -B build/script -DBUILD_TESTING=ON
cmake --build build/script --parallel
ctest --test-dir build/script --output-on-failure
```
