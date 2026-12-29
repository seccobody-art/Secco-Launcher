# Stage 18 - Test Environment Isolation

Bu klasör yalnızca yeni, izole test profillerini ve doğrulama betiklerini içerir. Mevcut 157 modlu profil, Secco Renderer ayarları, Sedium ve Sodium dosyaları değiştirilmedi.

Önemli not: İncelenen `stdout.log` ve `stderr.log` dosyaları bu çalışma klasöründe yoktu. Sürüm ve mod sayısı bulguları kullanıcı raporundan alındı. Bu klasördeki yerel loglar yalnızca 1.20.1 ve 1.21.1 içindir.

## 1. Mevcut launcher ve test profili incelemesi

- Launcher oyun dizinini `PathManager.DIR_GAME` (`files/games`) altında tutar. Sürüm/instance klasörleri `getVersionsHome()` ile `<game_home>/versions/<profil_adi>` yolunda bulunur (`GamePathHome.kt`).
- Secco Suite ayarı `<instance>/config/secco-suite/config.properties` dosyasındadır (`SeccoSuiteConfig.kt`).
- `module.particle.enabled` satırı yoksa launcher bunu **açık** kabul eder. Bu yüzden Vanilla profilinde Secco Suite JAR'ı ve config klasörü bulunmamalıdır.
- Stage 17 kiti yalnızca iki `config.properties` örneği içeriyordu; tam instance profili değildi. Stage 18 bu altı profili ayrı klasörler olarak oluşturur.
- Mevcut 157 modlu profil bu klasörde bulunmadı ve ona hiçbir işlem yapılmadı.

## 2. Sürüm doğrulaması

- `secco-suite-mc1.20.1-0.1.0.jar` içindeki `fabric.mod.json`: `depends.minecraft = 1.20.1`.
- `secco-suite-mc1.21.1-0.1.0.jar` içindeki `fabric.mod.json`: `depends.minecraft = 1.21.1`.
- Suite yalnızca Minecraft **1.20.1** ve **1.21.1** destekler. **1.21.11** desteklenmez. 1.21.11 loglarında suite yüklenmiş olamaz; Fabric uyumsuz mod hatası verir.
- Kullanıcı raporuna göre incelenen loglarda Minecraft 1.21.11 ve 157 mod var. Bu koşu Secco Suite testi için **yanlış sürüm** ve kirli ortamdır. Değerlendirme: **FAIL** (1.21.11 Secco Suite testi geçersiz).

## 3. Oluşturulan izole profiller

Kök: `secco-optimization-suite/stage18-isolated-profiles/`

| Profil | Minecraft | Modlar (`mods/`) | Secco config |
|---|---|---|---|
| `mc1.20.1/vanilla` | 1.20.1 | Yok (sadece Fabric Loader) | Yok |
| `mc1.20.1/particle-off` | 1.20.1 | Fabric API 0.92.13+1.20.1, Secco Suite 0.1.0 | `module.particle.enabled=false` |
| `mc1.20.1/particle-on` | 1.20.1 | Fabric API 0.92.13+1.20.1, Secco Suite 0.1.0 | `module.particle.enabled=true` |
| `mc1.21.1/vanilla` | 1.21.1 | Yok (sadece Fabric Loader) | Yok |
| `mc1.21.1/particle-off` | 1.21.1 | Fabric API 0.116.19+1.21.1, Secco Suite 0.1.0 | `module.particle.enabled=false` |
| `mc1.21.1/particle-on` | 1.21.1 | Fabric API 0.116.19+1.21.1, Secco Suite 0.1.0 | `module.particle.enabled=true` |

Her profil ayrıca kendi `datapacks/` kopyasını, `logs/` klasörünü ve `profile.json` açıklamasını içerir. Hedef Fabric Loader sürümü **0.20.1** (en az 0.15.0). Fabric Loader mod JAR'ı değildir; launcher sürüm profilinde seçilir.

OFF ve ON profilleri yalnızca `module.particle.enabled` değerinde farklıdır (yorum satırı farkı davranışı değiştirmez). Diğer tüm modüller (`world`, `smooth`, `memory`, `entity`, `logic`) iki profilde de kapalıdır. `diagnostics` ve `benchmark` altyapısı iki profilde de açıktır.

## 4. Otomatik rapor ve doğrulama

```bash
python3 secco-optimization-suite/stage18-isolated-profiles/report_profiles.py
python3 secco-optimization-suite/stage18-isolated-profiles/verify_suite_log.py \
  --profile secco-optimization-suite/stage18-isolated-profiles/mc1.20.1/particle-on \
  <log_dosyasi>
```

- `report_profiles.py` mod listesini, sürümleri, SHA-256 değerlerini, particle ayarını ve izolasyon kontrollerini yapar. Çıktılar: `PROFILE_REPORT.md`, `profile_report.json`, `profile_manifest.sha256`.
- `verify_suite_log.py` logdan Minecraft sürümünü, Fabric Loader sürümünü, `secco-suite 0.1.0` mod satırını ve `[SeccoSuite] ... core initialized` satırını kontrol eder.

Yerel mevcut log doğrulaması (`suite_load_verification.json`):

| Log | Minecraft | Fabric Loader | Suite mod satırı | Init satırı | Durum |
|---|---|---|---|---|---|
| `scratchpad/fabric-server-1.20.1/logs/latest.log` | 1.20.1 | 0.20.1 | `secco-suite 0.1.0` | `mc=1.20.1` | PASS |
| `scratchpad/fabric-server-1.21.1/logs/latest.log` | 1.21.1 | 0.20.1 | `secco-suite 0.1.0` | `mc=1.21.1` | PASS |

Not: `scratchpad/stage13/run20` ve `run21` geliştirme istemci loglarında `secco-suite 0.1.0` mod listesinde görünür, fakat erken kesildiği için init satırı yoktur. Bu loglar suite JAR keşfi için kanıt, tam başlatma için INCONCLUSIVE sayılır. Yeni izole profillerin cihaz üstü log doğrulaması henüz yapılmadı: **NOT TESTED**.

## 5. Cihazda kullanım

1. Launcher'da yeni bir Fabric 1.20.1 veya 1.21.1 instance oluştur; her test için ayrı instance kullan.
2. İlgili profil klasörünün `mods/`, `config/`, `datapacks/` içeriğini o instance'ın kendi klasörüne kopyala. 157 modlu profili kopyalama veya değiştirme.
3. `datapacks/secco_test-mc*.zip` dosyasını test dünyasının `datapacks/` klasörüne koy.
4. Secco Renderer ayarını değiştirme; mevcut ayarı kaydet.
5. Oyunu başlat, logda `Loading Minecraft <sürüm> with Fabric Loader ...` ve `secco-suite 0.1.0` satırlarını gör. Ardından `verify_suite_log.py` ile doğrula.

## 6. Durum tablosu

| No | Görev | Durum |
|---|---|---|
| 1 | Suite testinin doğru Minecraft sürümünde olması | **FAIL** (raporlanan log 1.21.11; suite 1.20.1/1.21.1 destekler) |
| 2 | 1.20.1 ve 1.21.1 ayrı temiz profiller | **PASS** (disk üzerinde doğrulandı) |
| 3 | Yalnızca Fabric Loader ve gerekli test bileşenleri | **PASS** (statik envanter); cihazda **NOT TESTED** |
| 4 | Renderer yapılandırmasına dokunmama | **PASS** (repo ve renderer dosyaları değişmedi) |
| 5 | Suite JAR log üzerinden yüklendi doğrulaması | Mevcut 1.20.1/1.21.1 logları **PASS**; yeni cihaz profilleri **NOT TESTED** |
| 6 | 157 modlu profili değiştirmeme/silmeme | **PASS** (klasörde yok, işlem yapılmadı) |
| 7 | Vanilla / OFF / ON izolasyonu | **PASS** (ayrı klasör, ayrı mod, ayrı config, bağlantı yok); cihaz **NOT TESTED** |
| 8 | Otomatik mod listesi ve sürüm raporu | **PASS** (`report_profiles.py` çalıştı, `overall: PASS`) |

Cihaz üzerinde gerçek çalıştırma, FPS ölçümü veya yeni optimizasyon yapılmadı.
