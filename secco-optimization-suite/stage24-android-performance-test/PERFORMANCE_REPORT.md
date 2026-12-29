# AŞAMA 24 — Performans Raporu

Hedef cihaz: Samsung Galaxy A23 4G (Snapdragon 680, Adreno 610, 4 GB RAM, Android 14),
Minecraft 1.21.11 Fabric. Bu ortamda Android cihaz, `adb`, emulator veya `/dev/kvm`
bulunmadığı için **cihaz ölçümü yapılmadı**. Aşağıdaki cihaz metriklerinin tamamı
**NOT TESTED**'dır; hiçbir performans artışı iddia edilmez.

## Cihaz metrik durumları

| Metrik | Durum | Kaynak / not |
|---|---|---|
| Ortalama FPS | **NOT TESTED** | `report.session.avg_fps`; cihaz yok |
| 1% low | **NOT TESTED** | `low_1_percent_fps`; cihaz yok |
| P95 frametime | **NOT TESTED** | `frametime_ms.p95`; cihaz yok |
| P99 frametime | **NOT TESTED** | `frametime_ms.p99`; cihaz yok |
| GC pause | **NOT TESTED** | `gc.count_delta/time_ms_delta`, `gc_pause_avg_ms`; dağılım `art-gc.log` |
| Heap kullanımı | **NOT TESTED** | `memory.heap_used_kb/heap_max_kb` |
| Chunk rebuild süresi | **NOT TESTED** | `session.chunk_rebuild.*`; yeni `MixinSectionBuilder` ölçümü |
| Kamera dönüşü senaryosu | **NOT TESTED** | `camera_rotation`; ayrı ölçüm ve satır |
| Yeni chunk yükleme senaryosu | **NOT TESTED** | `new_chunk_loading`; ayrı ölçüm ve satır |
| Keşif senaryosu | **NOT TESTED** | `exploration`; ayrı ölçüm ve satır |
| Kayıt KAPALI | **NOT TESTED** | `results_client_rec_off.csv` boş |
| Kayıt AÇIK | **NOT TESTED** | `results_client_rec_on.csv` boş |
| Cihaz Mixin runtime doğrulaması | **NOT TESTED** | `latest.log` kontrolü cihazda yapılacak |

Boş CSV analizi:
`results/REPORT_rec_off_NOT_TESTED.md` ve `results/REPORT_rec_on_NOT_TESTED.md` →
**NOT TESTED**.

## Bu ortamda doğrulanan altyapı (performans kanıtı değil)

| Kontrol | Sonuç | Kanıt |
|---|---|---|
| Gradle build + testler | **PASS** | `BUILD SUCCESSFUL`, EXIT=0; `:common:test` 51/51, `:versions:v1_21_11:test` 8/8, 1.20.1/1.21.1/1.21.11 JAR |
| Profil ve dünya dosya doğrulaması | **PASS** | `report_profiles.py` → `PROFILE_REPORT.md` |
| Profiller arası etkin fark | **PASS** | Yalnız `module.chunk.enabled: false → true` |
| Stage 24 datapack yükleme ve fonksiyonlar | **PASS (dedicated Linux sunucu)** | Fonksiyonlar hatasız çalıştı; `results/dedicated_server_smoke/` |
| `export_results.py` self-test | **PASS (5 sentetik vaka)** | Geçerli Android → VALID; masaüstü, 0 rebuild, yanlış modül durumu, eksik fingerprint → INVALID |
| `analyze_performance.py` self-test | **PASS (7 sentetik vaka)** | 3× tüm senaryolar → PASS; 2 koşu/farklı fingerprint/karışık kayıt → INCONCLUSIVE; boş → NOT TESTED |
| 1.21.11 dedicated sunucu smoke | **PASS (tek koşu)** | Yeni JAR ile açılış/kapanış EXIT=0, `chunk_rebuild.count=0` (sunucuda istemci section builder yok, beklenen) |

Dedicated sunucu ve JVM testleri **istemci veya Android performans kanıtı değildir**.
Sunucu chunk renderer'ını çalıştırmaz; oradaki `chunk_rebuild.count=0` normaldir.

## Ölçüm başladıktan sonra raporlama

1. `export_results.py` satırları `VALID` olarak CSV'ye eklenir.
2. `analyze_performance.py --csv ... --md-out ...` boş olmayan CSV için her senaryoda
   suite-off/chunk-on medyanlarını ve yüzde farklarını Markdown'a yazar.
3. PASS yalnız "3 geçerli koşu × iki koşul × aynı fingerprint" veri tamlığı anlamına gelir;
   performans kazancı iddiası değildir. Eksik koşu veya farklı fingerprint → INCONCLUSIVE.
4. Kayıt AÇIK ve KAPALI sonuçları ayrı CSV ve ayrı Markdown raporlarında tutulur.
