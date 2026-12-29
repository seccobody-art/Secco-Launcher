# Stage 22 - Optimization Report

## 1. Seçilen darboğaz

Suite'in oyun hot path'ine enjekte ettiği Mixin zamanlama kancalarının profiling kapalıyken
(varsayılan) yaptığı gereksiz iş:

- Önceki her kanca çifti (HEAD + RETURN): RETURN'de koşulsuz `ThreadLocal.get()`, null
  kontrolü, `isEnabled()` okuması ve `ThreadLocal.remove()`.
- `ThreadLocal<Long>` için değer yokken `get()` `initialValue()` çağırıp girdi oluşturuyor,
  hemen ardından `remove()` siliyor. JVM harness ölçümü: **profiling kapalıyken kanca çifti
  başına 32 bayt tahsis** ve 53-96 ns.
- Profiling açıkken ayrıca her entity/chunk tick'inde `Long` boxing (toplam 56 bayt/çift).

Bu kancalar `ServerWorld.tickEntity` (her entity, her tick), `ServerWorld.tickChunk`,
`World.tickBlockEntities`, `PathNodeNavigator.findPathToAny`, `ParticleManager.tick` ve
`SoundManager.tick` üzerinde çalışır. Yani tek oyunculu dünyada hem entegre sunucu tick
yolunda hem istemci tick yolunda tekrar eden sürekli çöp üretimi vardı.

Neden bu darboğaz seçildi:

- Aşama 1'deki üç alanı da (istemci + entegre sunucu + bellek) doğrudan etkiler.
- Öncelik #1 "gereksiz allocation azaltma" ve #2 "gereksiz hesaplamaları önleme" ile
  örtüşür.
- Ölçümle kanıtlanabilir: ayırma ve süre öncesi/sonrası aynı harness'te ölçülür.
- Vanilya davranışına, tick sırasına, entity AI/redstone/dünya verisine dokunmaz.
- Tek ve bağımsız bir değişikliktir; başka optimizasyonla karıştırılmaz.

Değiştirilmeyen adaylar (kaynağı belirsizleştirmemek için): Stage 21 dispatch önbelleği,
`WorldOptimizationModule` chunk dedup taraması (~400 ns/chunk load), benchmark'ın 5 saniyelik
snapshot'ı (oyun thread'inde `MemorySampler`), particle scratch-listesi, vanilya render/chunk
yolları.

## 2. Yapılan değişiklik

Dosyalar:

- **Yeni** `common/src/main/java/com/secco/suite/profile/ProfilerHooks.java`:
  - `begin(Subsystem)` / `end(Subsystem)`.
  - Profiling kapalıyken tek `volatile` okuma (`SubsystemProfiler.isActive()`) ve dönüş;
    ThreadLocal'a dokunmaz, ayırma yapmaz, `System.nanoTime()` çağırmaz.
  - Profiling açıkken thread başına tek `long[]` (7 alt sistem × 2: başlangıç + başladı
    bayrağı). `Long` boxing yok; ThreadLocal girdisi thread başına bir kez oluşur.
  - İç içe çağrı davranışı eski tek slot ile aynı: iç `end` süreyi kaydeder ve slotu
    temizler, dış `end` başlangıç bulamaz ve kaydetmez.
- **Değişti** `common/src/main/java/com/secco/suite/profile/SubsystemProfiler.java`:
  - `enabled` alanı `static volatile` yapıldı; `isActive()` statik metodu eklendi.
    `isEnabled()` ve `setEnabled(boolean)` aynı bayrağı kullanır (API uyumlu).
- **Değişti** 5 Mixin dosyası × 3 sürüm (15 dosya) yalnız callback gövdeleri:
  - `MixinServerWorld`: `secco$worldTickStart/End`, `secco$entityTickStart/End`,
    `secco$chunkTickStart/End`
  - `MixinWorld`: `secco$blockEntityTickStart/End`
  - `MixinPathNodeNavigator`: `secco$pathStart/End`
  - `MixinParticleManager`: `secco$particleTickStart/End` (redirect'ler ve scratch-list
    algoritması değişmedi)
  - `MixinSoundManager`: `secco$soundTickStart/End`

Her callback gövdesi artık yalnız `ProfilerHooks.begin(Subsystem.X)` /
`ProfilerHooks.end(Subsystem.X)` çağırır. `@Mixin`, `@Inject`, hedef metotlar, injection
noktaları, override'lar ve Mixin config dosyaları değişmedi.

### Etkilenen metotlar (özet)

| Alan | Metotlar |
|---|---|
| `ProfilerHooks` (yeni) | `begin(SubsystemProfiler.Subsystem)`, `end(SubsystemProfiler.Subsystem)` |
| `SubsystemProfiler` | `isActive()` (yeni statik), `isEnabled()`, `setEnabled(boolean)`, `enabled` alanı |
| Mixin callback'leri | yukarıdaki 18 callback (15 dosyada) |

## 3. Güvenlik

- Vanilya davranışı: yalnız zamanlama callback gövdesi değişti; oyun kodu, tick sırası ve
  değerleri, entity AI, hareket, çarpışma, pathfinding sonucu, redstone, dünya verisi ve
  kayıt aynı.
- Thread safety: `SubsystemProfiler.enabled` tek `volatile` bayrak. Başlangıç süreleri
  thread başına `ThreadLocal<long[]>` içinde ayrıdır; iki thread birbirinin slotunu
  ezmez (unit test).
- Devre dışı bırakılabilir: `profiling.enabled=false` (varsayılan) hızlı yoldur; modül
  devre dışı bırakma modülleri etkiler, bu kanca koruması profiling'e bağlıdır.
- Profiling açıkken davranış eski ile aynı ölçümleri üretir; `record()` hâlâ
  `SubsystemProfiler` içindeki kilitli halkayı kullanır.
- Boyut: profiling açıkken thread başına 14 `long` (112 bayt) + tek ThreadLocal girdisi;
  kapalıyken hiç erişilmez.

## 4. Öncesi / sonrası (JVM harness)

Harness: `bench/ProfilerHookBenchmark.java`. "before" eski Mixin callback gövdesinin aynısı
(`ThreadLocal<Long>` get/remove), "after" gerçek `ProfilerHooks.begin/end`. Gerçek Suite
sınıfları `bench/after-classes` üzerinden kullanıldı. JDK 21.0.13.1, Linux amd64, warmup
300.000, ölçüm 1.500.000 kanca çifti × 5 tur, medyan.

**Profiling KAPALI (varsayılan):**

| Kanca (alt sistem) | Önce ns/çift | Sonra ns/çift | Değişim | Önce bayt/çift | Sonra bayt/çift |
|---|---:|---:|---:|---:|---:|
| ENTITY (`tickEntity`) | 89.11 | 2.81 | -96.8% | 32 | 0 |
| BLOCK_ENTITY (`tickBlockEntities`) | 60.60 | 3.40 | -94.4% | 32 | 0 |
| PARTICLE (`ParticleManager.tick`) | 53.80 | 3.16 | -94.1% | 32 | 0 |
| SOUND (`SoundManager.tick`) | 55.31 | 3.97 | -92.8% | 32 | 0 |
| PATHFINDING (`findPathToAny`) | 64.79 | 3.46 | -94.7% | 32 | 0 |
| WORLD (`ServerWorld.tick`) | 59.88 | 3.52 | -94.1% | 32 | 0 |
| CHUNK (`tickChunk`) | 61.76 | 3.40 | -94.5% | 32 | 0 |

**Profiling AÇIK (opsiyonel, ayrı ölçüm):**

| Alt sistem | Önce ns/çift | Sonra ns/çift | Değişim | Önce bayt/çift | Sonra bayt/çift |
|---|---:|---:|---:|---:|---:|
| ENTITY | 137.73 | 94.68 | -31.3% | 56 | 0 |
| BLOCK_ENTITY | 139.64 | 84.07 | -39.8% | 56 | 0 |
| PARTICLE | 136.93 | 84.62 | -38.2% | 56 | 0 |
| SOUND | 140.44 | 85.35 | -39.2% | 56 | 0 |
| PATHFINDING | 147.84 | 83.78 | -43.3% | 56 | 0 |
| WORLD | 151.14 | 86.39 | -42.8% | 56 | 0 |
| CHUNK | 148.81 | 84.49 | -43.2% | 56 | 0 |

Ham çıktı: `results/profiler_hook_before_after_raw.txt`.

Bu sayılar masaüstü JVM'de Suite'in enjekte ettiği kanca işidir. Minecraft FPS'i, Android
ve ekran kaydı sonucu **değildir**. Profiling açıkken kalan ~85 ns büyük kısmı değiştirilmeyen
`SubsystemProfiler.record()` kilidindendir.

## 5. Riskler

- Android istemcide Mixin uygulanması ve FPS/frametime etkisi **NOT TESTED**; JVM kanıtı
  cihaz kanıtı değildir. 1.21.11 dedicated sunucuda Suite ON/OFF/Vanilla açılış-kapanışı
  ve benchmark PASS'tir (tek koşu); bu istemci testi değildir.
- Mixin callback gövdeleri değişti; injection hedefleri/annotasyonları aynı kaldı ve
  derlenen üç JAR'da `ProfilerHooks.begin/end` çağrıları doğrulandı. Android istemci
  runtime Mixin logu (`ParticleManager=APPLIED SoundManager=APPLIED`) cihazda kontrol
  edilmelidir.
- Profiling bir `begin`/`end` arasında kapatılırsa o thread'in bayrağı bir sonraki `begin`
  tarafından ezilene kadar kalır; yanlış ölçüm üretmez. `setEnabled(false)` başka
  thread'lerin ThreadLocal'ına erişemez.
- Profiling açıkken `record()` hâlâ kilitli ve ölçüm maliyeti ekler; FPS koşularında kapalı
  tutulmalıdır.
- Etki büyüklüğü kanca başına ns düzeyindedir; cihaz FPS'inde ölçülebilir fark bekleniyorsa
  kalabalık dünya + kayıt AÇIK senaryoda cihaz ölçümü gerekir. Allocation azalması
  (kanca çifti başına 32 bayt) asıl kazançtır.
- Yeni bir oyun davranışı riski beklenmez; particle algoritması, renderer, Sodium/Sedium ve
  diğer sürüm adaptörleri korunmuştur.

## 6. Doğrulama seviyesi

- Kaynak değişikliği + derleme: **PASS**
- Unit testler (6 yeni): **PASS** (`:common:test` 48/48, `:versions:v1_21_11:test` 6/6)
- JVM harness öncesi/sonrası: **PASS (JVM only)**
- Bytecode/Mixin statik: **PASS**
- 1.21.11 dedicated sunucu açılış/kapanış + benchmark: **PASS (tek koşu, Linux JVM)**
- Android istemci runtime, FPS, kayıt AÇIK/KAPALI: **NOT TESTED**
