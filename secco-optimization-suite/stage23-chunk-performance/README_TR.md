# AŞAMA 23 — Chunk Performans Optimizasyonu

Minecraft 1.21.11 Yarn kaynaklarında chunk meshing yolunun en güçlü kanıtlı
allocation darboğazı seçildi: `ChunkOcclusionDataBuilder.getOpenFaces(int)` içinde her açık
kenar voxel'i için yeniden oluşturulan `EnumSet<Direction>` ve `IntArrayFIFOQueue`.
Çözüm, bu iki geçici nesneyi iş parçacığı başına (ThreadLocal) yeniden kullanmaktır.
BFS mantığı, ziyaret edilen `BitSet`, açık yüz sonucu ve görünürlük matrisi vanilla ile
birebir aynıdır.

## Durum

| Alan | Durum | Kanıt |
|---|---|---|
| Kaynak analizi (1.21.11 Yarn, decompile) | **PASS** | `ANALYSIS_REPORT.md` |
| Optimizasyon kaynak kodu (tek optimizasyon) | **PASS** | `common/.../ChunkOptimization.java`, `ChunkOptimizationModule.java`, 3 sürüm Mixin + scratch |
| Unit testler (JVM) | **PASS** | `:common:test` 50/50 (2 yeni), `:versions:v1_21_11:test` 7/7 (1 yeni) |
| 1.20.1 / 1.21.1 / 1.21.11 JAR derleme | **PASS** | `./gradlew build`, `BUILD SUCCESSFUL`, EXIT=0 |
| Eşdeğerlik testi (görünürlük matrisi) | **PASS** | 131 vaka, vanilla ile birebir aynı (JVM harness) |
| Öncesi/sonrası allocation (JVM harness) | **PASS (yalnız JVM)** | 11 şekil toplamı 140.156 KB → 22.961 KB (medyan) |
| Öncesi/sonrası süre (JVM harness) | **INCONCLUSIVE / nötr** | 1297.5 → 1302.2 µs toplam (≈0.996x); süre kazancı iddia edilmiyor |
| Mixin bytecode + config statik kontrol | **PASS** | `MIXIN_REPORT.md`, `results/mixin_bytecode_check.txt` |
| 1.21.11 dedicated sunucu açılış/kapanış | **SMOKE PASS (tek koşu)** | `results/server_suite_on/`; `chunk = ENABLED`, EXIT=0 |
| Chunk rebuild süresi (oyun içi) | **NOT TESTED** | Android cihaz yok |
| Chunk upload süresi | **NOT TESTED** | Android cihaz yok |
| Ortalama FPS / 1% low | **NOT TESTED** | Android cihaz yok |
| P95 / P99 frametime | **NOT TESTED** | Android cihaz yok |
| GC pause | **NOT TESTED** | Android cihaz yok |
| Chunk yükleme sırasında kamera hareketi | **NOT TESTED** | Android cihaz yok |
| İstemci Mixin runtime doğrulaması | **NOT TESTED** | Cihaz yok; dedicated sunucu istemci testi değildir |

JVM harness sonucu **FPS kazancı değildir** ve Android kanıtı değildir. Yalnızca
`ChunkOcclusionDataBuilder.build()` çağrısının masaüstü JVM'deki allocation ve süre
davranışını ölçer.

## Sınırlar

- Secco Renderer, Sedium, Sodium dosyalarına dokunulmadı.
- Mevcut Particle Optimization algoritması değiştirilmedi.
- Vanilla chunk verisi, chunk güncelleme sırası ve render sonucu değiştirilmedi.
- Modül varsayılan olarak açıktır (`module.chunk.enabled=true`) ve config/komutla kapatılabilir.
- Sodium, Embeddium veya Sedium yüklüyse modül `conflict` nedeniyle devre dışı kalır; bu
  modlar vanilla chunk renderer'ını değiştirdiği için optimizasyon onların yolunda çalışmaz.
  Stage 20 cihaz profillerinde yalnız Fabric API + Secco Suite kurulu olduğundan vanilla yol
  kullanılır.
- 1.20.1, 1.21.1 ve 1.21.11 bağımsız adaptörleriyle derlendi.

## Dosyalar

- `ANALYSIS_REPORT.md`: kaynak incelemesi, çağrı yolları, aday karşılaştırması
- `OPTIMIZATION_REPORT.md`: seçilen optimizasyon, kod, thread safety, bellek, riskler
- `PERFORMANCE_REPORT.md`: JVM ölçümü, dedicated sunucu smoke, Android NOT TESTED
- `MIXIN_REPORT.md`: sürüm başına Mixin hedefleri ve statik doğrulama
- `validation_report.json`: makine okunur özet
- `bench/`: `ChunkOcclusionBenchmark.java`, `run_benchmark.sh`, Gradle init script
- `jars/`: 1.20.1, 1.21.1, 1.21.11 JAR kopyaları
- `results/`: JVM harness çıktısı, bytecode kontrolü, dedicated sunucu log/raporu
- `results-template.csv` + 4 koşu CSV'si: Android ölçüm şablonları (şu an boş)
- `analyze_performance.py`: boş CSV → NOT TESTED, <3 koşu/farklı fingerprint → INCONCLUSIVE
- `SHA256SUMS.txt`: dosya hash'leri
