<p align="center">
  <picture>
    <img src="assets/icon.png" width="192" height="192" alt="PCPToolKit" style="border-radius: 40%; object-fit: cover;" >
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
    <img src="assets/title_intro_en.png" width="590" height="113" alt="Introduction Title" style="object-fit: cover;" >
  </picture>
</div>

<br>
<p align="center">
  <a href="../README.md">简体中文</a> | <b>English</b>
</p>

---

## Main Features

### Sandbox

- Supports importing compatible APK packages and running them in a virtual environment, with an independent application installation directory and data storage space
- Runtime speed adjustment and runtime environment management
- A complete file management and text editing system for browsing, editing, importing, and exporting files inside the sandbox

### Converter

- Bidirectional conversion between RTON and JSON formats, with encryption and decryption using user-provided keys
- Encoding and decoding of hot-update JSON data

### Scripts

- Supports user-written custom scripts and their execution
- Provides script APIs for simulated taps and image recognition. The scripting syntax is comprehensive and works much like general-purpose programming
- Encodes images into text data that can be embedded in scripts, so users can create and manage their own image recognition templates
- Executes custom action flows based on on-screen recognition results
- See [Script Language Introduction Document](script-document_EN.md)

### Level Editor (In Development)

- Visually create and edit custom levels
- Configure plants, zombies, waves, and level events
- Supports importing and exporting level JSON files, as well as level loading and real-time debugging linked with the sandbox

---

## Building from Source

### Requirements

- Android Studio
- Android SDK Platform 37
- Android NDK
- CMake 3.22.1 or later
- JDK 25

The first build requires an Internet connection to download Gradle and Android dependencies.

### Build the Android app

Windows：

```powershell
cd apps/android
.\gradlew.bat :app:assembleDebug
```

The generated debug APK is located at:

```text
apps/android/app/build/outputs/apk/debug/app-debug.apk
```

### Build the Native Core

```powershell
cmake -S . -B build/core -DCMAKE_BUILD_TYPE=Release
cmake --build build/core --config Release
```

---

## Disclaimer

This project is an independently developed, free, open-source software project intended for learning and communication purposes only.

This project has no official cooperation, authorization, agency, or affiliation with Electronic Arts, PopCap Games, Talkweb, or any related game developers, publishers, or operators.

The game names, trademarks, product names, and other third-party identifiers mentioned in this project are the property of their respective owners. Such names are used solely to describe the software's compatibility and scope of application. Copyrighted game resources and game data must not be distributed.

Users must comply with the usage rules, user agreements, and terms of service of the relevant platforms. The author accepts no responsibility for any consequences arising from the use of this software, including but not limited to game account bans and rule violations. Users are solely responsible for their own conduct and assume all risks that may arise from using this software.

Application virtualization, runtime environment adjustments, file editing, automated operations, and other related features may cause application malfunctions, data corruption, loss of save data, account restrictions, or other unpredictable results. Please back up important data before use, and confirm that all operations comply with applicable laws and regulations as well as the license agreements of the relevant software and services.

The developer does not encourage using this project to undermine the fairness of online games, harm the rights and interests of other users, or interfere with the normal operation of third-party services.

---

## License

Except for third-party content that is expressly stated otherwise, the original source code of this project is licensed under the GNU General Public License v3.0.

For the full license text, please refer to the LICENSE file.

Third-party dependencies and related content are governed by their respective licenses and authorization terms. For details, please refer to NOTICE.md.