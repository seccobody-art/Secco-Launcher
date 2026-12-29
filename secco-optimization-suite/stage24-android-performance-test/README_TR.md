# AŞAMA 24 — Android Performans Testi

Hedef cihaz: Samsung Galaxy A23 4G (Snapdragon 680, Adreno 610, 4 GB RAM, Android 14),
Minecraft 1.21.11 Fabric. Amaç: Stage 23 Chunk Occlusion optimizasyonunu gerçek cihazda
Suite OFF ve Chunk ON koşullarıyla ölçebilecek tekrarlanabilir test sistemini vermek.

**Android cihaz testi: NOT TESTED.** Bu ortamda cihaz, `adb`, emulator veya `/dev/kvm`
yoktur. Bu klasördeki hiçbir cihaz performans sonucu PASS değildir; cihaz CSV'leri boştur.
Performans kazancı iddia edilmez.

## Durum

| Alan | Durum | Kanıt |
|---|---|---|
| Proje ve Stage 23 altyapı incelemesi | **PASS** | `ANALYSIS_REPORT.md` |
| Suite OFF / Chunk ON profilleri (disk) | **PASS** | `PROFILE_REPORT.md`, `profile_report.json` |
| Sabit dünya (seed 24012026, cheats açık) | **PASS (dosya kontrolü)** | `world/Stage24Base.zip` |
| Deterministik rota datapack'i | **PASS (dedicated sunucu yükleme)** | `results/dedicated_server_smoke/` |
| Chunk rebuild ölçüm kancası (yalnız ölçüm) | **PASS (derleme + JVM bytecode testi)** | `MIXIN_REPORT.md` |
| Build ve testler | **PASS** | `./gradlew` BUILD SUCCESSFUL; common 51/51, v1_21_11 8/8 |
| CSV dışa aktarma aracı | **PASS (5 sentetik self-test)** | `export_results.py --self-test` |
| CSV analiz / rapor aracı | **PASS (7 sentetik self-test + boş CSV NOT TESTED)** | `analyze_performance.py --self-test` |
| Dedicated 1.21.11 sunucu smoke | **PASS (tek koşu, istemci değil)** | `results/dedicated_server_smoke/` |
| Android FPS, 1% low, P95/P99, GC, heap | **NOT TESTED** | Cihaz yok |
| Android chunk rebuild süreleri | **NOT TESTED** | Cihaz yok |
| Kamera dönüşü / yeni chunk / keşif (cihaz) | **NOT TESTED** | Cihaz yok |
| Kayıt AÇIK / KAPALI (cihaz) | **NOT TESTED** | Cihaz yok; ayrı CSV'ler |
| İstemci Mixin runtime doğrulaması | **NOT TESTED** | Cihaz yok |

## Hızlı başlangıç

1. `profiles/mc1.21.11/suite-off` ve `profiles/mc1.21.11/chunk-on` klasörlerini iki ayrı
   1.21.11 Fabric instance'ına uygula. Her ikisinde de yalnız Fabric API + Secco Suite
   olmalı; Sodium/Sedium/Embeddium kurma.
2. `world/Stage24Base.zip` dosyasını instance'ın `saves/` klasörüne çıkar
   (`saves/Stage24Base`). Her koşudan önce bu temiz dünyayı geri yükle.
3. Oyun içi: `/function secco24:setup`, sonra senaryo fonksiyonu
   (`start_camera`, `start_chunkload`, `start_explore`). 60 s ısınma, `/seccobench start`,
   120 s yakalama, `/seccobench stop`, `/function secco24:stop`.
4. Her senaryo × koşul × kayıt durumu için en az 3 koşu yap. Kayıt KAPALI ve AÇIK
   koşuları ayrı CSV'lere yaz.
5. Cihazdan verileri `collect_android_logs.sh` ile çek; her koşu için
   `export_results.py` ile satır ekle; `analyze_performance.py` ile rapor üret.

Ayrıntılı adımlar, ayarlar, rota ve komutlar: `TEST_PROTOCOL_TR.md`.

## Dosyalar

- `TEST_PROTOCOL_TR.md`: cihaz protokolü, dünya ayarları, senaryolar, komutlar
- `PROFILE_REPORT.md` / `profile_report.json`: profil ve dünya doğrulaması
- `ANALYSIS_REPORT.md`: incelenen altyapı, eksikler, yapılan minimum eklemeler
- `PERFORMANCE_REPORT.md`: metrik durumları (hepsi cihazda NOT TESTED)
- `MIXIN_REPORT.md`: `MixinSectionBuilder` ölçüm kancası ve doğrulama
- `validation_report.json`: makine okunur özet
- `profiles/mc1.21.11/{suite-off,chunk-on}/`: mod, config, datapack, `profile.json`
- `world/Stage24Base.zip`: sabit dünya (seed 24012026, cheats açık, datapack dahil)
- `datapacks/`: Stage 24 datapack kaynağı ve `secco_stage24-mc1.21.11.zip`
- `jars/`: 1.21.11 Fabric API + Stage 24 ölçüm kancalı Secco Suite JAR
- `collect_android_logs.sh`, `export_results.py`, `analyze_performance.py`
- `results-template.csv`, `results_client_rec_off.csv`, `results_client_rec_on.csv`
- `results/`: self-test/boş CSV NOT TESTED raporları, dedicated sunucu smoke logları
- `SHA256SUMS.txt`: dosya özetleri

## Sınırlar

- Stage 24 bir optimizasyon eklemez. Stage 23 Chunk Occlusion kodu ve Particle Optimization
  algoritması değiştirilmedi. Secco Renderer, Sedium, Sodium dosyalarına dokunulmadı.
- Chunk rebuild ölçüm kancası her iki profilde de aynı şekilde çalışır; yalnız benchmark
  oturumu aktifken süre kaydeder ve oyun davranışını/render sonucunu değiştirmez.
- Kayıt AÇIK/KAPALI algılama güvenilir değildir; koşular elle ayrılır.
- Dedicated sunucu istemci renderer'ını çalıştırmaz; oradaki chunk rebuild sayısı 0 beklenir
  ve performans kanıtı sayılmaz.
