# AŞAMA 23 — Teknik Analiz Raporu (1.21.11 Yarn)

Kaynaklar: Minecraft 1.21.11 Yarn build.6 decompile (`ChunkBuilder`, `BuiltChunk`,
`ChunkRenderTaskScheduler`, `SectionBuilder`, `ChunkRendererRegionBuilder`,
`ChunkRenderData`, `ChunkRendererRegion`, `RenderedChunk`, `BuiltChunkStorage`,
`ChunkRenderingDataPreparer`, `WorldRenderer`, `WorldChunk`, `ChunkSection`,
`PalettedContainer`, `ChunkOcclusionDataBuilder`, `ChunkOcclusionData`).

## Gerçek çağrı yolu

1. `WorldRenderer.setupTerrain` → `ChunkRenderingDataPreparer.collectChunks` ile görünür
   chunk'lar toplanır; `BuiltChunk.scheduleRebuild` görevleri `ChunkRenderTaskScheduler`
   kuyruğuna girer.
2. Render worker thread `SectionBuilder.build(RenderedChunk, ...)` çalıştırır:
   - `RenderedChunk.getSection` / `WorldChunk` bölüm verisini okur (chunk verisi burada
     değiştirilmez).
   - Her bölüm için `ChunkRendererRegionBuilder.create` bölgesel görünüm oluşturur.
   - `ChunkOcclusionDataBuilder` oluşturulur, katı voxel'ler `markClosed(BlockPos)` ile
     işaretlenir ve `build()` çağrılır.
3. `ChunkOcclusionDataBuilder.build()` 1352 kenar noktasını tarar; açık kalan her nokta
   için `getOpenFaces(int)` çağrılır. `getOpenFaces` her çağrıda BFS için yeni bir
   `EnumSet<Direction>` ve yeni bir `IntArrayFIFOQueue` oluşturur.
4. `SectionBuilder` sonucu `ChunkRenderData`/vertex buffer'lara yazar; upload pipeline'ı
   render thread'de `BuiltChunk.upload` ile GL buffer'a gönderir.

## Ölçülebilir maliyetler (JVM harness, 1.21.11 gerçek sınıfı)

`getOpenFaces` bir bölümde bileşen sayısına göre 0–676 kez çağrılır. Boş/az bileşenli
şekillerde allocation düşük, çok bileşenli (checkerboard, mağara, seyrek yüzey) şekillerde
her BFS kuyruğu büyür ve bölüm başına onlarca KB çöp üretir:

| Aday | Çağrı yolu / maliyet | Karar |
|---|---|---|
| `ChunkOcclusionDataBuilder.getOpenFaces` geçici `EnumSet` + `IntArrayFIFOQueue` | Bölüm başına 1–676 BFS; JVM'de checkerboard'da 85 KB, random %70'te 25 KB allocation | **SEÇİLDİ**: vanilla çıktı birebir korunur, allocation belirgin düşer, thread-local ve sınırlı |
| `RenderedChunk` palette kopyaları (bölüm başına ~27 `PalettedContainer.copy()`) | En büyük allocation ama render verisini önbelleğe almak invalidation riski taşır; Sodium bu yolu atlar | Reddedildi: cross-frame cache bayat render riski |
| `ChunkRendererRegionBuilder` lambda capture | Küçük allocation, etkisi ölçüm gürültüsünde | Reddedildi: düşük etki |
| `ChunkRenderingDataPreparer` ray `Vector3d` allocation | Culling mantığına dokunma riski yüksek | Reddedildi: güvenlik |
| `BlockState` → model/layer cache | Bootstrap/version hook karmaşıklığı, JVM'de doğrulanamadı | Reddedildi |
| `MatrixStack` | 1.21.11'de girişler zaten yeniden kullanılıyor | Reddedildi: optimizasyon yok |
| Sadece profiler eklemek | Kullanıcı kuralı gereği optimizasyon sayılmaz | Reddedildi |

## Seçilen darboğaz

`ChunkOcclusionDataBuilder.getOpenFaces(int)` içindeki iki allocation:

- `EnumSet.noneOf(Direction.class)` → `ChunkOcclusionScratch.faces()` (ThreadLocal, clear + reuse)
- `new IntArrayFIFOQueue()` → `ChunkOcclusionScratch.queue()` (ThreadLocal, clear + reuse)

BFS'nin `closed` BitSet'i, komşuluk yönleri, `addEdgeFaces`, `offset` ve sonuç
`ChunkOcclusionData` matrisi vanilla ile aynı kalır. Modül kapalıyken Mixin handler'ları
vanilla allocation'larını aynen yapar.
