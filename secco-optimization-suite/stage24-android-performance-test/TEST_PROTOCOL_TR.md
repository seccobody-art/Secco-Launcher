# AŞAMA 24 — Android Test Protokolü (Galaxy A23 4G, MC 1.21.11)

Bu protokol Stage 23 `ChunkOcclusionDataBuilder` optimizasyonunu yalnız `chunk` modülü
açık/kapalı karşılaştırmak için tasarlandı. Cihazda henüz uygulanmadı: cihaz sonuçları
**NOT TESTED** kalır.

## 1. İki test profili

| Profil | Klasör | `module.chunk.enabled` | Diğer optimizasyon modülleri |
|---|---|---|---|
| Suite OFF | `profiles/mc1.21.11/suite-off` | `false` | hepsi `false` |
| Chunk ON | `profiles/mc1.21.11/chunk-on` | `true` | hepsi `false` |

İki profilde de `diagnostics` ve `benchmark` altyapı modülleri açıktır; tek etkin fark
`module.chunk.enabled` değeridir. Her profilde yalnız `fabric-api-0.141.7+1.21.11.jar` ve
`secco-suite-mc1.21.11-0.1.0.jar` vardır. Sodium, Embeddium veya Sedium kurma; kuruluysa
`chunk` modülü çakışma nedeniyle kapanır ve test geçersiz olur.

Kurulum: iki ayrı instance kullan (`stage24-suite-off`, `stage24-chunk-on`). Her instance:
Minecraft 1.21.11 + Fabric Loader >= 0.15.0 (profil 0.20.1), profil `mods/` ve
`config/` klasörlerini kopyala. Secco Renderer, Sedium ve Sodium ayarlarına dokunma.
İki profilde aynı launcher, aynı launcher sürümü, aynı renderer ve aynı grafik ayarları
kullanılmalı.

## 2. Sabit dünya ve aynı test rotası

- `world/Stage24Base.zip` dosyasını her iki instance'ın `saves/` klasörüne çıkar
  (`saves/Stage24Base`). Dünya: seed **24012026**, cheats açık, Stage 24 datapack'i
  `Stage24Base/datapacks/` içinde hazır.
- **Her koşudan önce** temiz `Stage24Base` yedeğini geri yükle. Böylece yeni chunk
  yükleme/keşif rotaları her koşuda aynı üretilmemiş chunk'ları yükler. Dünya klasörünü
  koşular arasında kopyalama; aynı dünya yedeğinden başla.
- Dünyayı açınca F3 ekranından seed'in 24012026 olduğunu doğrula. Oyun içi komutlar için
  cheats açık olmalı (level.dat `allowCommands=1`).
- Datapack komutları (`secco24`) dünyanın içinde gelir. Eksikse
  `secco_stage24-mc1.21.11.zip` dosyasını `saves/Stage24Base/datapacks/` içine kopyala.

### Grafik ve cihaz ayarları (her iki profilde aynı)

- Render Distance **6**, Simulation Distance **6**, Graphics **Fancy**, Clouds **Off**,
  Particles **All**, VSync sabit (açık veya kapalı, tüm koşularda aynı), GUI scale sabit.
- Aynı launcher renderer'ı (değiştirme), aynı çözünürlük, aynı ekran parlaklığı (manuel),
  pil tasarrufu kapalı, arka plan uygulamaları kapalı, uçak modu açık, aynı kayıt
  uygulaması ve kayıt ayarları (ör. 720p30).
- Kayıt AÇIK koşularında yalnız kayıt uygulaması eklenir; diğer her şey aynı kalır.
- Her koşuda pil yüzdesi, sıcaklık, süre ve notlar kaydedilir. Koşular arasında en az
  2 dakika bekle; sıcaklık düşsün.

## 3. Senaryolar (ayrı ölçülür)

Her senaryo ayrı satırlarda ölçülür (`scenario` alanı). Datapack oyuncuyu spectator
yapar, zamanı 6000'e sabitler, hava açık, mob spawn kapalı, `spectators_generate_chunks=true`
yapar. Blok veya chunk verisi değiştirilmez.

| Senaryo | Başlatma | Ne yapar | Rota |
|---|---|---|---|
| `camera_rotation` | `/function secco24:start_camera` | Sabit noktada kamera döner | (0, 100, 0), yaw +1° / 2 tick (10°/s), 60 s ısınma + 120 s yakalama |
| `new_chunk_loading` | `/function secco24:start_chunkload` | +X yönünde yeni chunk'lara ilerler | (10000, 100, 0), yaw -90°, 1 blok/tick (20 blok/s), 60 s ısınma + 120 s yakalama |
| `exploration` | `/function secco24:start_explore` | Keşif rotası: ilerle + dön | (20000, 100, 0), 1 blok/tick; her 160 tick'te (8 s) yaw -90°, kare rota |

Not: Başlatma fonksiyonu rotayı hemen başlatır. Isınma 60 s boyunca rota çalışır, sonra
`/seccobench start` ile 120 s yakalama başlar. `camera_rotation` sabit noktada chunk
yeniden oluşturmayabilir; bu senaryoda `chunk_rebuild.count=0` normaldir ve not düşülür.
`new_chunk_loading` ve `exploration` için `chunk_rebuild.count > 0` zorunludur; 0 ise
`export_results.py` satırı INVALID yazar.

## 4. Koşu adımları

1. Temiz dünyayı geri yükle, instance'ı başlat (profile göre suite-off veya chunk-on).
2. Dünyaya gir, yüklenmesini bekle.
3. Sohbette `/function secco24:setup` çalıştır. Hata olmamalı.
4. Senaryo fonksiyonunu çalıştır (`start_camera`, `start_chunkload`, `start_explore`).
5. **60 s** bekle (ısınma).
6. `/seccobench start` yaz.
7. **120 s** bekle.
8. `/seccobench stop` yaz. Sohbette yazılan `report=...json` yolunu not et.
9. `/function secco24:stop` yaz.
10. İstenirse ekran kaydını durdur. Cihaz verilerini `collect_android_logs.sh` ile çek.
11. Koşuyu `export_results.py` ile CSV'ye ekle (aşağıdaki komut).
12. Dünyadan çık; bir sonraki koşu için temiz dünyayı geri yükle ve en az 2 dk bekle.

### Tekrar sayısı ve sıra

- Her `scenario × condition (suite-off/chunk-on) × recording (off/on)` için en az **3**
  geçerli koşu gerekir. Toplam: 3 senaryo × 2 koşul × 2 kayıt × 3 = 36 koşu.
- Koşul sırasını dengeli değiştir: örn. `suite-off, chunk-on, chunk-on, suite-off,
  suite-off, chunk-on`. Isınma ve termal etkiyi azaltmak için aynı senaryonun tüm
  koşularını art arda yapma; senaryolar arasında dönüşümlü ilerle.
- Kayıt KAPALI ve AÇIK koşuları karıştırma; ayrı CSV kullan.

## 5. Metrikler ve kaynakları

| Metrik | Kaynak |
|---|---|
| Ortalama FPS | `report.json` → `session.avg_fps` |
| 1% low | `session.low_1_percent_fps` |
| P95 / P99 frametime | `session.frametime_ms.p95/p99` (+ avg, max) |
| Takılmalar | `session.hitch.gt50ms/gt100ms` |
| Chunk rebuild süresi | `session.chunk_rebuild.count/avg_ms/p50_ms/p95_ms/p99_ms/max_ms` (yeni ölçüm kancası) |
| Chunk yükleme sayısı | `session.chunk_loads` |
| GC | `session.gc.count_delta`, `time_ms_delta`; `gc_per_min` ve `gc_pause_avg_ms` türetilir; pause dağılımı `art-gc.log`'dan elle incelenir |
| Heap | `session.memory.heap_used_kb`, `heap_max_kb` |
| RSS / HWM | `session.memory.rss_kb`, `hwm_kb` |
| Modül durumu | `modules.chunk.state` (`ENABLED` = chunk-on, `DISABLED_CONFIG` = suite-off) |

Chunk rebuild süresi `MixinSectionBuilder` ile `SectionBuilder.build(...)` etrafında
ölçülür. Ölçüm kancası iki profilde de aynıdır ve yalnız `/seccobench start` ile
`/seccobench stop` arasında kayıt yapar. Oyun davranışını, render sonucunu veya chunk
verisini değiştirmez.

## 6. Veri toplama ve CSV dışa aktarma

`collect_android_logs.sh` cihazdan `benchmark/report-*.json`, `latest.log`,
`config.properties`, `secco-logs`, `crash-reports`, `device-info.txt`, `battery.txt`,
`thermal.txt`, `art-gc.log` ve `meminfo.txt` dosyalarını salt-okunur çeker. `adb` yoksa
aynı klasör yapısını dosya yöneticisiyle elle oluştur:

```
capture_run01/
  benchmark/report-YYYYMMDD-HHMMSS-SSS.json
  latest.log
  device-info.txt        # ro.product.model=SM-A235F, ro.build.version.release=14
  battery.txt            # opsiyonel
  art-gc.log             # opsiyonel
```

Her koşu için `export_results.py` çağır. Örnek (kayıt KAPALI, chunk-on, yeni chunk):

```bash
python3 export_results.py --capture captures/run01 \
  --condition chunk-on --scenario new_chunk_loading --recording off --repeat 1 \
  --launcher "<launcher>" --launcher-version "<surum>" --renderer "<renderer>" \
  --world-seed 24012026 --settings-fingerprint "<tum kosularda ayni ayar metni>" \
  --notes "pil=%90 sicaklik=38C" --csv results_client_rec_off.csv
```

- `export_results.py` yalnız geçerli Android istemci kanıtı varsa `VALID` yazar:
  `environment.android=true`, `latest.log` içinde `[Render thread/`, istemci entrypoint,
  `ChunkOcclusionDataBuilder=APPLIED` ve `SectionBuilder=APPLIED`, beklenen `chunk` modül
  durumu, 120 s (en az 60 s) oturum, hareket senaryolarında `chunk_rebuild.count>0` ve
  tüm fingerprint alanları dolu. Aksi halde `INVALID` yazar ve çıkış kodu 2 olur.
- `--recording off` satırı `results_client_rec_off.csv` dosyasına, `--recording on`
  satırı `results_client_rec_on.csv` dosyasına yazılmalı. Karıştırma; analiz script'i
  karışık kayıt durumunu INCONCLUSIVE yapar.
- Fingerprint alanları tüm koşularda birebir aynı olmalı: `device_id`, `android_version`,
  `launcher`, `launcher_version`, `jre`, `renderer`, `world_seed`, `settings_fingerprint`.
  `settings_fingerprint` örneği: `RDist6-Sim6-Fancy-CloudsOff-ParticlesAll-VSyncOn-720p30`.
- Aynı capture klasörünü iki kez aynı CSV'ye ekleme; her koşu ayrı capture klasörü olsun.

## 7. Analiz ve okunabilir rapor

```bash
python3 analyze_performance.py --csv results_client_rec_off.csv \
  --md-out results/REPORT_rec_off.md --json-out results/REPORT_rec_off.json
python3 analyze_performance.py --csv results_client_rec_on.csv \
  --md-out results/REPORT_rec_on.md --json-out results/REPORT_rec_on.json
```

- Boş CSV → **NOT TESTED**.
- Bir senaryoda koşullardan biri için 3'ten az VALID koşu, farklı fingerprint veya
  karışık kayıt durumu → **INCONCLUSIVE**.
- Üç senaryonun tamamı (her koşul için ≥3 geçerli koşu) tamamlanırsa veri durumu
  **PASS** (veri tamlığı) olur; script medyanları ve yüzde farklarını yazar. Bu PASS
  performans kazancı iddiası değildir; yalnız veri tamlığıdır.
- Performans yorumu için `suite-off` ve `chunk-on` medyanlarını, GC/heap ve frametime
  P95/P99'u birlikte oku. Tek koşudan veya eksik veriden kazanç iddia etme.

## 8. Hata / geçersiz koşu işaretleri

- `latest.log` içinde `chunk mixin check: ChunkOcclusionDataBuilder=APPLIED` veya
  `chunk measurement mixin check: SectionBuilder=APPLIED` yoksa koşu geçersizdir.
- `chunk | DISABLED_CONFLICT` görülürse Sodium/Embeddium/Sedium kuruludur; profili temizle.
- `module_chunk_state` chunk-on için `ENABLED`, suite-off için `DISABLED_CONFIG` değilse
  koşu geçersizdir.
- Oyun çökmesi, `lmkd`/`am_kill`, ANR veya `FATAL EXCEPTION` varsa koşuyu not et ve
  analizden çıkar (CSV'ye INVALID satırı olarak eklenebilir).
