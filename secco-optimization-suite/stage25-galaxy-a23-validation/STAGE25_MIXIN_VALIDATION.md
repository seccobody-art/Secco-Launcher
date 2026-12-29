# AŞAMA 25 — Mixin Doğrulaması (Minecraft 1.21.11)

Test edilen JAR: `stage24-android-performance-test/jars/secco-suite-mc1.21.11-0.1.0.jar`  
SHA256: `d3f627a810598736eb803fd1d359a004230347b66125f397916202cd0362c2c2`  
İstemci Mixin config: `secco-suite.client.mixins.json` (`required=true`, `compatibilityLevel=JAVA_21`, `injectors.defaultRequire=0`).

> Bu rapordaki PASS sonuçları yalnız statik bytecode, JAR içeriği ve JVM unit test kanıtıdır. **Gerçek 1.21.11 istemcisinde Mixin runtime doğrulaması NOT TESTED'dir.** Dedicated sunucu testi istemci Mixin kanıtı sayılmadı.

## 1. Soru-cevap özeti

| Soru | Statik / JVM kanıt | Cihaz / istemci runtime | Genel durum |
|---|---|---|---|
| Stage 23 Mixin gerçekten uygulanıyor mu? | `MixinChunkOcclusionDataBuilder` client config'te listeli; JAR'da `class_852` / `method_3687` hedefleri var; `V1_21_11AdapterTest.chunkOcclusionMixinRedirectsBothScratchAllocations` PASS | `chunk mixin check: ChunkOcclusionDataBuilder=APPLIED` logu cihazda yok | **NOT TESTED (runtime)** |
| Stage 24 Mixin gerçekten uygulanıyor mu? | `MixinSectionBuilder` client config'te listeli; JAR'da `class_9810` / `method_60904`, `HEAD`/`RETURN` var; `sectionBuilderMeasurementMixinInjectsBuildHeadAndReturn` PASS | `chunk measurement mixin check: SectionBuilder=APPLIED` logu cihazda yok | **NOT TESTED (runtime)** |
| Mixin hedefleri doğru mu? | `class_852.method_3687` iki redirect; `class_9810.method_60904` HEAD/RETURN; `allInjectedTargetMethodsExistIn12111` PASS; adapter testleri 8/8 PASS | 1.21.11 istemci sınıf yüklemesi ve hedef çözümlemesi çalıştırılmadı | **PASS (statik) / NOT TESTED (runtime)** |
| Benchmark oturumu kapalıyken ölçüm kancası gereksiz işlem yapıyor mu? | `begin()` ve `end()` bytecode'u: recorder `null` ise hemen `return`; ThreadLocal, `nanoTime`, kilit veya allocation yok. Rebuild başına iki volatile okuma var. | Cihazda ölçülmedi | **PASS (statik/JVM)** |
| Benchmark açıkken rebuild süreleri doğru kaydediliyor mu? | `BenchmarkRecorderTest.chunkRebuildTimingRecordsOnlyWhileSessionIsAttached` PASS; rapor JSON'unda `session.chunk_rebuild` alanı üretiliyor | Cihazda `chunk_rebuild.count>0` ve süre kaydı görülmedi | **PASS (JVM) / NOT TESTED (cihaz)** |
| Mixin çakışması veya runtime hatası var mı? | Suite istemci Mixin'leri farklı hedeflere sahip: ParticleManager, SoundManager, ChunkOcclusionDataBuilder, SectionBuilder. Profillerde Sodium/Embeddium/Sedium yok; chunk modülü bu modlarla çakışmada kapanıyor. | İstemci logu, çakışma raporu veya crash kaydı yok | **NOT TESTED** |

## 2. Stage 23 Mixin (Chunk Occlusion) — ayrıntı

- Sınıf: `net.minecraft.class_852` (`ChunkOcclusionDataBuilder`)
- Metot: `method_3687` (`getOpenFaces`)
- Hook 1: `@Redirect` `INVOKE java/util/EnumSet.noneOf`
- Hook 2: `@Redirect` `NEW it/unimi/dsi/fastutil/ints/IntArrayFIFOQueue`
- Davranış: `ChunkOptimization.isEnabled()` false iken vanilla `EnumSet.noneOf` / `new IntArrayFIFOQueue()` döner; true iken `ChunkOcclusionScratch` kullanılır.
- Statik doğrulama: **PASS**. Runtime istemci doğrulaması: **NOT TESTED**.

## 3. Stage 24 Mixin (ölçüm kancası) — ayrıntı

- Sınıf: `net.minecraft.class_9810` (`SectionBuilder`)
- Metot: `method_60904` (`build`)
- Injection: `@Inject` `HEAD` → `ChunkRebuildTiming.begin()`, `RETURN` → `ChunkRebuildTiming.end()`.
- Kapanış kontrolü: benchmark oturumu kapalıyken `ChunkRebuildTiming.recorder` null'dır. `begin()` ve `end()` yalnız iki volatile okuma yapar; ThreadLocal'a erişmez, zaman ölçmez, allocation yapmaz, kilit almaz. Bu maliyet sıfır değil, ancak sabit ve iki profilde aynıdır.
- Açıkken: thread başına `long[2]` slot, `System.nanoTime()` farkı; `BenchmarkRecorder.recordChunkRebuild(durationNs)` kilit altında total sayı, ortalama, maksimum ve ring buffer'dan P50/P95/P99 üretir.
- Sınırlama: 2048 örnek kapasitesi. Toplam sayı tüm oturumu kapsar; P95/P99 son 2048 örneğe aittir. 2048'den fazla rebuild olan uzun koşularda bu durum rapora not edilmelidir.
- İstisna durumu: `build` istisnayla çıkarsa `RETURN` injection çalışmaz ve o rebuild kaydedilmez. Normal çalışmada beklenen durum değildir.
- Statik/JVM doğrulama: **PASS**. Gerçek istemci telemetrisi: **NOT TESTED**.

## 4. İstemci kontrol logları ve kabul kapısı

1.21.11 istemcisinde ilk dünyaya girişte `SeccoSuiteClient.logClientMixinCheck()` şu iki satırı yazar:

- `chunk mixin check: ChunkOcclusionDataBuilder=APPLIED|MISSING`
- `chunk measurement mixin check: SectionBuilder=APPLIED|MISSING`

`MISSING` satırı, hedef metot bulunamazsa veya injection uygulanmazsa oluşur. `export_results.py` geçerli satır için her iki satırın `APPLIED` olmasını ve istemci entrypoint/Render thread logunu zorunlu tutar. Bu kontrol **cihazda henüz çalıştırılmadı**; bu yüzden Mixin runtime ve çakışma durumu **NOT TESTED** kalır.

Dedicated sunucu smoke logunda bu istemci satırları yoktur (0 eşleşme); sunucu istemci sınıflarını yüklemez. Bu nedenle dedicated sunucu sonucu istemci Mixin kanıtı olarak kullanılmadı.

## 5. Karar

| Kontrol | Durum |
|---|---|
| Stage 23 Mixin hedefi ve redirectleri (statik) | **PASS** |
| Stage 24 Mixin hedefi ve injection noktaları (statik) | **PASS** |
| Benchmark kapalı kanca maliyeti (statik/JVM) | **PASS** |
| Benchmark açık rebuild kaydı (JVM) | **PASS** |
| İstemci Mixin uygulanması (runtime, Android) | **NOT TESTED** |
| Mixin çakışması / runtime hatası (Android) | **NOT TESTED** |
