# Stage 20 - Android 1.21.11 İstemci Çalışma Zamanı Testi

Bu klasör Minecraft **1.21.11** Android istemci testini hazırlar. Mod kodu yalnızca istemci başlangıcında Mixin doğrulama logu için güncellendi; particle optimizasyon algoritması, Secco Renderer, Sedium ve Sodium dosyaları değiştirilmedi. Yeni optimizasyon eklenmedi.

## Durum özeti

| Alan | Durum | Not |
|---|---|---|
| Profiller, JAR, datapack (disk) | **PASS** | `report_profiles.py` |
| 1.21.11 adaptör derleme ve bytecode testleri | **PASS** | `:versions:v1_21_11:test` 6/6 |
| Datapack 1.21.11 sözdizimi | **PASS (yalnız sunucu)** | Dedicated 1.21.11 sunucuda yüklendi; istemci testi değil |
| Android istemci mod yükleme | **NOT TESTED** | Cihaz yok |
| Particle Mixin uygulanması (gerçek istemci) | **NOT TESTED** | Cihaz yok |
| Particle ON / OFF | **NOT TESTED** | Cihaz yok |
| Emitter oluşturma / silme | **NOT TESTED** | Cihaz yok |
| Exception / reentrancy (istemci runtime) | **NOT TESTED** | Statik inceleme PASS; runtime kanıtı yok |
| Mod çakışması | **NOT TESTED** | Cihaz yok |
| Performans karşılaştırması | **NOT TESTED** | Ölçüm verisi yok |

Bu ortamda `adb` kurulu değil, bağlı Android cihaz yok ve `/dev/kvm` yok. Android SDK içinde emulator/system image yok. Bu yüzden Android cihaz testi yapılmadı. Dedicated sunucu testi istemci testi olarak sayılmadı.

## 1. Kit içeriği

- `jars/`: `secco-suite-mc1.21.11-0.1.0.jar`, `fabric-api-0.141.7+1.21.11.jar`
- `profiles/mc1.21.11/vanilla/`: mod yok, Secco config yok, datapack var
- `profiles/mc1.21.11/particle-off/`: Fabric API + Secco Suite, `module.particle.enabled=false`
- `profiles/mc1.21.11/particle-on/`: Fabric API + Secco Suite, `module.particle.enabled=true`
- `datapacks/secco_test-mc1.21.11.zip`: 1.21.11 particle/emitter sahneleri (pack format 94.1)
- `verify_client_log.py`: istemci logundan mod, Mixin ve modül durumunu doğrular
- `report_profiles.py`: disk profillerini, hashleri ve izolasyonu doğrular
- `analyze_performance.py`: `results/results.csv` verisini kontrol eder ve en az 3 koşu ister
- `collect_android_logs.sh`: `adb` ile log ve cihaz verisi toplar
- `results-template.csv`: ölçüm tablosu
- `SHA256SUMS.txt`, `profile_manifest.sha256`: dosya hashleri
- `CLIENT_MIXIN_REPORT.md`, `PROFILE_REPORT.md`, `PERFORMANCE_REPORT.md`: ayrı raporlar

ON ve OFF profilleri yalnız `module.particle.enabled` değerinde farklıdır. `world`, `smooth`, `memory`, `entity`, `logic` iki profilde de kapalıdır; `diagnostics` ve `benchmark` açıktır.

## 2. Kurulum (cihazda)

1. Launcher'da Minecraft **1.21.11**, Fabric Loader **0.20.1** (en az 0.15.0), Java **21** ve Fabric API **0.141.7+1.21.11** kurulu ayrı bir instance oluştur.
2. Test edilecek profilin içeriğini instance klasörüne kopyala: `mods/`, `config/`, `datapacks/`.
3. Vanilla profili için instance'ta Secco JAR'ı ve `config/secco-suite` klasörü bulunmamalı.
4. `datapacks/secco_test-mc1.21.11.zip` dosyasını test dünyasının `<world>/datapacks/` klasörüne kopyala. Dünyada `/reload` çalıştır; sohbette `[Secco] Test datapack loaded...` görünmeli.
5. `config/secco-suite/safe-mode.properties` varsa sil veya oyun içinde `/seccobench safe-mode reset` çalıştır.
6. Launcher renderer ayarını, çözünürlüğü, GUI scale'i ve grafik ayarlarını değiştirme; mevcut değerleri kaydet.

Test dünyası: Superflat, seed `12345`, cheats açık. Grafik: Fancy, Render Distance 6, Simulation Distance 6, Clouds kapalı, Particles All. Sabit konum: `/tp @s 0 -60 0 0 20`; `/time set 6000`; hava açık; daylight/weather/mob spawn kapalı, zorluk peaceful. Koşu sırasında oyuncu hareket etmemeli.

## 3. İstemci testleri

### A. Mod yükleme ve Mixin doğrulaması

Oyunu aç, `logs/latest.log` dosyasını kaydet. Beklenen satırlar:

- `Loading Minecraft 1.21.11 with Fabric Loader 0.20.1`
- `- secco-suite 0.1.0`
- `[SeccoSuite] Secco Suite core initialized: mc=1.21.11 ... android=true`
- `[SeccoSuite] adapter=mc1.21.11 core initialized`
- `[SeccoSuite] client entrypoint initialized: adapter=mc1.21.11`
- `[SeccoSuite] client mixin check: ParticleManager=APPLIED SoundManager=APPLIED`

Mixin doğrulaması: `SeccoSuiteClient` ilk dünyada bir kez `ParticleManager` ve `SoundManager` sınıflarındaki `secco$` üyelerini yansımayla kontrol eder. Mixin uygulanmamışsa `MISSING` yazar.

Doğrulama komutu:

```bash
python3 verify_client_log.py --mode on --json-out logs/verify_on.json <latest.log>
python3 verify_client_log.py --mode off --json-out logs/verify_off.json <latest.log>
python3 verify_client_log.py --mode conflict --conflict-mod lithium --json-out logs/verify_conflict.json <latest.log>
python3 verify_client_log.py --mode vanilla --json-out logs/verify_vanilla.json <latest.log>
```

Sunucu logu bu kontrolde `FAIL` olur; çünkü istemci entrypoint ve Render thread satırı yoktur.

### B. Particle ON / OFF

- `particle-on`: `/seccobench modules` çıktısında `particle | ENABLED`; logda `Particle optimization module enabled: emitter scratch-list reuse.`
- `particle-off`: `particle | DISABLED_CONFIG`; particle enabled satırı yok.
- Particle görünümü iki profilde aynı olmalı; çökme olmamalı.

### C. Emitter oluşturma ve silme sahneleri

`/scoreboard players set #mode secco_test <0|1|2|3>`:

- `0`: particle üretimi kapalı.
- `1`: her tick 80 flame particle.
- `2`: her 10 tick'te totem kullanımı; `EmitterParticle` 30 tick yaşar ve ölür. Aynı anda yaklaşık 3 emitter; emitter ekleme/tick/silme yolu her tick çalışır.
- `3`: her tick 80 flame + 60 smoke; her 5 tick'te totem emitter. Aynı anda yaklaşık 6 emitter.

Her modda en az 2 dakika gözlem yap. Çökme olmamalı, emitter davranışı vanilla ile aynı görünmeli, `latest.log` ve `logs/secco-suite/secco-suite.log` kaydedilmeli.

### D. Exception ve reentrancy güvenliği

Statik inceleme (`MixinParticleManager`, değiştirilmedi): tüm redirect'ler `try/catch (Throwable)` ile scratch listeyi temizler ve aynı throwable'ı `rethrowUnchecked` ile yeniden fırlatır. `secco$emitterScratchInUse` bayrağı reentrant `tick()` çağrısında dış listeyi paylaşmaz; iç çağrı yeni liste alır. `removeAll` sonrası `finally` bloğu listeyi temizler. Bu davranış **statik PASS**'tir. Gerçek istemci runtime kanıtı için ayrı bir fault-injection testi gerekir; Stage 20'de eklenmedi, cihazda **NOT TESTED**.

### E. Mod çakışması

`particle-on` profiline Lithium, ModernFix veya FerriteCore modlarından birini ekle, oyunu aç. `/seccobench modules` çıktısında `particle | DISABLED_CONFLICT | ... conflicts=[<mod>]` görünmeli. `verify_client_log.py --mode conflict` ile logu doğrula. Test sonrası çakışma modunu kaldır.

## 4. Performans protokolü

Aynı dünya, aynı ayarlar, aynı sahne için üç koşul: **vanilla**, **Suite Particle OFF**, **Suite Particle ON**.

Her koşu: 60 saniye ısınma, `/seccobench start`, 120 saniye sabit oyun, `/seccobench stop`. Her koşul ve sahne için en az **3 tekrar** yap. Koşul sırasını dönüşümlü tut (OFF, ON, OFF, ON...). Koşular arasında en az 2 dakika bekle. Pil seviyesi, sıcaklık, parlaklık ve arka plan uygulamaları sabit olsun.

Ölçülecek alanlar:

| Alan | OFF/ON kaynağı | Vanilla kaynağı |
|---|---|---|
| Ortalama FPS | `session.avg_fps` | Launcher FPS sayacı |
| 1% low FPS | `session.low_1_percent_fps` | Harici FPS aracı |
| P95/P99 frametime | `session.frametime_ms.p95/p99` | Harici araç |
| GC sıklığı | `session.gc.count_delta / duration`, ayrıca `adb logcat -s art` | `adb logcat -s art` |
| Allocations | Secco raporunda yok; Android Studio Memory Profiler/Perfetto (ayrı koşu) | Aynı profiler |
| RAM | `session.memory.rss_kb`, `heap_used_kb`; `dumpsys meminfo` | `dumpsys meminfo` |
| Takılma | `session.hitch.gt50ms`, `gt100ms` | Harici araç |

`report-*.json` dosyaları `<instance>/config/secco-suite/benchmark/` altında oluşur. Sonuçları `results-template.csv` sütunlarıyla `results/results.csv` dosyasına yaz. Sonra:

```bash
python3 analyze_performance.py --csv results/results.csv
```

Betik 3 koşudan az veri veya farklı cihaz/ayar parmak izi görürse `INCONCLUSIVE` yazar. Tek koşuyla performans iddiası yapılmaz. Allocation rate profiler koşusunun FPS ölçümü için kullanılmaması gerekir.

## 5. Log toplama

Instance klasörüne göre:

```bash
./collect_android_logs.sh <instance_path_on_device> results/run1 <launcher_package>
```

Toplananlar: `latest.log`, `secco-suite.log`, benchmark raporları, config, crash-reports, `device-info.txt`, `battery.txt`, `meminfo.txt`, `art-gc.log`.

## 6. Durum kuralları

- **PASS**: Yalnız gerçek Android istemcide gözlenen ve kayıt altına alınan sonuç.
- **FAIL**: Çökme, yanlış modül durumu, eksik Mixin veya hatalı rapor.
- **INCONCLUSIVE**: Veri az, koşullar eşit değil veya ölçüm eksik.
- **NOT TESTED**: Cihazda henüz çalıştırılmadı.

Şu an gerçek Android istemci testlerinin tamamı ve performans karşılaştırması **NOT TESTED**'dır.
