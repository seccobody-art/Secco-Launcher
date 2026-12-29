# AŞAMA 24 — Mixin Raporu (Ölçüm Kancası)

Stage 24'te oyun koduna eklenen tek Mixin **ölçüm amaçlıdır**: chunk rebuild süresini
benchmark raporuna ekler. Render sonucunu, chunk verisini, güncelleme sırasını veya
optimizasyon davranışını değiştirmez.

| Sürüm | Mixin | Hedef sınıf (intermediary) | Hedef metot | Noktalar | Amaç |
|---|---|---|---|---|---|
| 1.21.11 | `versions/v1_21_11/.../mixin/client/MixinSectionBuilder` | `net.minecraft.class_9810` (`SectionBuilder`) | `method_60904` (`build`) | `HEAD`, `RETURN` | `ChunkRebuildTiming.begin/end` |

- `SectionBuilder` tek örnek olarak birden çok render worker thread'inde çağrılabildiği için
  başlangıç zamanı `ChunkRebuildTiming` içindeki `ThreadLocal<long[]>` alanında tutulur;
  paylaşılan mutable durum yoktur.
- Benchmark oturumu aktif değilken `begin()` tek volatile okuma yapar ve döner; `end()`
  da kayıt yapmaz. `/seccobench start` sonrası her başarılı `SectionBuilder.build` süresi
  `BenchmarkRecorder.recordChunkRebuild` ile 2048'lik ring buffer'a yazılır ve rapora
  `session.chunk_rebuild` olarak eklenir.
- `secco-suite.client.mixins.json` içine `MixinSectionBuilder` eklendi.
- `SeccoSuiteClient` başlangıç logu:
  `[SeccoSuite] chunk measurement mixin check: SectionBuilder=APPLIED|MISSING`.
- Stage 23 `MixinChunkOcclusionDataBuilder` ve `ChunkOcclusionScratch` değişmedi;
  1.20.1 ve 1.21.1 adaptörlerinde yeni Mixin yoktur (Stage 24 hedefi 1.21.11 Android).

## Doğrulama

- `V1_21_11AdapterTest.sectionBuilderMeasurementMixinInjectsBuildHeadAndReturn`: mixin
  hedefi `SectionBuilder`, hedef metodu `build(ChunkSectionPos, ChunkRendererRegion,
  VertexSorter, BlockBufferAllocatorStorage)`, iki `@Inject` (`HEAD`, `RETURN`) → **PASS**.
- `V1_21_11AdapterTest.mixinConfigsUseJava21AndListAllAdapters`: `MixinSectionBuilder`
  client config listesinde → **PASS**.
- Yeni 1.21.11 JAR içinde remap edilmiş hedef `class_9810`, metot `method_60904`, `HEAD`
  ve `RETURN` stringleri doğrulandı (`results/mixin_bytecode_check.txt`).
- `BenchmarkRecorderTest`: chunk rebuild istatistikleri (count/avg/p95/max), oturum
  başlamadan kayıt yapılmaması ve oturum bitince detach → **PASS**.
- Android istemci runtime uygulanması: **NOT TESTED** (cihaz yok). Dedicated sunucu
  istemci mixinini yüklemez; sunucu testi bu kanıtı vermez.
- Secco Renderer, Sedium, Sodium dosyalarına ve Particle Optimization'a dokunulmadı.
