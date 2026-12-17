# Secco Launcher

[English](README.md) | [Türkçe](README_TR.md)

> [!IMPORTANT]
> **Secco Launcher is an unofficial modified version of [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2).**
> It is a community project and it is not made, endorsed or supported by the Zalith Launcher team.
> Do not report problems with Secco Launcher to the Zalith Launcher team.

Secco Launcher is a launcher for [Minecraft: Java Edition](https://www.minecraft.net/) on **Android**. It is based on Zalith Launcher 2 (version 2.8.2). The launch core comes from [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher/tree/v3_openjdk/app_pojavlauncher/src/main/jni). The code is open source under the GPL-3.0 license.

Secco Launcher is not affiliated with Mojang Studios or Microsoft. Minecraft is a trademark of Mojang Studios.

## ✨ Features

Secco Launcher keeps every feature of Zalith Launcher 2 and adds:

- **New look:** app name "Secco Launcher", app id `com.secco.launcher`, own signing key and new icons. It can be installed next to Zalith Launcher.
- **Startup animation (SeccoIntro):** a TNT drops, explodes and the "Secco Launcher" name is drawn. About 4 seconds. Tap to skip.
- **New home screen (SeccoHomeScreen):** a left icon rail, a big **Play** button and a **Configure** button, the selected version, a clock, a profile chip and a credits button. Long press on a rail icon shows its name. Some rail icons open a "coming soon" dialog. The P2P button opens the Multiplayer screen.
- **Glass design:** two palettes (Default, Volcanic), a Liquid Glass switch, three corner styles (Sharp, Soft, Round), an accent fill and a glass background card.
- **Performance Mode:** reads the device profile and suggests and applies settings for it.
- **Crash Analyzer:** reads the crash log and explains the likely cause in simple words.
- **World Backup:** makes a zip backup of a world and restores it later.
- **Datapacks Manager:** add and remove datapacks from the version settings.
- **Account name color:** pick a color for each account name. The app database moves from version 2 to 3 for this.
- **Files button:** a new "Files" item in the in-game menu.
- **Streamer Mode:** hides private information on screen while you stream.
- **Turkish translation:** all new texts are translated to Turkish.
- **Legacy control layout import:** import a control layout made for Zalith Launcher 1, Mojo Launcher or PojavLauncher. The launcher detects it and converts it to the new format. Button names, key bindings, sizes and relative positions are kept. Drawers become a button that opens a hidden layer.
- **Quiet start:** the update check, the sponsor popup and legal data collection are turned off. Festival effects are off by default.

## 📝 Short description for the CurseForge API application

Copy this text into the CurseForge API key request form:

> Secco Launcher is an open-source (GPL-3.0) Android launcher for Minecraft: Java Edition, based on Zalith Launcher 2. It lets users download and install the game, manage instances, mods, modpacks and worlds, and search and download content from Modrinth and CurseForge. It is a non-commercial community project. The CurseForge API is used to search mods and modpacks and to read file and dependency information when the user installs a modpack. Downloads come directly from CurseForge and its CDN, and authors' revenue is not affected.
>
> Source code: https://github.com/seccobody-art/Secco-Launcher

## 🔨 Build

Requirements:

- JDK 21 (the GitHub workflows use 21, the Java target is 17)
- Android SDK: **min API 26**, **target API 34**
- Rust toolchain and Android NDK for the PetLib module (the workflows set them up for you)

### GitHub Actions (no setup on your PC)

Go to the **Actions** tab and run a workflow by hand:

| Workflow | Result |
|---|---|
| `Secco build` | Debug APK as an artifact |
| `Secco release build` | Signed release APK as an artifact |

Both ask for the CPU architecture. `arm64` fits almost every modern phone. `all` builds one APK for every architecture.

Repository secrets:

| Secret | Needed for | What it is |
|---|---|---|
| `SECCO_KEYSTORE_B64` | release build | your `secco_release.jks`, base64 encoded |
| `SECCO_STORE_PASSWORD` | release build | keystore password |
| `SECCO_KEY_PASSWORD` | release build | key password (alias is `secco`) |
| `CURSEFORGE_API_KEY` | optional | CurseForge API key, needed for the official CurseForge search |
| `OAUTH_CLIENT_ID` | optional | Microsoft login client id |

Without the two optional keys, Modrinth, offline accounts and the game itself still work.

The CurseForge key comes from an application form at CurseForge (Overwolf reviews it and sends the key by email). Without the key, CurseForge search does not work for most users; only the China mirror (MCIM) can answer.

### Local build

```bash
git clone https://github.com/seccobody-art/Secco-Launcher.git
cd Secco-Launcher
./gradlew ZalithLauncher:assembleDebug -Darch=arm64
```

Keys for a local build. Put each value in a file; these files are already in `.gitignore`, so never commit them.

| File in `ZalithLauncher/` | Environment variable | Use |
|---|---|---|
| `.curseforge_api.txt` | `CURSEFORGE_API_KEY` | CurseForge API key |
| `.oauth_client_id.txt` | `OAUTH_CLIENT_ID` | Microsoft login client id |
| `.store_password.txt` | `STORE_PASSWORD` | keystore password |
| `.key_password.txt` | `KEY_PASSWORD` | key password |

The build puts the CurseForge key into the APK. It is a build input, not a secret in the final file: anyone can read it from the APK. That is the same way Zalith Launcher 2 does it.

## 📜 License

This project is licensed under the **[GPL-3.0 license](LICENSE)**.

### Additional terms (GPLv3 section 7)

These terms come from Zalith Launcher 2 and apply to modified versions:

1. When you distribute a modified version, you must change its name or version number in a reasonable way so that it is different from the original. (GPLv3, 7(c))
   - A modified version **must not** use the name "ZalithLauncher" or the short name "ZL", or a name close to them that can confuse users.
   - Every modified version **must** show in a clear way on the startup screen or the main screen that it is an "unofficial modified version".
   - The app name can be changed in [gradle.properties](./ZalithLauncher/gradle.properties).
2. You must not remove the copyright notices shown by the program. (GPLv3, 7(b))

Secco Launcher follows these terms: it has its own name and id, shows the unofficial version notice on the home screen and in the credits dialog, and keeps the copyright notices of Zalith Launcher 2.

## 📚 Third-party libraries

| Library | Copyright | License | Official link |
|---|---|---|---|
| androidx-appcompat | Copyright © The Android Open Source Project | Apache 2.0 | [Link↗](https://developer.android.com/jetpack/androidx/releases/appcompat) |
| androidx-constraintlayout-compose | Copyright © The Android Open Source Project | Apache 2.0 | [Link↗](https://developer.android.com/develop/ui/compose/layouts/constraintlayout) |
| androidx-webkit | Copyright © The Android Open Source Project | Apache 2.0 | [Link↗](https://developer.android.com/jetpack/androidx/releases/webkit) |
| ANGLE | Copyright 2018 The ANGLE Project Authors | BSD 3-Clause License | [Link↗](http://angleproject.org/) |
| Apache Commons Codec | - | Apache 2.0 | [Link↗](https://commons.apache.org/proper/commons-codec) |
| Apache Commons Compress | - | Apache 2.0 | [Link↗](https://commons.apache.org/proper/commons-compress) |
| Apache Commons IO | - | Apache 2.0 | [Link↗](https://commons.apache.org/proper/commons-io) |
| ByteHook | Copyright © 2020-2024 ByteDance, Inc. | MIT License | [Link↗](https://github.com/bytedance/bhook) |
| BuildKeys | Copyright © 2026 MovTery | Apache 2.0 | [Link↗](https://github.com/MovTery/BuildKeys) |
| Coil Compose | Copyright © 2025 Coil Contributors | Apache 2.0 | [Link↗](https://github.com/coil-kt/coil) |
| Coil Gifs | Copyright © 2025 Coil Contributors | Apache 2.0 | [Link↗](https://github.com/coil-kt/coil) |
| Coil SVG | Copyright © 2025 Coil Contributors | Apache 2.0 | [Link↗](https://github.com/coil-kt/coil) |
| Fishnet | Copyright © 2025 Kyant | Apache 2.0 | [Link↗](https://github.com/Kyant0/Fishnet) |
| gl4es_extra_extra | Copyright © 2016-2018 Sebastien Chevalier; Copyright (c) 2013-2016 Ryan Hileman | MIT License | [Link↗](https://github.com/PojavLauncherTeam/gl4es_extra_extra) |
| Gson | Copyright © 2008 Google Inc. | Apache 2.0 | [Link↗](https://github.com/google/gson) |
| kotlinx.coroutines | Copyright © 2000-2020 JetBrains s.r.o. | Apache 2.0 | [Link↗](https://github.com/Kotlin/kotlinx.coroutines) |
| ktor-client-content-negotiation | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Link↗](https://ktor.io) |
| ktor-client-core | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Link↗](https://ktor.io) |
| ktor-client-okhttp | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Link↗](https://ktor.io) |
| ktor-http | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Link↗](https://ktor.io) |
| ktor-serialization-kotlinx-json | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Link↗](https://ktor.io) |
| LWJGL - Lightweight Java Game Library | Copyright © 2012-present Lightweight Java Game Library All rights reserved. | BSD 3-Clause License | [Link↗](https://github.com/LWJGL/lwjgl3) |
| material-color-utilities | Copyright 2021 Google LLC | Apache 2.0 | [Link↗](https://github.com/material-foundation/material-color-utilities) |
| Maven Artifact | Copyright © The Apache Software Foundation | Apache 2.0 | [Link↗](https://github.com/apache/maven/tree/maven-3.9.9/maven-artifact) |
| Media3 | Copyright © The Android Open Source Project | Apache 2.0 | [Link↗](https://developer.android.com/jetpack/androidx/releases/media3) |
| Mesa | Copyright © The Mesa Authors | MIT License | [Link↗](https://mesa3d.org/) |
| MobileGlues | Copyright © 2025-2026 MobileGL-Dev | LGPL-2.1 License | [Link↗](https://github.com/MobileGL-Dev/MobileGlues) |
| MMKV | Copyright © 2018 THL A29 Limited, a Tencent company. | BSD 3-Clause License | [Link↗](https://github.com/Tencent/MMKV) |
| Navigation 3 | Copyright © The Android Open Source Project | Apache 2.0 | [Link↗](https://developer.android.com/jetpack/androidx/releases/navigation3) |
| NG-GL4ES | Copyright © 2016-2018 Sebastien Chevalier; Copyright © 2013-2016 Ryan Hileman; Copyright (c) 2025-2026 BZLZHH | MIT License | [Link↗](https://github.com/BZLZHH/NG-GL4ES) |
| OkHttp | Copyright © 2019 Square, Inc. | Apache 2.0 | [Link↗](https://github.com/square/okhttp) |
| Okio | Copyright © 2013 Square, Inc. | Apache 2.0 | [Link↗](https://square.github.io/okio/) |
| OpenNBT | Copyright © 2013-2021 Steveice10. | MIT License | [Link↗](https://github.com/GeyserMC/OpenNBT) |
| Process Phoenix | Copyright © 2015 Jake Wharton | Apache 2.0 | [Link↗](https://github.com/JakeWharton/ProcessPhoenix) |
| proxy-client-android | - | LGPL-3.0 License | [Link↗](https://github.com/TouchController/TouchController) |
| Reorderable | Copyright © 2023 Calvin Liang | Apache 2.0 | [Link↗](https://github.com/Calvin-LL/Reorderable) |
| sdl2-compat | Copyright (C) 2026 Sam Lantinga <slouken@libsdl.org> | Zlib License | [Link↗](https://github.com/libsdl-org/sdl2-compat) |
| SDL3 | Copyright (C) 1997-2026 Sam Lantinga <slouken@libsdl.org> | Zlib License | [Link↗](https://github.com/libsdl-org/SDL) |
| SimpleFPEWrapper | Copyright © 2026 MobileGL-Dev | LGPL-3.0 License | [Link↗](https://github.com/MobileGL-Dev/SimpleFPEWrapper) |
| sora-editor | Copyright (C) 2020-2026 Rosemoe | LGPL-2.1 License | [Link↗](https://github.com/Rosemoe/sora-editor) |
| StringFog | Copyright © 2016-2023, Megatron King | Apache 2.0 | [Link↗](https://github.com/MegatronKing/StringFog) |
| tm4e (TextMate for Eclipse) | Copyright © Eclipse Foundation | EPL-2.0 License | [Link↗](https://github.com/eclipse-tm4e/tm4e) |
| XZ for Java | Copyright © The XZ for Java authors and contributors | 0BSD License | [Link↗](https://tukaani.org/xz/java.html) |
