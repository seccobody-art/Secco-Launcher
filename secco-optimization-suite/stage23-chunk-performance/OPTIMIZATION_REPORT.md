# AŞAMA 23 — Optimizasyon Raporu

## Tek optimizasyon

Bölüm meshing yolunda `ChunkOcclusionDataBuilder.getOpenFaces(int)` her açık kenar
voxel'i için yeni `EnumSet` ve `IntArrayFIFOQueue` ayırıyordu. Bu iki geçici nesne artık
ThreadLocal bir `ChunkOcclusionScratch` içinde iş parçacığı başına tutulup her çağrıdan önce
temizlenerek yeniden kullanılıyor. Başka hiçbir algoritma veya optimizasyon eklenmedi.

## Etkilenen metotlar ve dosyalar

- `net.minecraft.client.render.chunk.ChunkOcclusionDataBuilder.getOpenFaces(int)`:
  - `INVOKE EnumSet.noneOf` → `MixinChunkOcclusionDataBuilder.secco$openFaces`
  - `NEW IntArrayFIFOQueue` → `MixinChunkOcclusionDataBuilder.secco$queue`
  - Her iki handler `ChunkOptimization.isEnabled()` false ise vanilla allocation yapar.
- Ortak:
  - `common/src/main/java/com/secco/suite/core/ChunkOptimization.java` (volatile flag)
  - `common/src/main/java/com/secco/suite/module/ChunkOptimizationModule.java`
    (`chunk`, "Secco Chunk Optimization", varsayılan açık, çakışmalar: `sodium`,
    `embeddium`, `sedium`)
  - `common/src/main/java/com/secco/suite/core/SuiteCore.java` (modül kaydı)
- Sürüm adaptörleri (bağımsız dosyalar):
  - `versions/v1_20_1/.../mixin/client/ChunkOcclusionScratch.java`
  - `versions/v1_21_1/.../mixin/client/ChunkOcclusionScratch.java`
  - `versions/v1_21_11/.../mixin/client/ChunkOcclusionScratch.java`
  - `versions/v1_20_1/.../mixin/client/MixinChunkOcclusionDataBuilder.java`
  - `versions/v1_21_1/.../mixin/client/MixinChunkOcclusionDataBuilder.java`
  - `versions/v1_21_11/.../mixin/client/MixinChunkOcclusionDataBuilder.java`
  - Üç `secco-suite.client.mixins.json` dosyasına `MixinChunkOcclusionDataBuilder` eklendi.
  - 1.21.11 `SeccoSuiteClient` başlangıç logu: `chunk mixin check: ChunkOcclusionDataBuilder=APPLIED|MISSING`.
- Testler:
  - `common/src/test/java/com/secco/suite/module/ChunkOptimizationModuleTest.java`
    (aç/kapa, sodium/embeddium/sedium çakışma kapısı)
  - `versions/v1_21_11/src/test/java/com/secco/suite/adapter/V1_21_11AdapterTest.java`
    (mixin config ve iki redirect hedefi)

## Vanilla davranışının korunması

- BFS mantığı, `closed` BitSet, `offset`, `addEdgeFaces`, `build()` eşikleri (256/0) ve
  `ChunkOcclusionData` görünürlük matrisi değişmedi.
- `getOpenFaces` döndürdüğü set `build()` içinde aynı çağrı zincirinde
  `addOpenEdgeFaces(Set)`'e verilir; bu metot seti saklamaz, bit matrisine kopyalar.
  Sonraki `getOpenFaces` çağrısı seti temizlemeden önce önceki tüketici bitmiştir.
- Chunk verisi okunur, değiştirilmez; chunk güncelleme sırası ve render sonucu aynıdır.
- Eşdeğerlik testi: 131 vaka (11 şekil + 96 rastgele maske + 24 sıralı yeniden kullanım),
  tüm 6×6 görünürlük matrisleri vanilla ile birebir aynı (JVM).

## Thread safety, bellek, invalidation

- Her scratch `ThreadLocal<Scratch>` içinde; worker thread'ler arasında paylaşılan durum yok.
- Her kullanımdan önce `EnumSet.clear()` ve `IntArrayFIFOQueue.clear()` yapılır; önceki
  bölümden durum taşınmaz.
- Bellek sınırı: BFS en fazla 4096 voxel gezdiği için kuyruk kapasitesi en fazla 4096 int
  (≈16 KB) seviyesinde kalır; `EnumSet` sabit küçük. ThreadLocal yalnız ilk kullanımda
  bir kez ayrılır, sonra sıfır allocation'dır. Render worker sayısı vanilla ile sınırlıdır.
- Cache invalidation gerekmez: kalıcı veri cache'i yoktur; scratch her çağrıda temizlenir.
- Kapatma: `module.chunk.enabled=false` (config) veya modül komutu; kapalıyken handler'lar
  vanilla allocation'larını çağırır.

## Riskler ve sınırlar

- Aynı `getOpenFaces` çağrısındaki iki noktayı başka bir mod da redirect ederse Mixin
  çakışması olabilir. Sodium/Embeddium/Sedium zaten çakışma olarak işaretlenir ve modül
  devre dışı kalır; diğer modlar için modül kapatılabilir.
- Ölçüm yalnız masaüstü JVM mikrobenchmark'ıdır; Android FPS/frametime kanıtı değildir.
- Secco Renderer, Sedium, Sodium dosyalarına ve mevcut Particle Optimization algoritmasına
  dokunulmadı.
