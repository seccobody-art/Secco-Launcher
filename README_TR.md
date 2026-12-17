# Secco Launcher

[English](README.md) | [Türkçe](README_TR.md)

> [!IMPORTANT]
> **Secco Launcher, [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2) tabanlı resmi olmayan, değiştirilmiş bir sürümdür.**
> Bu bir topluluk projesidir. Zalith Launcher ekibi tarafından yapılmamıştır, onlar tarafından onaylanmamıştır ve onlar tarafından desteklenmez.
> Secco Launcher ile ilgili sorunları Zalith Launcher ekibine bildirmeyin.

Secco Launcher, **Android** üzerinde [Minecraft: Java Edition](https://www.minecraft.net/) için bir başlatıcıdır. Zalith Launcher 2 (sürüm 2.8.2) tabanlıdır. Başlatma çekirdeği [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher/tree/v3_openjdk/app_pojavlauncher/src/main/jni) projesinden gelir. Kaynak kodu GPL-3.0 lisansı ile açıktır.

Secco Launcher, Mojang Studios veya Microsoft ile bağlantılı değildir. Minecraft, Mojang Studios'un ticari markasıdır.

## ✨ Özellikler

Secco Launcher, Zalith Launcher 2'nin tüm özelliklerini korur ve şunları ekler:

- **Yeni görünüm:** "Secco Launcher" uygulama adı, `com.secco.launcher` uygulama kimliği, kendi imza anahtarı ve yeni ikonlar. Zalith Launcher'ın yanına kurulabilir.
- **Açılış animasyonu (SeccoIntro):** TNT düşer, patlar ve "Secco Launcher" adı çizilir. Yaklaşık 4 saniye. Dokununca atlanır.
- **Yeni ana sayfa (SeccoHomeScreen):** Solda ikon şeridi, büyük **Play** ve **Configure** düğmeleri, seçili sürüm, saat, profil düğmesi ve krediler düğmesi. Şeritteki bir simgeye uzun basınca adı görünür. Bazı simgeler "yakında" penceresi açar. P2P düğmesi Çok Oyunculu ekranını açar.
- **Cam tasarım:** İki palet (Default, Volcanic), Liquid Glass anahtarı, üç köşe stili (Sharp, Soft, Round), vurgu dolgusu ve cam efektli arka plan kartı.
- **Performans Modu:** Cihaz profilini okur, buna göre ayarları önerir ve uygular.
- **Crash Analyzer:** Çökme kaydını okur, olası nedeni sade bir dille anlatır.
- **Dünya Yedeği:** Dünyayı zip olarak yedekler, sonra geri yükler.
- **Datapack Yöneticisi:** Sürüm ayarlarından datapack ekler ve çıkarır.
- **Hesap adı rengi:** Her hesap adı için bir renk seçilir. Bu yüzden uygulama veritabanı 2'den 3'e geçer.
- **Files düğmesi:** Oyun içi menüde yeni bir "Files" öğesi.
- **Streamer Modu:** Yayın sırasında ekrandaki özel bilgileri gizler.
- **Türkçe çeviri:** Bütün yeni metinler Türkçeye çevrildi.
- **Eski kontrol layoutu içe aktarma:** Zalith Launcher 1, Mojo Launcher veya PojavLauncher için yapılmış bir kontrol layoutunu içe aktar. Başlatıcı dosyayı tanır ve yeni biçime çevirir. Buton adları, tuş atamaları, boyutlar ve göreli konumlar korunur. Drawer grupları, gizli bir katmanı açan bir butona dönüşür.
- **Sessiz başlangıç:** Güncelleme kontrolü, sponsor penceresi ve yasal veri toplama kapalı. Festival efektleri varsayılan olarak kapalı.

## 📝 CurseForge API başvurusu için kısa açıklama

Bu İngilizce metni CurseForge API anahtarı formuna kopyalayın:

> Secco Launcher is an open-source (GPL-3.0) Android launcher for Minecraft: Java Edition, based on Zalith Launcher 2. It lets users download and install the game, manage instances, mods, modpacks and worlds, and search and download content from Modrinth and CurseForge. It is a non-commercial community project. The CurseForge API is used to search mods and modpacks and to read file and dependency information when the user installs a modpack. Downloads come directly from CurseForge and its CDN, and authors' revenue is not affected.
>
> Source code: https://github.com/seccobody-art/Secco-Launcher

## 🔨 Derleme

Gerekenler:

- JDK 21 (GitHub akışları 21 kullanır, Java hedefi 17)
- Android SDK: **en düşük API 26**, **hedef API 34**
- PetLib modülü için Rust araç zinciri ve Android NDK (akışlar bunları kendisi kurar)

### GitHub Actions (bilgisayarda kurulum gerekmez)

**Actions** sekmesine git ve bir akışı elle başlat:

| Akış | Sonuç |
|---|---|
| `Secco build` | Hata ayıklama APK'sı, artifact olarak |
| `Secco release build` | İmzalı sürüm APK'sı, artifact olarak |

İkisi de CPU mimarisini sorar. `arm64` neredeyse bütün yeni telefonlara uyar. `all` her mimari için tek APK derler.

Depo secret'ları:

| Secret | Nerede gerekli | Nedir |
|---|---|---|
| `SECCO_KEYSTORE_B64` | sürüm derlemesi | `secco_release.jks` dosyası, base64 kodlu |
| `SECCO_STORE_PASSWORD` | sürüm derlemesi | keystore şifresi |
| `SECCO_KEY_PASSWORD` | sürüm derlemesi | anahtar şifresi (takma ad `secco`) |
| `CURSEFORGE_API_KEY` | isteğe bağlı | CurseForge API anahtarı, resmi CurseForge araması için |
| `OAUTH_CLIENT_ID` | isteğe bağlı | Microsoft girişi istemci kimliği |

İki isteğe bağlı anahtar olmadan da Modrinth, çevrimdışı hesaplar ve oyunun kendisi çalışır.

CurseForge anahtarı bir başvuru formu ile alınır. Overwolf formu inceler ve anahtarı e-posta ile gönderir. Anahtar olmadan CurseForge aramasi çoğu kullanıcı için çalışmaz; sadece Çin aynası (MCIM) yanıt verebilir.

### Yerel derleme

```bash
git clone https://github.com/seccobody-art/Secco-Launcher.git
cd Secco-Launcher
./gradlew ZalithLauncher:assembleDebug -Darch=arm64
```

Yerel derleme için anahtarlar. Her değeri bir dosyaya yaz. Bu dosyalar `.gitignore` içinde, yani onları asla commit etme.

| `ZalithLauncher/` içindeki dosya | Ortam değişkeni | Ne için |
|---|---|---|
| `.curseforge_api.txt` | `CURSEFORGE_API_KEY` | CurseForge API anahtarı |
| `.oauth_client_id.txt` | `OAUTH_CLIENT_ID` | Microsoft girişi istemci kimliği |
| `.store_password.txt` | `STORE_PASSWORD` | keystore şifresi |
| `.key_password.txt` | `KEY_PASSWORD` | anahtar şifresi |

Derleme, CurseForge anahtarını APK'nın içine koyar. Anahtar bir derleme girdisidir, son dosyada gizli kalmaz: isteyen biri APK'dan okuyabilir. Zalith Launcher 2 de aynı yöntemi kullanır.

## 📜 Lisans

Bu proje **[GPL-3.0 lisansı](LICENSE)** ile lisanslanmıştır.

### Ek şartlar (GPLv3 madde 7)

Bu şartlar Zalith Launcher 2'den gelir ve değiştirilmiş sürümler için geçerlidir:

1. Değiştirilmiş bir sürümü dağıtırken, orijinalinden farklı olduğunu göstermek için adını veya sürüm numarasını uygun bir şekilde değiştirmelisin. (GPLv3, 7(c))
   - Değiştirilmiş bir sürüm **"ZalithLauncher" adını veya "ZL" kısaltmasını, ya da kullanıcıları şaşırtabilecek yakın bir adı kullanamaz**.
   - Her değiştirilmiş sürüm **açılış ekranında veya ana ekranda, "resmi olmayan değiştirilmiş sürüm" olduğunu açık bir şekilde göstermelidir**.
   - Uygulama adı [gradle.properties](./ZalithLauncher/gradle.properties) dosyasından değiştirilebilir.
2. Programın gösterdiği telif hakkı bildirimlerini kaldıramazsın. (GPLv3, 7(b))

Secco Launcher bu şartlara uyar: kendi adı ve kimliği vardır, resmi olmayan sürüm uyarısını ana ekranda ve krediler penceresinde gösterir ve Zalith Launcher 2'nin telif hakkı bildirimlerini korur.

## 📚 Üçüncü taraf kütüphaneler

| Kütüphane | Telif hakkı | Lisans | Resmi bağlantı |
|---|---|---|---|
| androidx-appcompat | Copyright © The Android Open Source Project | Apache 2.0 | [Bağlantı↗](https://developer.android.com/jetpack/androidx/releases/appcompat) |
| androidx-constraintlayout-compose | Copyright © The Android Open Source Project | Apache 2.0 | [Bağlantı↗](https://developer.android.com/develop/ui/compose/layouts/constraintlayout) |
| androidx-webkit | Copyright © The Android Open Source Project | Apache 2.0 | [Bağlantı↗](https://developer.android.com/jetpack/androidx/releases/webkit) |
| ANGLE | Copyright 2018 The ANGLE Project Authors | BSD 3-Clause License | [Bağlantı↗](http://angleproject.org/) |
| Apache Commons Codec | - | Apache 2.0 | [Bağlantı↗](https://commons.apache.org/proper/commons-codec) |
| Apache Commons Compress | - | Apache 2.0 | [Bağlantı↗](https://commons.apache.org/proper/commons-compress) |
| Apache Commons IO | - | Apache 2.0 | [Bağlantı↗](https://commons.apache.org/proper/commons-io) |
| ByteHook | Copyright © 2020-2024 ByteDance, Inc. | MIT License | [Bağlantı↗](https://github.com/bytedance/bhook) |
| BuildKeys | Copyright © 2026 MovTery | Apache 2.0 | [Bağlantı↗](https://github.com/MovTery/BuildKeys) |
| Coil Compose | Copyright © 2025 Coil Contributors | Apache 2.0 | [Bağlantı↗](https://github.com/coil-kt/coil) |
| Coil Gifs | Copyright © 2025 Coil Contributors | Apache 2.0 | [Bağlantı↗](https://github.com/coil-kt/coil) |
| Coil SVG | Copyright © 2025 Coil Contributors | Apache 2.0 | [Bağlantı↗](https://github.com/coil-kt/coil) |
| Fishnet | Copyright © 2025 Kyant | Apache 2.0 | [Bağlantı↗](https://github.com/Kyant0/Fishnet) |
| gl4es_extra_extra | Copyright © 2016-2018 Sebastien Chevalier; Copyright (c) 2013-2016 Ryan Hileman | MIT License | [Bağlantı↗](https://github.com/PojavLauncherTeam/gl4es_extra_extra) |
| Gson | Copyright © 2008 Google Inc. | Apache 2.0 | [Bağlantı↗](https://github.com/google/gson) |
| kotlinx.coroutines | Copyright © 2000-2020 JetBrains s.r.o. | Apache 2.0 | [Bağlantı↗](https://github.com/Kotlin/kotlinx.coroutines) |
| ktor-client-content-negotiation | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Bağlantı↗](https://ktor.io) |
| ktor-client-core | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Bağlantı↗](https://ktor.io) |
| ktor-client-okhttp | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Bağlantı↗](https://ktor.io) |
| ktor-http | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Bağlantı↗](https://ktor.io) |
| ktor-serialization-kotlinx-json | Copyright © 2000-2023 JetBrains s.r.o. | Apache 2.0 | [Bağlantı↗](https://ktor.io) |
| LWJGL - Lightweight Java Game Library | Copyright © 2012-present Lightweight Java Game Library All rights reserved. | BSD 3-Clause License | [Bağlantı↗](https://github.com/LWJGL/lwjgl3) |
| material-color-utilities | Copyright 2021 Google LLC | Apache 2.0 | [Bağlantı↗](https://github.com/material-foundation/material-color-utilities) |
| Maven Artifact | Copyright © The Apache Software Foundation | Apache 2.0 | [Bağlantı↗](https://github.com/apache/maven/tree/maven-3.9.9/maven-artifact) |
| Media3 | Copyright © The Android Open Source Project | Apache 2.0 | [Bağlantı↗](https://developer.android.com/jetpack/androidx/releases/media3) |
| Mesa | Copyright © The Mesa Authors | MIT License | [Bağlantı↗](https://mesa3d.org/) |
| MobileGlues | Copyright © 2025-2026 MobileGL-Dev | LGPL-2.1 License | [Bağlantı↗](https://github.com/MobileGL-Dev/MobileGlues) |
| MMKV | Copyright © 2018 THL A29 Limited, a Tencent company. | BSD 3-Clause License | [Bağlantı↗](https://github.com/Tencent/MMKV) |
| Navigation 3 | Copyright © The Android Open Source Project | Apache 2.0 | [Bağlantı↗](https://developer.android.com/jetpack/androidx/releases/navigation3) |
| NG-GL4ES | Copyright © 2016-2018 Sebastien Chevalier; Copyright © 2013-2016 Ryan Hileman; Copyright (c) 2025-2026 BZLZHH | MIT License | [Bağlantı↗](https://github.com/BZLZHH/NG-GL4ES) |
| OkHttp | Copyright © 2019 Square, Inc. | Apache 2.0 | [Bağlantı↗](https://github.com/square/okhttp) |
| Okio | Copyright © 2013 Square, Inc. | Apache 2.0 | [Bağlantı↗](https://square.github.io/okio/) |
| OpenNBT | Copyright © 2013-2021 Steveice10. | MIT License | [Bağlantı↗](https://github.com/GeyserMC/OpenNBT) |
| Process Phoenix | Copyright © 2015 Jake Wharton | Apache 2.0 | [Bağlantı↗](https://github.com/JakeWharton/ProcessPhoenix) |
| proxy-client-android | - | LGPL-3.0 License | [Bağlantı↗](https://github.com/TouchController/TouchController) |
| Reorderable | Copyright © 2023 Calvin Liang | Apache 2.0 | [Bağlantı↗](https://github.com/Calvin-LL/Reorderable) |
| sdl2-compat | Copyright (C) 2026 Sam Lantinga <slouken@libsdl.org> | Zlib License | [Bağlantı↗](https://github.com/libsdl-org/sdl2-compat) |
| SDL3 | Copyright (C) 1997-2026 Sam Lantinga <slouken@libsdl.org> | Zlib License | [Bağlantı↗](https://github.com/libsdl-org/SDL) |
| SimpleFPEWrapper | Copyright © 2026 MobileGL-Dev | LGPL-3.0 License | [Bağlantı↗](https://github.com/MobileGL-Dev/SimpleFPEWrapper) |
| sora-editor | Copyright (C) 2020-2026 Rosemoe | LGPL-2.1 License | [Bağlantı↗](https://github.com/Rosemoe/sora-editor) |
| StringFog | Copyright © 2016-2023, Megatron King | Apache 2.0 | [Bağlantı↗](https://github.com/MegatronKing/StringFog) |
| tm4e (TextMate for Eclipse) | Copyright © Eclipse Foundation | EPL-2.0 License | [Bağlantı↗](https://github.com/eclipse-tm4e/tm4e) |
| XZ for Java | Copyright © The XZ for Java authors and contributors | 0BSD License | [Bağlantı↗](https://tukaani.org/xz/java.html) |
