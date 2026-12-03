# temp：图片模板文本调试工具

临时目录，用于验证「图片 → 文本 → 图片」这条链路能不能被 PCP 的脚本图像匹配识别。
**不依赖、也不修改 PCP 任何源码**；`libs/script/src/TemplateMatcher.cpp` 的灰度公式、
透明阈值、采样步长和评分公式是照抄进 `src/codec.h` 的，保证这里量出的分数与脚本命中分数同口径。

## 构建

```
build.bat
```

产物 `build\pcpimg.exe`。需要 MSYS2 的 `g++`（`C:\msys64\ucrt64\bin\g++.exe`）；图片读写走 Windows 自带的 GDI+。

也可以直接手搓：

```
C:/msys64/ucrt64/bin/g++.exe -std=c++17 -O2 -municode -static -static-libgcc -static-libstdc++ ^
  src/main.cpp src/image_io.cpp -lgdiplus -lgdi32 -o build/pcpimg.exe
```

## 用法

编码（图片 → 文本）：

```
pcpimg.exe encode 图片路径 [--threshold 0.82] [--out 文本路径] [--trace]
```

- 默认阈值 0.82，`--threshold` 可改。
- 默认写到图片同目录的 `<文件名>.template.txt`，`--out` 可指定。
- `--trace` 打印全部候选（尺寸 / 灰度级数 / 文本长度 / 评分）。
- 没有任何候选达到阈值时，输出评分最高的候选并给出提示。

解码并打分（文本 + 原图 → 匹配值 0-1）：

```
pcpimg.exe decode 文本路径 图片路径 [--out 图片路径]
```

默认把还原图写到 `<文件名>.decoded.png`，同时打印 `匹配评分`。

直接比较两张图：

```
pcpimg.exe score 图片A 图片B
```

## 算法

1. 转灰度（`(r*299 + g*587 + b*114)/1000`，透明像素按 alpha ≥ 32 判定）。
2. 枚举缩略图最长边 4..64（步长 2）与灰度级数 4 / 8 / 16，缩略图按面积均值下采样，透明占比过半的格子记入掩码。
3. 每格减去邻域 MED 预测值，残差按上下文（4 个模型）自适应算术编码，再把整段字节串精确转成 81 个安全 ASCII 字符的进制文本（不用 Base64，无填充浪费）。
4. 解码时按原始宽高双线性放大，用与 `TemplateMatcher::scoreAt` 相同的归一化相关公式和同样的抽样步长打分。
5. 在所有评分 ≥ 阈值的候选里取文本最短的一个。

## 生成的文本怎么用

把 `encode` 输出的整段文本写进脚本即可，脚本里不再需要导入图片：

```text
define daily_img = "…编码文本…"

match rect &daily_img 0 0 1 1 1000
```

`preset_templates.txt` 里保留了原先 APK 内置那几个模板的编码文本（PNG 已删除），需要时直接抄。

## 样例

`testdata/` 下的两张图是脚本生成的测试素材，产物已跑过一次：

```
build\pcpimg.exe encode testdata/card.png
build\pcpimg.exe decode testdata/card.template.txt testdata/card.png
```

`src/codec.h` 的思路与 `test.cpp` 一致，改动主要是把 `RgbaImage` 换成自带的 `Rgba`（PCP 的结构体不可默认构造），以及把评分改成照 TemplateMatcher 的抽样与公式实现。
