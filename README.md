<p align="center">
  <picture>
    <img src="./docs/assets/icon.png" width="192" height="192" alt="PCPToolKit" style="border-radius: 40%; object-fit: cover;" >
  </picture>
</p>

<h1 align="center">PCPToolKit</h1>

**简体中文** | [English](README.en-US.md)

> 面向《植物大战僵尸2》中国版的安卓游戏工具箱

PCP Toolkit（简称 PCP）是一个安卓游戏辅助兼工具箱应用，专注于手机游戏《植物大战僵尸2》中国版（简称 pvz2）。

> PCP 仍在早期开发中。格式支持、界面和项目结构可能发生变化。

## 当前功能

- **游戏文件的格式转换**：`RTON → JSON`、`JSON → RTON`。
- **自动判断方向**：自动模式下，`.rton` 转为 `.json`，`.json` 转为 `.RTON`。
- **可选加密**：编码时填写 `RTONKey` 可输出加密 RTON；解码加密 RTON 时需要提供正确密钥。
- **任务反馈**：显示当前阶段、处理进度、成功/失败统计和逐项结果，并支持取消。
- **双语界面**：内置简体中文与英文，可在应用内切换。
- **原生核心**：RTON/JSON 转换由 C++ 实现，通过 JNI 接入 Android 应用。
- **基础沙箱**：从系统文件选择器导入 APK，在 PCP 私有目录中隔离安装、列出、启动和卸载。

当前支持 Android 7.0（API 24）及以上版本，构建目标包含 `arm64-v8a` 与 `x86_64`。

## 计划功能

以下内容均为规划，不代表当前版本已经可用：

- 开发电脑版 PCP。
- 使用图像识别操作手机或电脑模拟器上的 pvz2，实现自动刷取资源、通关等游戏自动化。
- 内置可视化 pvz2 关卡编辑器，并支持一键导入关卡文件。
- 建立脚本分享社区。
- 全面完善界面 UI。

## 从源码构建

### 环境要求

- Android Studio
- Android SDK Platform 37
- Android NDK
- CMake 3.22.1 或更高版本
- JDK 25

首次构建需要联网下载 Gradle 和 Android 依赖。

### 构建 Android 应用

Windows：

```powershell
cd apps/android
.\gradlew.bat :app:assembleDebug
```

生成的调试 APK 位于：

```text
apps/android/app/build/outputs/apk/debug/app-debug.apk
```

常用检查命令：

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

### 构建原生核心

```powershell
cmake -S . -B build/core -DCMAKE_BUILD_TYPE=Release
cmake --build build/core --config Release
```

## 项目结构

```text
apps/
  android/          Android 应用、Compose 界面与 JNI 桥接
    Bcore/          Apache-2.0 Blacks BlackBox 沙箱内核
    black-reflection/  沙箱内核使用的反射支持库
    compiler/      沙箱内核使用的注解处理器
libs/
  common/           文件读写与国际化公共代码
  rton/             RTON/JSON 编解码、加密与批量转换
  script/           脚本语言、运行时与图像模板匹配
CMakeLists.txt      仓库根 CMake 工程
```

Android 应用直接读取 `apps/android/app/src/main/assets/lang/` 下的语言文件。该目录是应用文案的唯一来源。

## 参与贡献

- 提交问题前，先搜索现有 [Issues](https://github.com/Vacancyo/PCPToolKit/issues)。
- RTON 相关问题请附上可复现步骤、应用版本与最短错误信息。
- 提交改动时保持范围集中，并同步维护中文、英文文档和界面文案。
- 不要提交受版权保护的游戏资源、解密后的游戏数据或加密密钥。

## 免责声明

PCP 是非官方社区项目，与 PopCap Games、EA 或其合作方无隶属或认可关系。“植物大战僵尸”及相关图形、名称和游戏资源的权利归其各自权利人所有。

请仅在遵守适用法律、游戏用户协议和第三方权利的前提下使用 PCP。修改游戏文件前务必备份。不得分发受版权保护的游戏资源、解密后的游戏数据或加密密钥。项目不保证转换结果适用于所有游戏版本或用途。

## 许可证

本仓库目前尚未声明开源许可证。
