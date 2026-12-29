# AŞAMA 23 — Performans Raporu

Hedef cihaz: Samsung Galaxy A23 4G (Snapdragon 680, Adreno 610, 4 GB RAM, Android 14,
Minecraft 1.21.11 Fabric). Bu ortamda Android cihaz, `adb`, emulator veya `/dev/kvm`
bulunmadığı için oyun içi ölçümler yapılamadı.

## Metrik durumları

| Metrik | Durum | Not |
|---|---|---|
| Chunk rebuild süresi (oyun içi) | **NOT TESTED** | Android cihaz yok; JVM harness yalnız occlusion builder süresini ölçer |
| Chunk upload süresi | **NOT TESTED** | Android cihaz yok |
| P95 frametime | **NOT TESTED** | Android cihaz yok |
| P99 frametime | **NOT TESTED** | Android cihaz yok |
| Allocation (bölüm occlusion builder, JVM) | **PASS (JVM)** | Aşağıdaki tablo |
| GC pause (oyun içi) | **NOT TESTED** | Android cihaz yok; allocation düşüşü GC baskısını azaltabilir ama ölçülmedi |
| Ortalama FPS | **NOT TESTED** | Android cihaz yok |
| 1% low | **NOT TESTED** | Android cihaz yok |
| Chunk yükleme sırasında kamera hareketi | **NOT TESTED** | Android cihaz yok |
| 1.21.11 dedicated sunucu açılış/kapanış | **SMOKE PASS (tek koşu)** | Linux JVM, boş dünya; istemci kanıtı değil |

## JVM harness (yalnız `ChunkOcclusionDataBuilder.build()`)

Komut: `bash stage23-chunk-performance/bench/run_benchmark.sh 500 2000 9`
Ortam: OpenJDK 21.0.13.1, Linux amd64. Ham çıktı: `results/occlusion_scratch_raw.txt`.
"Before" gerçek Minecraft 1.21.11 sınıfı; "after" aynı sınıfın satır satır kopyası olup
Suite'in gerçek `ChunkOcclusionScratch` ve `ChunkOptimization` sınıflarını çağırır.

- Eşdeğerlik: **PASS**, 131 görünürlük matrisi vanilla ile birebir aynı.
- Ölçüm: 9 tur medyanı, tur başına 2000 build, 500 ısınma; allocation
  `ThreadMXBean.getCurrentThreadAllocatedBytes` ile.

| Şekil | Vanilla KB/build | Suite OFF KB | Suite ON KB | BFS çağrısı | Vanilla µs | Suite ON µs |
|---|---:|---:|---:|---:|---:|---:|
| lower_half | 2.391 | 2.398 | 2.242 | 1 | 150.96 | 127.74 |
| rough_surface | 4.141 | 4.148 | 2.242 | 15 | 113.38 | 116.73 |
| caves | 5.516 | 5.523 | 2.242 | 26 | 147.13 | 150.89 |
| shell | 0.625 | 0.633 | 0.633 | 0 | 34.53 | 34.67 |
| sparse | 3.922 | 3.930 | 3.773 | 1 | 208.85 | 210.07 |
| empty | 0.625 | 0.633 | 0.633 | 0 | 24.11 | 27.14 |
| full | 0.625 | 0.633 | 0.633 | 0 | 39.32 | 36.42 |
| checkerboard | 85.125 | 85.133 | 0.633 | 676 | 98.72 | 93.03 |
| random_30pct | 4.625 | 4.633 | 3.852 | 6 | 208.75 | 216.08 |
| random_50pct | 7.469 | 7.477 | 2.727 | 37 | 169.87 | 186.45 |
| random_70pct | 25.094 | 25.102 | 3.352 | 163 | 101.88 | 102.94 |
| **Toplam (11 bölüm şekli)** | **140.156** | — | **22.961** | — | **1297.51** | **1302.16** |

Sonuçlar:

- **Allocation: PASS (JVM).** Toplam 140.156 → 22.961 KB, %83.6 azalma (117.195 KB tasarruf).
  Çok bileşenli şekillerde en yüksek: checkerboard 85.125 → 0.633 KB (134x), random_70
  25.094 → 3.352 KB, random_50 7.469 → 2.727 KB. Suite OFF değerleri vanilla ile aynı.
  İlk kullanımda worker thread başına bir kez scratch ayrılır; sonraki bölümlerde ek
  allocation yoktur ve kalan KB bölümün kendi `BitSet`/sonuç nesnesidir.
- **Süre: INCONCLUSIVE / nötr.** Toplam 1297.51 → 1302.16 µs (≈0.996x); şekil başına
  gürültü 0.888x–1.182x. Bu harness'ta süre kazancı iddia edilmiyor; kazanç allocation ve
  dolayısıyla GC baskısı hedeflidir. Android'de gerçek FPS/frametime etkisi ölçülmedi.

## Dedicated sunucu smoke (1.21.11, Linux JVM)

`results/server_suite_on/`: yeni 1.21.11 JAR ile dedicated sunucu `Done (1.252s)`,
`chunk | ENABLED | OPTIMIZATION | conflicts=[]`, `seccobench start/stop` ve temiz `stop`,
EXIT=0. Tek koşu olduğu ve istemci chunk renderer'ını çalıştırmadığı için performans
kanıtı değildir; yalnız sunucu regresyonu olmadığını gösterir.

## Android ölçüm protokolü (NOT TESTED)

1. Cihaza `jars/secco-suite-mc1.21.11-0.1.0.jar` + Fabric API kur; Sodium/Sedium/Embeddium
   kurma (modül onlarla çakışır).
2. Her senaryo için en az 3 koşu: `vanilla`, `suite-off` (`module.chunk.enabled=false`),
   `suite-on` (`module.chunk.enabled=true`). Aynı dünya seed'i, ayarlar, sıcaklık ve cihaz.
3. CSV'leri doldur (`results_client_rec_off.csv`, `results_client_rec_on.csv`,
   `results_server_rec_off.csv`, `results_server_rec_on.csv`); `chunk_rebuild_ms`,
   `chunk_upload_ms`, `avg_fps`, `low_1pct_fps`, `p95_ms`, `p99_ms`, `gc_per_min`,
   `alloc_rate_mb_s`, `rss_kb` alanlarını gir.
4. `python3 analyze_performance.py --csv <dosya>` çalıştır. Boş CSV → NOT TESTED;
   3'ten az koşu veya farklı fingerprint → INCONCLUSIVE.
5. Kamera hareketi testi ayrı senaryodur (`scenario=camera_move_chunk_load`); sonuçlar
   aynı CSV'de ayrı satırlarda tutulur.

Ekran kaydı algılama güvenilir olmadığından kayıt AÇIK/KAPALI koşullar ayrı CSV'lerde
elle ayrılır.
