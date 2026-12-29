# AŞAMA 26 — Android Test Altyapısı Tamamlama Raporu

Tarih: 2026-12-29  
Kapsam: Stage 25 raporundaki eksiklerin kapatılması. Yeni optimizasyon eklenmedi; Java/JAR, Stage 23 optimizasyon kodu, Stage 24 ölçüm kancası, Secco Renderer, Sedium, Sodium ve Particle Optimization değiştirilmedi. Stage 24 dosyaları da değiştirilmedi; Stage 26 kiti ayrı klasördedir.

## 1. Sonuç özeti

| Kontrol | Durum | Kanıt |
|---|---|---|
| 5 temel senaryolu datapack (paket formatı 94, `min_format`/`max_format`) | **PASS (dedicated sunucu)** | 1.21.11 sunucu, 0 ERROR; 5 başlatma fonksiyonu ve `stop` çalıştı |
| `Stage26Base.zip` sabit dünya | **PASS (disk)** | SHA256 `e2c0cee31d88fdc8d1cb279644f85d03bf342dada853af64e0c03ab48969f644`; seed 24012026; `allowCommands=true`; datapack içeride |
| `export_stage26.py` | **PASS (11 sentetik self-test)** | 5 senaryo, telemetri, crash tespiti, eksik/geçersiz veri işaretleme |
| `analyze_stage26.py` | **PASS (10 sentetik self-test + 1 uçtan uca CSV testi)** | Otomatik OFF/ON karşılaştırması; ortalama, medyan, ss, %95 GA, p değeri |
| `prepare_capture.py` | **PASS (3 self-test)** | Koşu klasörü ve `run.json`; mevcut klasörü izinsiz ezmez |
| `collect_device_telemetry.sh` | **PASS (sözdizimi) / NOT TESTED (adb)** | `bash -n` başarılı; cihaz ve `adb` yok |
| Boş ham CSV analizi | **NOT TESTED** | `results/STAGE26_ANALYSIS_REPORT_TR.md`; 270 karşılaştırma satırı NOT TESTED |
| Android cihaz testi ve Mixin runtime | **NOT TESTED** | Cihaz, `adb`, emülatör yok; capture klasörü yok |
| Performans karşılaştırması | **NOT TESTED** | Gerçek cihaz verisi yok; hiçbir kazanç iddiası yok |

## 2. Kapatılan Stage 25 eksikleri

1. **Beş temel senaryo datapack'e eklendi** (`secco26` namespace):
   - `start_stationary` — (0,100,0), hareketsiz bekleme
   - `start_fast_camera` — (0,100,0), yaw +15°/tick (300°/s)
   - `start_new_chunk_loading` — (10000,100,0), +X, 1 blok/tick
   - `start_chunk_rebuild` — (30000,100,0) ↔ (30512,100,512), her 4 s teleport + yürüme
   - `start_long_exploration` — (20000,100,0), kare rota, 8 s'de -90° dönüş
   - Ortak `setup`, `stop`, `load`, `tick` fonksiyonları; skor tablosu `secco26`.
2. **CSV export bütün senaryoları destekliyor**: `stationary`, `fast_camera`, `new_chunk_loading`, `chunk_rebuild`, `long_exploration`; `suite-off`/`chunk-on`; `recording off/on`; tek ham CSV.
3. **Crash, heap, GC ve cihaz telemetrisi kaydediliyor**:
   - Rapordan: heap kullanılan/maks, RSS/HWM, GC sayı/süre/pause, chunk rebuild, chunk load, FPS/frametime/takılma.
   - Capture dosyalarından: model, Android sürümü, SDK, SoC, GPU, RAM, pil yüzdesi/sıcaklığı, termal durum, ART GC pause sayısı/ort/maks, crash/ANR/am_kill tespiti ve kanıt metni.
   - Eksik opsiyonel telemetri `telemetry_complete=NO` ve not olarak işaretlenir.
4. **Otomatik OFF/ON karşılaştırması**: `analyze_stage26.py` Suite OFF ve Chunk ON gruplarını senaryo × kayıt durumu bazında karşılaştırır; `STAGE26_COMPARISON.csv`, Markdown rapor ve JSON üretir.
5. **İstatistikler**: n, ortalama, medyan, örnek standart sapması, ortalamanın %95 güven aralığı; fark, yüzde fark, farkın %95 GA'sı (Welch), Cohen's d ve iki yönlü exact permütasyon p değeri (büyük grupta deterministik Monte Carlo).
6. **Eksik/geçersiz otomatik işaretleme**:
   - Export: Android olmayan koşu, yanlış modül durumu, eksik fingerprint, dünya SHA uyuşmazlığı, Mixin `APPLIED` satırı eksikliği, hareket senaryosunda 0 rebuild, kısa `long_exploration`, crash/terminasyon → **INVALID**.
   - Analiz: INVALID satır olan grup, <3 geçerli koşu, fingerprint farklılığı, p<0.05'in örneklemle mümkün olmaması (ör. 3'e 3) veya p≥0.05 → **INCONCLUSIVE**; veri yoksa **NOT TESTED**; anlamlı iyileşme yoksa/regresyon yoksa INCONCLUSIVE/FAIL.
7. **Kolay aktarma klasör yapısı**: `captures/` altında koşu başına klasör; `prepare_capture.py` `run.json` ve alt klasörleri oluşturur; `collect_device_telemetry.sh` adb ile telemetriyi doldurur; `captures/README_TR.md` yapıyı açıklar.
8. **Türkçe kullanım rehberi**: `STAGE26_USAGE_TR.md`.

## 3. Test kanıtları

| Test | Komut | Sonuç |
|---|---|---|
| Export self-test | `python3 export_stage26.py --self-test` | PASS (11/11) |
| Analiz self-test | `python3 analyze_stage26.py --self-test` | PASS (10/10) |
| Capture hazırlama self-test | `python3 prepare_capture.py --self-test` | PASS (3/3) |
| Shell sözdizimi | `bash -n collect_device_telemetry.sh` | PASS |
| Uçtan uca sentetik analiz | 4 OFF + 4 ON `stationary/off` → CLI | Grup PASS, genel INCONCLUSIVE (diğer gruplar verisiz); avg_fps 50→60, %+20, p=0.028571; ortalama 50, medyan 50, ss 0.8165, GA [48.70, 51.30] |
| Boş CSV analizi | `analyze_stage26.py --csv results/STAGE26_RAW_RESULTS.csv ...` | Çıkış 0; tüm gruplar NOT TESTED; 270 karşılaştırma satırı |
| Datapack dedicated sunucu smoke | 1.21.11 sunucu, `Stage26Base` dünyası | Exit 0; 0 ERROR; 5 senaryo + `setup` + `stop` çalıştı; `results/dedicated_server_smoke/` |

Not: Sentetik testler yalnız araç doğruluğu içindir; gerçek cihaz verisi değildir. Dedicated sunucu testi istemci Mixin doğrulaması sayılmaz.

## 4. Kalan sınırlar

- **Gerçek cihaz verisi yok**: Galaxy A23 4G'de 0 koşu; tüm cihaz metrikleri ve Mixin runtime **NOT TESTED**.
- **Doğrudan allocation ölçümü yok**: Stage 23'ün rebuild allocation azalması cihazda allocation sayacıyla ölçülmez; rebuild süresi, GC/heap/RSS ve pil sıcaklığı dolaylı kanıt verir.
- **Ekran kaydı ayrımı manuel**: `recording off/on` koşu bilgisi olarak girilir; kayıt uygulamasının başladığını cihaz otomatik algılamaz.
- **3'e 3 koşu anlamlılık için yetersizdir**: p<0.05 için her koşulda en az 4 geçerli koşu gerekir; rehber 4+ (tercihen 5+) önerir.
- **Chunk rebuild P95/P99 örnekleme sınırı**: JAR'daki 2048 örneklik ring arabellek nedeniyle yüzdelikler son 2048 rebuild örneğine aittir; toplam sayı tüm oturumu kapsar. Ölçüm kancası değiştirilmedi.
- **`collect_device_telemetry.sh` gerçek cihazda denenmedi**: `adb` ve cihaz yok; yalnız sözdizimi kontrol edildi. Cihaz yolları launcher'a göre değişebilir; rehber elle kopyalama seçeneğini de içerir.

## 5. Dosyalar

- `STAGE26_USAGE_TR.md` — Türkçe kullanım rehberi
- `STAGE26_REPORT_TR.md` — bu rapor
- `world/Stage26Base.zip` — sabit dünya (seed 24012026, Stage 26 datapack dahil)
- `datapacks/secco_stage26-mc1.21.11.zip` ve kaynağı
- `export_stage26.py`, `analyze_stage26.py`, `prepare_capture.py`, `collect_device_telemetry.sh`
- `captures/README_TR.md`, `captures/_TEMPLATE/run.json`
- `results/STAGE26_RAW_RESULTS.csv` (boş şablon), `results/STAGE26_COMPARISON.csv` (NOT TESTED), `results/STAGE26_ANALYSIS_REPORT_TR.md`, `results/STAGE26_ANALYSIS.json`
- `results/dedicated_server_smoke/`
- `SHA256SUMS.txt`

Mevcut Stage 24 ortak dosyaları: `../stage24-android-performance-test/profiles/mc1.21.11/` ve `../stage24-android-performance-test/jars/`. Kopyalanmadı.
