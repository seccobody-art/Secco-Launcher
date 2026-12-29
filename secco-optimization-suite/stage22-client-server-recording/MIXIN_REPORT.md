# Stage 22 - Mixin Verification Report

Stage 22, Mixin callback gövdelerini değiştirdi: zamanlama kancaları artık
`ProfilerHooks.begin/end` çağırır. Mixin hedefleri, `@Inject`/`@Redirect` annotasyonları,
injection noktaları ve mixin config dosyaları değişmedi.

## Değişen Mixin dosyaları (5 × 3 sürüm = 15)

| Mixin | Değişen callback'ler |
|---|---|
| `MixinServerWorld` | `secco$worldTickStart/End`, `secco$entityTickStart/End`, `secco$chunkTickStart/End` |
| `MixinWorld` | `secco$blockEntityTickStart/End` |
| `MixinPathNodeNavigator` | `secco$pathStart/End` |
| `MixinParticleManager` (client) | yalnız `secco$particleTickStart/End`; redirect'ler, scratch-list, reentrancy ve exception guard'ları aynı |
| `MixinSoundManager` (client) | `secco$soundTickStart/End` |

Sürümler: `versions/v1_20_1`, `versions/v1_21_1`, `versions/v1_21_11`.

## Doğrulama

| Kontrol | Durum | Not |
|---|---|---|
| Mixin config dosyaları (`secco-suite.mixins.json`, `secco-suite.client.mixins.json`) değişmedi | **PASS (statik)** | İçerik ve mixin listeleri aynı |
| Mixin sınıflarında `ThreadLocal` kalmadı | **PASS (bytecode)** | 1.21.11 JAR'ı içindeki 5 Mixin `javap -p -c` çıktısında `ThreadLocal` referansı 0 |
| `ProfilerHooks.begin/end` çağrıları bytecode'da var | **PASS (bytecode)** | MixinWorld 1+1, MixinServerWorld 3+3, MixinPathNodeNavigator 1+1, MixinSoundManager 1+1, MixinParticleManager 1+1 (`invokestatic`) |
| `ProfilerHooks` ve `SubsystemProfiler` üç JAR'da var | **PASS (JAR içeriği)** | `jars/` üç sürüm |
| 1.20.1 / 1.21.1 / 1.21.11 derleme | **PASS** | Gradle build |
| 1.21.11 adaptör testleri | **PASS** | `:versions:v1_21_11:test` 6/6 |
| 1.21.11 dedicated sunucu runtime | **PASS (mod yükleme + benchmark, tek koşu)** | `latest.log` içinde Mixin subsystem başlatıldı, mod 8 modülle başladı, `seccobench` çalıştı, `Done`/`Stopping`, Mixin/Exception hatası yok. `defaultRequire=0` olduğu için bu log tek başına her injection'ın uygulandığını kanıtlamaz; bytecode kontrolü ve önceki Stage 19/20 sunucu davranışı ile birlikte değerlendirilir. |
| Android istemci Mixin uygulanması (runtime) | **NOT TESTED** | Cihaz yok. Cihazda beklenen log: `[SeccoSuite] client mixin check: ParticleManager=APPLIED SoundManager=APPLIED` (`stage20-android-client-validation/verify_client_log.py --mode on`) |
| Client Mixin runtime (ParticleManager/SoundManager) | **NOT TESTED** | Cihaz yok |

Not: `MixinParticleManager`'daki particle optimizasyon algoritması (scratch list reuse,
redirect'ler, exception/reentrancy guard'ları) değiştirilmedi. Particle Optimization
algoritması sınırı korunmuştur.
