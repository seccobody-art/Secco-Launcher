# Stage 22 - Client, Integrated Server & Recording Performance

Hedef cihaz: Samsung Galaxy A23 4G (Snapdragon 680, Adreno 610, 4 GB RAM, Android 14),
Minecraft 1.21.11 Fabric, tek oyunculu dünya + ekran kaydı (YouTube/Shorts).

Bu aşamada **tek bir gerçek optimizasyon** eklendi: Mixin zamanlama kancalarının
(`ProfilerHooks`) hızlı yolu. Profiling kapalıyken (varsayılan) her entity/chunk/particle/
sound/pathfinding kancası artık ThreadLocal'a dokunmuyor ve bellek ayırmıyor. Öncesinde
her kanca çifti `ThreadLocal.get()` + `remove()` yüzünden JVM harness'te 32 bayt ayırıyor
ve 53-96 ns harcıyordu. Sonrasında 0 bayt ve 3-4 ns.

## Durum

| Alan | Durum | Kanıt |
|---|---|---|
| Optimizasyon kaynak kodu | **PASS** | `common/.../profile/ProfilerHooks.java`, `SubsystemProfiler.java`, 15 Mixin callback gövdesi |
| Unit testler (JVM) | **PASS** | `:common:test` 48/48 (6 yeni `ProfilerHooksTest`) |
| 1.21.11 adaptör test + derleme | **PASS** | `:versions:v1_21_11:test` 6/6, `build` |
| 1.20.1 / 1.21.1 JAR derleme | **PASS** | `:versions:v1_20_1:build`, `:versions:v1_21_1:build` |
| Öncesi/sonrası JVM harness | **PASS (yalnız JVM)** | `results/profiler_hook_before_after_raw.txt` |
| Mixin bytecode + config statik kontrol | **PASS** | `MIXIN_REPORT.md` (ThreadLocal 0 referans, `ProfilerHooks.begin/end` var) |
| 1.21.11 dedicated sunucu (Suite ON/OFF/Vanilla, 1 koşu) | **PASS (açılış/kapanış + benchmark)** | `results/server_*` |
| Android istemci FPS / frametime | **NOT TESTED** | Cihaz, `adb`, emulator, `/dev/kvm` yok |
| Tek oyunculu dünya, kayıt KAPALI | **NOT TESTED** | Cihaz yok |
| Tek oyunculu dünya, kayıt AÇIK | **NOT TESTED** | Cihaz yok |
| Sunucu senaryosu, kayıt KAPALI | **Kısmi PASS (Linux dedicated), Android NOT TESTED** | Tek koşu, boş dünya |
| Sunucu senaryosu, kayıt AÇIK | **NOT TESTED** | Cihaz/ekran kaydı yok |
| İstemci Mixin runtime doğrulaması | **NOT TESTED** | Cihaz yok (dedicated sunucu istemci testi değildir) |
| Ekran kaydı algılama | **YOK (güvenilir değil)** | Kayıt AÇIK/KAPALI elle ayrılır |

JVM harness sonucu Suite'in enjekte ettiği kanca maliyetidir; **FPS kazancı değildir** ve
Android kanıtı değildir.

## Sınırlar

- Secco Renderer, Sedium, Sodium dosyalarına dokunulmadı.
- Mevcut Particle Optimization algoritması değiştirilmedi (MixinParticleManager'da yalnız
  zamanlama callback gövdeleri değişti; redirect/scratch mantığı aynı).
- 1.20.1 ve 1.21.1 desteği korundu; üç sürüm ayrı derlendi.
- Oyun davranışı, tick sırası/değerleri, entity AI, hareket, çarpışma, pathfinding sonucu,
  redstone ve dünya verisi değişmedi.

## Dosyalar

- `ANALYSIS_REPORT.md`: AŞAMA 1 ve 2 darboğaz analizi, kayıt düşüşü kaynak ayrımı, bellek/kill ayrımı
- `OPTIMIZATION_REPORT.md`: seçilen darboğaz, kod, etkilenen metotlar, öncesi/sonrası, riskler
- `PERFORMANCE_REPORT.md`: 4 senaryo, cihaz protokolü, dedicated sunucu sonuçları, NOT TESTED durumları
- `MIXIN_REPORT.md`: Mixin değişiklik listesi ve doğrulama
- `validation_report.json`: makine okunur özet
- `bench/ProfilerHookBenchmark.java` ve `bench/after-classes/`: JVM harness
- `jars/`: 1.20.1, 1.21.1, 1.21.11 JAR dosyaları
- `results/`: harness ve dedicated sunucu log/raporları
- `results_client_rec_off.csv`, `results_client_rec_on.csv`, `results_server_rec_off.csv`,
  `results_server_rec_on.csv`, `results-template.csv`: cihaz ölçüm şablonları (şu an boş)
- `analyze_performance.py`: CSV kontrolü ve medyan karşılaştırması
