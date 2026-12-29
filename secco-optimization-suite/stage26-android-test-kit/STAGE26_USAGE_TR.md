# AŞAMA 26 — Android Test Kiti Kullanım Rehberi (Galaxy A23 4G, MC 1.21.11)

Bu kit Stage 23 Chunk Occlusion optimizasyonunu Suite OFF / Chunk ON olarak gerçek cihazda ölçmek için hazırlanmıştır. Yeni optimizasyon içermez; oyun davranışını değiştirmez. Stage 24 profilleri ve JAR'ı kopyalanmadan kullanılır.

> Bu ortamda gerçek Android cihaz yoktur. Cihaz testi **NOT TESTED**'dir. Aşağıdaki adımlar cihazda uygulanmak üzeredir.

## 1. Klasör yapısı

```
stage26-android-test-kit/
  STAGE26_USAGE_TR.md                  # bu rehber
  STAGE26_REPORT_TR.md                 # uygulama ve test raporu
  world/Stage26Base.zip                # sabit dünya + Stage 26 datapack (seed 24012026)
  datapacks/secco_stage26-mc1.21.11.zip
  datapacks/mc1.21.11/secco_stage26/   # datapack kaynağı
  export_stage26.py                    # capture -> CSV satırı
  analyze_stage26.py                   # otomatik OFF/ON karşılaştırma + istatistik
  prepare_capture.py                   # koşu klasörü + run.json
  collect_device_telemetry.sh          # adb ile cihaz telemetrisi toplama
  captures/
    README_TR.md
    _TEMPLATE/run.json                 # sadece alan örneği, gerçek koşu değil
  results/
    STAGE26_RAW_RESULTS.csv            # ham sonuçlar (boş şablon)
    STAGE26_COMPARISON.csv             # otomatik karşılaştırma (şimdilik NOT TESTED)
    STAGE26_ANALYSIS_REPORT_TR.md      # otomatik Türkçe rapor (şimdilik NOT TESTED)
    STAGE26_ANALYSIS.json
    dedicated_server_smoke/            # datapack yükleme testi (istemci değil)
  SHA256SUMS.txt
```

Ortak dosyalar (kopyalanmaz, yerinde kullanılır):
- Profiller: `../stage24-android-performance-test/profiles/mc1.21.11/suite-off` ve `chunk-on`
- JAR'lar: `../stage24-android-performance-test/jars/fabric-api-0.141.7+1.21.11.jar` ve `secco-suite-mc1.21.11-0.1.0.jar`
- Ayrıntılı cihaz ayarları: `../stage24-android-performance-test/TEST_PROTOCOL_TR.md`

## 2. Cihaz ve profil hazırlığı

1. İki ayrı Minecraft 1.21.11 Fabric instance aç: biri **Suite OFF**, biri **Chunk ON**.
2. Her instance'a ilgili Stage 24 profilinin `mods/` ve `config/` klasörlerini kopyala. Modlarda yalnız Fabric API ve Secco Suite olmalı. Sodium, Embeddium veya Sedium kurma.
3. `world/Stage26Base.zip` dosyasını `saves/` klasörüne çıkar (`saves/Stage26Base`). Dünya seed'i **24012026**, cheats açık, içinde Stage 26 datapack'i (`secco26`) hazır.
4. **Her koşudan önce** temiz `Stage26Base` yedeğini geri yükle. Dünya klasörünü koşular arasında kopyalama; aynı yedekten başla.
5. İki profilde aynı launcher, renderer, çözünürlük, grafik ayarları, render/simulation distance (6), VSync, dünya ve ayarlar kullanılmalı. F3'te seed 24012026 kontrol et.

Grafik önerisi (tüm koşularda aynı): Render Distance 6, Simulation Distance 6, Fancy, Clouds Off, Particles All, VSync sabit, GUI scale sabit, pil tasarrufu kapalı, uçak modu açık. Kayıt AÇIK koşularında yalnız ekran kaydı uygulaması eklenir; diğer her şey aynı kalır. Her koşuda pil yüzdesi, sıcaklık ve not kaydet; koşular arasında en az 2 dk bekle.

## 3. Beş temel senaryo

Datapack komutları (`secco26`). Her senaryodan önce bir kez `/function secco26:setup` çalıştır (time 6000, hava açık, mob spawn kapalı, peaceful, spectator, chunk loading açık).

| Senaryo | Başlatma komutu | Rota / davranış | Isınma | Yakalama |
|---|---|---|---|---|
| Sabit bekleme | `/function secco26:start_stationary` | (0,100,0), hareket ve kamera değişimi yok | 60 s | 120 s |
| Hızlı kamera dönüşleri | `/function secco26:start_fast_camera` | (0,100,0), yaw +15°/tick (300°/s) | 60 s | 120 s |
| Keşfedilmemiş chunk'a ilerleme | `/function secco26:start_new_chunk_loading` | (10000,100,0), +X yönü, 1 blok/tick (20 blok/s) | 60 s | 120 s |
| Chunk yükleme ve rebuild | `/function secco26:start_chunk_rebuild` | (30000,100,0) → (30512,100,512) arası her 4 s teleport + yürüme; chunk yükleme/rebuild üretir | 60 s | 120 s |
| Uzun keşif | `/function secco26:start_long_exploration` | (20000,100,0), kare rota, 20 blok/s, her 8 s'de -90° dönüş | 60 s | 300 s (en az 180 s) |

Durdurma: `/function secco26:stop`. `stationary` ve `fast_camera` sabit konumda olduğu için rebuild sayısı 0 olabilir; bu normaldir ve not düşülür. `new_chunk_loading`, `chunk_rebuild`, `long_exploration` için rebuild sayısı >0 zorunludur.

## 4. Bir koşunun adımları

1. Koşu klasörünü aç (örnek: Suite OFF, sabit bekleme, ekran kaydı kapalı, 1. tekrar):

```bash
python3 prepare_capture.py --condition suite-off --scenario stationary --recording off --repeat 1 \
  --launcher "<launcher>" --launcher-version "<sürüm>" --renderer "<renderer>" --jre "<java>" \
  --settings-fingerprint "RD6-SD6-Fancy-CloudsOff-ParticlesAll-VSyncOn-720p30"
```

2. Temiz `Stage26Base` dünyasını geri yükle, instance'ı başlat, dünyaya gir.
3. `/function secco26:setup` çalıştır.
4. Senaryo fonksiyonunu çalıştır (tablodaki komut).
5. 60 s ısınma bekle. Ekran kaydı açık koşuysa kaydı başlat.
6. `/seccobench start` yaz.
7. Tablodaki yakalama süresi kadar bekle.
8. `/seccobench stop` yaz. Sohbetteki `report=...json` yolunu not et.
9. `/function secco26:stop` yaz. Ekran kaydını durdur.
10. Oyunun `benchmark/report-*.json`, `logs/latest.log`, `config.properties` dosyalarını koşu klasörüne kopyala (`benchmark/`, `latest.log`, `config.properties`).
11. `adb` bağlıysa cihaz telemetrisini çek:

```bash
./collect_device_telemetry.sh captures/<run_id> <cihazdaki_instance_yolu> [paket_adi]
```

`adb` yoksa `device-info.txt` dosyasını elle doldur (en az `ro.product.model`, `ro.build.version.release`, `ro.build.version.sdk`, `soc`, `gpu`, `ram_total_kb`). Pil, termal, GC, meminfo, logcat dosyaları eksikse satır `telemetry_complete=NO` olarak işaretlenir.

12. Satırı CSV'ye ekle:

```bash
python3 export_stage26.py --capture captures/<run_id> --csv results/STAGE26_RAW_RESULTS.csv
```

13. Dünyadan çık; sonraki koşu için temiz dünyayı geri yükle ve en az 2 dk bekle.

### Kayıt AÇIK / KAPALI

- `recording` alanı `off` veya `on` olur; aynı ham CSV'de saklanır, analiz bunları ayrı gruplar.
- Kayıt AÇIK koşularda yalnız ekran kaydı eklenir; benchmark kaydı her iki durumda da açıktır.
- Ekran kaydı dosyalarını ayrı bir yerde sakla; CSV'ye dosya adını `notes` alanına yazabilirsin.

## 5. Tekrar sayısı ve istatistik

- Her `senaryo × koşul (suite-off/chunk-on) × kayıt (off/on)` için en az **4 geçerli koşu** hedefle (5+ daha iyi).
- 3'er koşu veri tamlığı için yeterlidir, ancak iki yönlü exact permütasyon testinde 3'e 3 için en küçük p = 0.10'dur; p < 0.05 çıkamaz ve sonuç **INCONCLUSIVE** olur.
- 4'er koşu ile en küçük p = 0.0286'dır; anlamlı sonuç mümkün olur.
- Tam set: 5 senaryo × 2 koşul × 2 kayıt × 4 tekrar = **80 geçerli koşu** (5 tekrarla 100 koşu).
- Koşul sırasını dengeli değiştir (ör. OFF, ON, ON, OFF, OFF, ON, ON, OFF) ve termal etkiyi azaltmak için senaryoları dönüşümlü yap.
- Fingerprint alanları tüm koşularda aynı olmalı: cihaz modeli, Android sürümü, SDK, SoC, GPU, RAM, launcher, launcher sürümü, JRE, renderer, seed, dünya yedeği SHA256 ve ayar metni.

## 6. Otomatik analiz

```bash
python3 analyze_stage26.py --csv results/STAGE26_RAW_RESULTS.csv \
  --comparison-csv results/STAGE26_COMPARISON.csv \
  --report results/STAGE26_ANALYSIS_REPORT_TR.md \
  --json-out results/STAGE26_ANALYSIS.json
```

Her senaryo ve kayıt durumu için Suite OFF ile Chunk ON karşılaştırılır. Hesaplananlar:
- Her koşul için: n, ortalama, medyan, örnek standart sapması, ortalamanın %95 güven aralığı.
- Fark: ortalama farkı, yüzde farkı, farkın %95 güven aralığı (Welch), Cohen's d, iki yönlü exact permütasyon p değeri (deterministik).
- Durumlar:
  - **NOT TESTED**: o senaryo/kayıt için hiç satır yok.
  - **INCONCLUSIVE**: grupta INVALID satır var, koşul başına <3 geçerli koşu, fingerprint farklı, örneklemle p<0.05 mümkün değil veya p≥0.05 (anlamlı fark yok).
  - **PASS**: veri geçerli ve en az bir yönlü metrikte anlamlı iyileşme var, anlamlı kötüleşme yok.
  - **FAIL**: en az bir yönlü metrikte anlamlı kötüleşme var.
- Eksik/geçersiz veriler otomatik işaretlenir: `INVALID` satırlar rapora uyarı olarak yazılır ve grubu INCONCLUSIVE yapar; `telemetry_complete=NO` uyarı olarak raporlanır; crash/ANR/am_kill kanıtı satırı INVALID yapar.

Boş ham CSV ile araç **NOT TESTED** üretir ve hata vermez. Eksik/geçersiz veri veya anlamlı olmayan fark varsa çıkış kodu 2'dir.

## 7. Hızlı komut özeti

```bash
# Boş şablon
python3 export_stage26.py --init-template results/STAGE26_RAW_RESULTS.csv

# Koşu klasörü
python3 prepare_capture.py --condition chunk-on --scenario new_chunk_loading --recording off --repeat 1 \
  --launcher "PojavLauncher" --launcher-version "v3" --renderer "HolyGL4ES" --jre "21" \
  --settings-fingerprint "RD6-SD6-Fancy-CloudsOff-ParticlesAll-VSyncOn-720p30"

# Cihaz telemetrisi (adb gerekir)
./collect_device_telemetry.sh captures/<run_id> /storage/emulated/0/.../games/<instance> [paket]

# CSV satırı
python3 export_stage26.py --capture captures/<run_id> --csv results/STAGE26_RAW_RESULTS.csv

# Karşılaştırma + rapor
python3 analyze_stage26.py --csv results/STAGE26_RAW_RESULTS.csv \
  --comparison-csv results/STAGE26_COMPARISON.csv \
  --report results/STAGE26_ANALYSIS_REPORT_TR.md \
  --json-out results/STAGE26_ANALYSIS.json
```

## 8. Sınırlar ve dikkat

- Bu kit yeni optimizasyon eklemez; Stage 23 optimizasyonu ve Stage 24 ölçüm kancası aynı kalır.
- Secco Renderer, Sedium, Sodium dosyalarına ve Particle Optimization algoritmasına dokunulmadı.
- İlk koşuda `latest.log` içinde `chunk mixin check: ChunkOcclusionDataBuilder=APPLIED` ve `chunk measurement mixin check: SectionBuilder=APPLIED` satırlarını doğrula. Eksikse koşu geçersizdir.
- Chunk rebuild allocation sayısı/baytı doğrudan ölçülmez; rebuild süresi, GC sayısı/süresi, heap, RSS/HWM ve pil sıcaklığı kaydedilir.
- `chunk_rebuild` P95/P99 değerleri JAR içindeki 2048 örneklik ring arabellekten gelir; toplam sayı tüm oturumu kapsar.
- Dedicated sunucu smoke testi yalnız datapack yükleme/komut doğrulamasıdır; istemci Mixin veya performans kanıtı değildir.
- Gerçek cihaz verisi olmadan hiçbir performans sonucu PASS sayılmaz.
