# PCPToolKit 脚本语言 — PCP Script (PCS) 教学文档

该软件的脚本系统是项目的核心功能之一。脚本语言实现丰富，支持近似于高级语言编程的语法，从数据类型到条件、循环语句，且内置了~~一点都不~~成熟的图像识别技术。该文档详细介绍了 PCS 脚本语言的语法和作用，用户可查阅该文档快速上手 PCS 脚本语言的编写。

---

# 基本语法

## 编写规则

### 语句

每个语句占一行。语言对缩进敏感，因此需要通过缩进区分代码块。可以使用两个空格或四个空格缩进。整个脚本需要保持一致的缩进空格格式。

### 识别

所有屏幕坐标和识别区域使用横屏状态下的归一化相对坐标，范围为 `[0, 1]`。屏幕左上角的 `x` 和 `y` 坐标均为 `0`，右下角两个坐标均为 `1`。

比如一个 1920 x 1080 的手机显示屏，`x = 0.6`，`y = 0.7`，那么相当于在手机屏的 `(1152, 756)` 处执行某个操作。

可能不适配比较特殊的分辨率，~~比如 Iphone DUO。~~

## 值类型

与编程语言类似，PCS 将数据分为了不同类型：

| 类型 | 标识 | 示例 |
| :--- | :--- | :--- |
| 整数 | int | `123` |
| 浮点数 | float | `1.05` |
| 字符串 | str | `"text"` |
| 布尔值 | bool | `true`、`false` |
| 变量 | | `$var` |
| 数组 | list | `["A", "B"]` |
| 图像对象 | imgobj | `&IMAGE_NAME` |

整数、浮点数、字符串、布尔值的介绍略。~~你都写脚本了这些应该还是多多少少听过吧，光看上表应该也能猜得八九不离十了~~。以下会对变量、数组和图像对象进行说明。

### 变量

用户可使用 `let` 定义变量。对于一个变量，无论如何都要在前面加 `$` 前缀，无论是在定义时还是引用时。

变量名称仅支持字母、数字和下划线，且大小写敏感。用户不可定义与内置变量重名的变量和与关键字重名的变量。

### 数组

PCS 为用户提供了存储一组数据的方式。用户可以定义数组 (列表)，如：
```text
let $lst = [1, 1, 4, 5, 1, 4]
```
可以通过数组索引访问数组的内容，例：
```text
print $lst[0]   # 打印 lst 的第 0 个数据 (输出 1)
```
数组索引可以直接作为左值 (即可以直接被赋值)：
```text
$lst[2] = 5   # 第 2 个数据被改成了 5
```

### 图像对象

图像对象可以理解为一种特殊的字符串。它可以用于存储一个被编码的图片文本数据。定义例子：
```text
define IMG = "Adj29noaK7b..."   # 定义一个图像对象 IMG
```
调用时，在对象名前添加字符 `&` (不是位运算与！)：
```text
match grey coord &IMG 0 0 1 1 1000 0.8
```
有关图像识别，详见下文。在此不多赘述。

## 运算符

顾名思义，运算符是在 PCS 中用于执行数学和逻辑等操作的符号。目前支持以下运算符：

| 参数名 | 说明 |
| :--- | :--- |
| + - * / | 算术运算 |
| == != < <= > >= | 比较运算 |
| && \|\| ! | 逻辑运算 |

算术运算即基本数学运算。对于 `+` 符号，除了基本加法，在任一操作数是字符串时会选择执行字符串拼接操作，两个数组相加时就执行数组合并操作。

同其他编程语言类似，PCS 也有优先级处理。运算符的优先级从高到低排序：`* /`、`+ -`、比较运算、`!` (非)、`&&` (与)、`||` (或)；

算术运算会返回浮点数类型，而比较与逻辑运算则会返回布尔值类型：`false` (假) 和 `true` (真)。需注意，`0`、空字符串、空数组都为 `false`，其余为 `true`。

## 内置变量

图像识别结果会写入以下内置变量。这些内置变量只读，且用户不可将普通变量命名为内置变量的名称。

| 变量 | 数据类型 | 说明 |
| :--- | :--- | :--- |
| $FOUND | bool | 最近一次识别是否命中 |
| $MATCH_COUNT | int | 最近一次识别命中的数量 |
| $MATCHES | list | 全部命中结果 |
| $MATCH_X | float | 命中模板左上角 x 坐标 |
| $MATCH_Y | float | 命中模板左上角 y 坐标 |
| $MATCH_CX | float | 命中模板中心 x 坐标 |
| $MATCH_CY | float | 命中模板中心 y 坐标 |
| $MATCH_W | float | 命中模板相对宽度 |
| $MATCH_H | float | 命中模板相对高度 |
| $MATCH_SCORE | float | 最近一次匹配相似度 |

### MATCHES

存储在框选区域内识别到的全部的命中结果。每项用 5 个元素的数组表示。每个元素分别对应「命中模板左上角 x 坐标」、「命中模板左上角 y 坐标」、「命中模板相对宽度」、「命中模板相对高度」以及「匹配相似度」。

### MATCH_SCORE

图像对象与框选区域内命中模板的匹配相似度，范围由 0 到 1。越接近 1，说明匹配相似度越高。未命中时，坐标和相似度均重置为 `0`。

---

# 接口索引

| 接口 | 种类 | 描述 |
| --- | --- | --- |
| [let](script-document_EN.md#let) | $\\color{#55aa55}{\textsf{声明}}$ | 创建变量并赋值 |
| [print](script-document_EN.md#print) | $\\color{#5588aa}{\textsf{流程}}$ | 向日志输出表达式的值 |
| [if](script-document_EN.md#if) | $\\color{#5588aa}{\textsf{流程}}$ | 条件分支语句 |
| [in](script-document_EN.md#in) | $\\color{#aa55ff}{\textsf{表达式}}$ | 判断元素是否在数组中，或子串是否在字符串中 |
| [for](script-document_EN.md#for) | $\\color{#5588aa}{\textsf{流程}}$ | 遍历数组 |
| [range](script-document_EN.md#range) | $\\color{#aa55ff}{\textsf{表达式}}$ | 生成整数序列 |
| [len](script-document_EN.md#len) | $\\color{#aa55ff}{\textsf{表达式}}$ | 返回数组元素个数或字符串长度 |
| [while](script-document_EN.md#while) | $\\color{#5588aa}{\textsf{流程}}$ | 条件循环语句 |
| [break](script-document_EN.md#break) | $\\color{#5588aa}{\textsf{流程}}$ | 跳出当前循环 |
| [continue](script-document_EN.md#continue) | $\\color{#5588aa}{\textsf{流程}}$ | 跳过本次循环的剩余语句，进入下一次循环 |
| [stop](script-document_EN.md#stop) | $\\color{#5588aa}{\textsf{流程}}$ | 立即结束脚本 |
| [wait](script-document_EN.md#wait) | $\\color{#5588aa}{\textsf{流程}}$ | 等待指定时间 |
| [tap](script-document_EN.md#tap) | $\\color{#5588ff}{\textsf{操作}}$ | 模拟点击屏幕 |
| [swipe](script-document_EN.md#swipe) | $\\color{#5588ff}{\textsf{操作}}$ | 模拟滑动 |
| [define](script-document_EN.md#define) | $\\color{#55aa55}{\textsf{声明}}$ | 按模板图片的编码文本创建图像对象 |
| [match](script-document_EN.md#match) | $\\color{#ff9900}{\textsf{图像识别}}$ | 在指定矩形区域内识别模板，返回最佳命中 |
| [match_all](script-document_EN.md#match_all) | $\\color{#ff9900}{\textsf{图像识别}}$ | 在指定矩形区域内识别模板，返回所有非重叠命中 |
| [speed](script-document_EN.md#speed) | $\\color{#ff5555}{\textsf{高级操作}}$ | 设置沙箱内应用的速度 |
| [create](script-document_EN.md#create) | $\\color{#ff5555}{\textsf{高级操作}}$ | 在沙箱内创建目录或文件 |
| [delete](script-document_EN.md#delete) | $\\color{#ff5555}{\textsf{高级操作}}$ | 在沙箱内删除目录或文件 |

## let

$\\color{#55aa55}{\textsf{变量}}$

- 描述

  创建变量并赋值。

- 语法

  ```text
  let <var> = <expr>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | var | 变量 | 变量名 |
  | expr | 表达式 | 要赋的值 |

- 备注
  - 已存在的变量可以直接赋值，无需 `let` 声明；
  - 内置变量（常量）是只读的，`let` 声明和赋值操作无效。

- 示例

```text
let $count = 0
$count = $count + 1
$list[0] = true
```


## print

$\\color{#5588aa}{\textsf{流程}}$

- 描述

  向日志输出表达式的值。

- 语法

  ```text
  print <expr>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | expr | 表达式 | 要输出的内容 |

- 示例

```text
print "count=" + $MATCH_COUNT
```


## if

$\\color{#5588aa}{\textsf{流程}}$

- 描述

  条件分支语句。

- 语法

  ```text
  if <expr>:
    ...
  [elif <expr>:
    ...]
  [else:
    ...]
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | expr | 表达式 | 条件 |

- 示例

```text
if $a == 1:
  print "one"
elif $a == 2:
  print "two"
else:
  print "other"
```


## in

$\\color{#aa55ff}{\textsf{表达式}}$

- 描述

  判断元素是否在数组中，或子串是否在字符串中。

- 语法

  ```text
  <element> in <iterable>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | element | 任意 | 要查找的元素或子串 |
  | iterable | list \| str | 数组或字符串 |

- 返回值

  若判断为真，返回 `true`，否则返回 `false`。

- 示例

```text
$i in [1, 2, 3]
"bc" in "abcd"
```


## for

$\\color{#5588aa}{\textsf{流程}}$

- 描述

  遍历数组。

- 语法

  ```text
  for <iterator> in <iterable>:
    ...
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | iterator | 变量 | 循环变量 |
  | iterable | list | 要遍历的数组 |

- 示例

```text
for $i in range(len($MATCHES)):
  print $MATCHES[$i][4]
```


## range

$\\color{#aa55ff}{\textsf{表达式}}$

- 描述

  生成整数序列。

- 语法

  ```text
  range([<start>], <end>, [<step>])
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | start | int | 起点，默认 0，可选 |
  | end | int | 终点 (不含) |
  | step | int | 步长，可为负数，可选 |

- 返回值

  `list` 数组。

- 备注
  - `range(5)` 得到 `[0, 1, 2, 3, 4]`
  - `range(5, 0, -2)` 得到 `[5, 3, 1]`

- 示例

```text
let $lst1 = range(5)          # [0, 1, 2, 3, 4]
let $lst2 = range(5, 0, -2)   # [5, 3, 1]
for $i in range(5):
  print $i
```


## len

$\\color{#aa55ff}{\textsf{表达式}}$

- 描述

  返回数组元素个数或字符串长度。

- 语法

  ```text
  len(<iterable>)
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | iterable | list \| str | 数组或字符串 |

- 返回值

  `int`，代表数组元素个数或字符串长度数。

- 示例

```text
for $i in range(len($MATCHES)):
  print $MATCHES[$i][4]
```


## while

$\\color{#5588aa}{\textsf{流程}}$

- 描述

  条件循环语句。

- 语法

  ```text
  while <expr>:
    ...
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | expr | 表达式 | 循环条件 |

- 示例

```text
while $count < 10:
  $count = $count + 1
```


## break

$\\color{#5588aa}{\textsf{流程}}$

- 描述

  跳出当前循环。

- 语法

  ```text
  break
  ```

- 备注
  - 只能出现在 `for` 或 `while` 循环内，在循环外使用会报错；
  - 嵌套循环中，只跳出 `break` 所在的那一层循环。

- 示例

```text
for $i in range(10):
  if $i == 5:
    break
  print $i   # 分别输出 0 1 2 3 4
```


## continue

$\\color{#5588aa}{\textsf{流程}}$

- 描述

  跳过本次循环的剩余语句，进入下一次循环。

- 语法

  ```text
  continue
  ```

- 备注
  - 只能出现在 `for` 或 `while` 循环内，在循环外使用会报错。

- 示例

```text
for $i in range(6):
  if $i == 3:
    continue
  print $i   # 输出 0 1 2 4 5
```


## stop

$\\color{#5588aa}{\textsf{流程}}$

- 描述

  立即结束脚本。

- 语法

  ```text
  stop
  ```

- 示例

```text
if $FOUND:
  stop
```


## wait

$\\color{#5588aa}{\textsf{流程}}$

- 描述

  等待指定时间。

- 语法

  ```text
  wait <duration>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | duration | int | 等待毫秒数 |

- 示例

```text
wait 500
```


## tap

$\\color{#5588ff}{\textsf{操作}}$

- 描述

  模拟点击屏幕。

- 语法

  ```text
  tap <x> <y>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | x | float | x 坐标 |
  | y | float | y 坐标 |

- 示例

```text
tap 0.5 0.5
```


## swipe

$\\color{#5588ff}{\textsf{操作}}$

- 描述

  模拟滑动。

- 语法

  ```text
  swipe <x1> <y1> <x2> <y2> <duration>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | x1 | float | 起点 x 坐标 |
  | y1 | float | 起点 y 坐标 |
  | x2 | float | 终点 x 坐标 |
  | y2 | float | 终点 y 坐标 |
  | duration | int | 持续毫秒数 |

- 示例

```text
swipe 0.8 0.5 0.2 0.5 300
```


## define

$\\color{#55aa55}{\textsf{声明}}$

- 描述

  按模板图片的编码文本创建图像对象。

- 语法

  ```text
  define <obj> = <text>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | obj | imgobj | 图像对象名 |
  | text | str | 由图像编码工具生成的模板文本 |

- 备注
  - 通过 `&名称` 引用该对象；
  - 内置变量不能用作 `define` 的名字。

- 示例

```text
define IMG = "NW~e9zpjwdZ^QD9^oneV@bGB9WGRtaO:QNcXo.AzN~._k_BgDn"
match grey rect &IMG 0 0 1 1 1000 0.81
```


## match

$\\color{#ff9900}{\textsf{图像识别}}$

- 描述

  在指定矩形区域内识别模板，返回最佳命中。

- 语法

  ```text
  match grey rect <obj> <x0> <y0> <width> <height> [<timeout>] [<threshold>]
  ```

  ```text
  match color rect <obj> <x0> <y0> <width> <height> [<timeout>] [<threshold>]
  ```

  ```text
  match grey coord <obj> <x0> <y0> <x1> <y1> [<timeout>] [<threshold>]
  ```

  ```text
  match color coord <obj> <x0> <y0> <x1> <y1> [<timeout>] [<threshold>]
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | x0 | float | 区域左上角 x 坐标 |
  | y0 | float | 区域左上角 y 坐标 |
  | x1 | float | 区域右下角 x 坐标 |
  | y1 | float | 区域右下角 y 坐标 |
  | width | float | 区域相对宽度 |
  | height | float | 区域相对高度 |
  | obj | imgobj | 图像对象模板 |
  | timeout | int | Polling window in ms, optional, default 0 (single attempt); a positive value keeps polling within the window without interrupting an in-flight recognition |
  | threshold | float | 相似度阈值，可选，默认 0.82，范围 [0, 1] |

- 备注
  - `grey` 为灰度比较模式，`color` 为颜色 (红绿蓝三通道) 比较模式；
  - Android 无障碍截图受系统频率限制，实际截图请求需至少间隔 350 毫秒；
  - In the default compatible mode each attempt has an independent safety cap (currently 5000 ms), may wait for the screenshot rate limit, and returns immediately when the preferred scale hits instead of exhausting backup scales; on a miss it falls back through ±5%/±10%/±20%/±30% candidates. Only explicit `Host.strictVisionBudget()` mode treats timeout as a strict end-to-end budget and drops late results;
  - 识别结果写入[内置变量](script-document_EN.md#内置变量)。

- 示例

```text
match color coord &IMG 0 0 0.5 0.5 1000 0.9   # 在以两个角定义的区域内识别
match grey rect &IMG 0 0 1 1 1000             # 在以相对宽高定义的区域内识别
if $FOUND:
  tap $MATCH_CX $MATCH_CY
```


## match_all

$\\color{#ff9900}{\textsf{图像识别}}$

- 描述

  在指定矩形区域内识别模板，返回所有非重叠命中。

- 语法

  ```text
  match_all grey rect <obj> <x0> <y0> <width> <height> [<timeout>] [<threshold>]
  ```

  ```text
  match_all color rect <obj> <x0> <y0> <width> <height> [<timeout>] [<threshold>]
  ```

  ```text
  match_all grey coord <obj> <x0> <y0> <x1> <y1> [<timeout>] [<threshold>]
  ```

  ```text
  match_all color coord <obj> <x0> <y0> <x1> <y1> [<timeout>] [<threshold>]
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | x0 | float | 区域左上角 x 坐标 |
  | y0 | float | 区域左上角 y 坐标 |
  | x1 | float | 区域右下角 x 坐标 |
  | y1 | float | 区域右下角 y 坐标 |
  | width | float | 区域相对宽度 |
  | height | float | 区域相对高度 |
  | obj | imgobj | 图像对象模板 |
  | timeout | int | Polling window in ms, optional, default 0 (single attempt); a positive value keeps polling within the window without interrupting an in-flight recognition |
  | threshold | float | 相似度阈值，可选，默认 0.82，范围 [0, 1] |

- 备注
  - By default returns all matches from a complete preferred-scale search; other candidate scales are searched only after a miss; valid matches from a completed scale may be returned after truncation/timeout, while incomplete single-scale results never count as hits;
  - Incomplete-scale results are not accepted by default; cross-scale exhaustive search with NMS remains an explicit strategy;
  - 命中数量上限为 64；
  - 识别结果写入[内置变量](script-document_EN.md#内置变量)。

- 示例

```text
match_all grey rect &IMG 0 0 1 1 1000 0.88
print "count=" + $MATCH_COUNT
for $item in $MATCHES:
  let $centerX = $item[0] + $item[2] / 2
  let $centerY = $item[1] + $item[3] / 2
  tap $centerX $centerY
```


## speed

$\\color{#ff5555}{\textsf{高级操作}}$

- 描述

  设置沙箱内应用的速度。

- 语法

  ```text
  speed <multiplier>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | multiplier | float | 变速倍率，范围为 0.05 至 10 |

- 示例

```text
speed 2
let $slow = 0.5
speed $slow
```


## create

$\\color{#ff5555}{\textsf{高级操作}}$

- 描述

  在沙箱内创建目录或文件。

- 语法

  ```text
  create folder <path>
  ```

  ```text
  create file <path> <text>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | path | str | 目录或文件路径 |
  | text | str | 写入的文本 |

- 备注
  - 路径必须以 `/` 开头，且只能位于 `/data/app`、`/data/user/0`、`/storage/emulated/0` 之下 (即文件管理界面的三个初始目录)；
  - 默认以 UTF-8 格式写入；
  - 父目录不存在会自动创建。同名文件会直接覆盖。

- 示例

```text
create folder "/data/app/test"         # 创建 test 文件夹
let $text = "hello world"
create file "/data/app/a.json" $text   # 创建 a.json
```


## delete

$\\color{#ff5555}{\textsf{高级操作}}$

- 描述

  在沙箱内删除目录或文件。

- 语法

  ```text
  delete folder <path>
  ```

  ```text
  delete file <path>
  ```

- 参数

  | 参数名 | <div style="width: 4em">数据类型</div> | 说明 |
  | :--- | :--- | :--- |
  | path | str | 目录或文件路径 |

- 示例

```text
delete folder "/data/app/test"
delete file "/data/app/a.json"
```
