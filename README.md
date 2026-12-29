<p align="center">
  <picture>
    <img src="./docs/assets/icon.png" width="192" height="192" alt="PCPToolKit" style="border-radius: 40%; object-fit: cover;" >
  </picture>
</p>

<h1 align="center">PCPToolKit</h1>

<br>
<p align="center">
  <a href="https://space.bilibili.com/438757910">
    <img src="https://cdn.simpleicons.org/bilibili" alt="Bilibili" width="24" height="24">
  </a>
  &nbsp;&nbsp;&nbsp;
  <a href="https://qm.qq.com/q/e6lzMhQAmc">
    <img src="https://cdn.simpleicons.org/qq" alt="QQ" width="24" height="24">
  </a>
  &nbsp;&nbsp;&nbsp;
  <a href="https://discord.gg/">
    <img src="https://cdn.simpleicons.org/discord" alt="discord" width="24" height="24">
  </a>
</p>

<div align="center">
  <img alt="language" src="https://img.shields.io/badge/Language-C%2B%2B%20|%20Kotlin-3e77d7?labelColor=6aaff8&style=flat">
</div>
<p align="center">
  <img alt="version" src="https://img.shields.io/badge/Version-v1.0.0-3e77d7?labelColor=6aaff8&style=flat">
  <img alt="platform" src="https://img.shields.io/badge/Platform-Android-3e77d7?labelColor=6aaff8&style=flat">
</p>

<div align="center">
  <picture>
    <img src="./docs/assets/title_intro_zh.png" width="590" height="113" alt="Introduction Title" style="object-fit: cover;" >
  </picture>
</div>

<br>
<p align="center">
  <b>简体中文</b> | <a href="./docs/README_EN.md">English</a>
</p>

---

## 主要功能

### 应用沙箱

- 支持导入兼容的 APK 安装包并在虚拟环境中运行，并提供独立的应用安装目录及数据存储空间
- 运行时变速处理及运行环境管理
- 完善的文件管理与文本编辑系统，可以浏览、编辑、导入及导出沙箱内的文件

### 数据转换

- RTON 与 JSON 格式的双向转换；支持使用用户提供的密钥进行加密与解密
- 热更新 JSON 数据的编码与解码

### 脚本引擎

- 支持用户编写及运行自定义脚本
- 提供模拟点击及图像识别等脚本接口。脚本语法完善，与一般编程基本无异
- 可将图片编码为可嵌入脚本的文本数据，让用户能够自行创建及管理图像识别模板
- 根据屏幕识别结果执行自定义操作流程
- 详见[脚本语言教学文档](docs/script-document_ZH.md)

### 关卡编辑器（开发中）

- 可视化创建及编辑自定义关卡
- 配置植物、僵尸、波次及关卡事件
- 支持关卡 JSON 文件的导入与导出，以及与沙箱联动的关卡加载及实时调试

---

## 源码构建

### 环境要求

- Android Studio
- Android SDK Platform 37
- Android NDK 30.0.16248370（PCP 与内置沙箱）及 25.2.9519653（Pine）
- CMake 3.22.1 或更高版本
- JDK 25

首次构建需要联网下载 Gradle 和 Android 依赖。

沙箱引擎、反射运行库、JNI 与 IPC 已并入 PCP Android 应用模块，统一使用 com.pcptoolkit.sandbox 命名空间，无需单独构建 Bcore。详见[沙箱集成说明](docs/SANDBOX_INTEGRATION.md)。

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

### 构建原生核心

```powershell
cmake -S . -B build/core -DCMAKE_BUILD_TYPE=Release
cmake --build build/core --config Release
```

---

## 声明

本项目为独立开发的免费开源软件项目，仅供学习交流使用。

本项目与 Electronic Arts、PopCap Games、拓维信息及相关游戏开发商、发行商、运营商不存在官方合作、授权、代理或隶属关系。

项目中提及的游戏名称、商标、产品名称及其他第三方标识均归其各自权利人所有，相关名称仅用于说明软件的兼容性及适用范围。不得分发受版权保护的游戏资源与游戏数据。

用户在使用过程中需自行遵守相关平台的使用规则、用户协议与服务条款。因使用本软件可能导致的游戏账号封禁、违规行为等一切后果，作者概不负责。用户需对自身行为负责，并承担使用本软件可能带来的所有风险。

应用虚拟化、运行环境调整、文件编辑、自动化操作及其他相关功能可能导致应用异常、数据损坏、存档丢失、账号限制或其他不可预期的结果。使用前请自行备份重要数据，并确认相关操作符合适用法律法规及相关软件和服务的许可协议。

开发者不鼓励利用本项目破坏网络游戏公平性、损害其他用户权益或干扰第三方服务的正常运行。