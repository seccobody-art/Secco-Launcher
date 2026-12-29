# Stage 17 - Android Gerçek Cihaz Test Kiti

Hedef cihaz: Samsung Galaxy A23 4G (Snapdragon 680, Adreno 610, 4 GB RAM, Android 14).

Bu kit yalnızca test hazırlığıdır. Mod kodu, particle optimizasyon algoritması, Secco Renderer, Sedium ve Sodium dosyaları değiştirilmedi. Bu kit ile henüz gerçek cihaz testi yapılmadı; tüm cihaz testleri **NOT TESTED** durumundadır.

## 1. Kit içeriği

- `jars/secco-suite-mc1.20.1-0.1.0.jar` - Minecraft 1.20.1 için test JAR'ı
- `jars/secco-suite-mc1.21.1-0.1.0.jar` - Minecraft 1.21.1 için test JAR'ı
- `SHA256SUMS.txt` - JAR SHA-256 değerleri
- `profiles/particle-on/config.properties` - Particle Optimization açık test profili
- `profiles/particle-off/config.properties` - Particle Optimization kapalı (vanilla particle yolu) kontrol profili
- `datapacks/mc1.20.1/secco_test/` ve `datapacks/mc1.21.1/secco_test/` - deterministik particle/emitter test sahneleri
- `datapacks/secco_test-mc1.20.1.zip`, `datapacks/secco_test-mc1.21.1.zip` - aynı datapack'lerin kurulmaya hazır zip halleri
- `results-template.csv` - sonuç kayıt tablosu

JAR'lar Fabric mod JAR'ıdır. Fabric Loader `>=0.15.0` ve Minecraft sürümüne uygun Fabric API gerekir. JAR içinde MixinExtras yoktur.

## 2. Kesin sınırlar

- Secco Renderer, Sedium ve Sodium dosyalarına dokunma.
- Test sırasında launcher renderer ayarını (GL4ES/Zink/VirGL vb.), çözünürlüğü, GUI scale'i veya grafik ayarlarını değiştirme.
- Aynı sürüm için yalnızca bir Secco JAR'ı kur. 1.20.1 ve 1.21.1 JAR'larını karıştırma.
- Benchmark koşuları sırasında başka mod kullanma. Lithium, ModernFix ve FerriteCore yalnızca çakışma testinde kurulur.
- Benchmark sırasında HUD görünür kalsın (F1 ile gizleme). Sohbet/menü açma; sadece testi başlatmak ve durdurmak için aç.
- Yeni optimizasyon veya mod kodu geliştirme.

## 3. Cihaz ve launcher kaydı

Her testten önce kaydet:

- Cihaz modeli: `adb shell getprop ro.product.model` (örnek: SM-A235F)
- Android sürümü: `adb shell getprop ro.build.version.release`
- SDK: `adb shell getprop ro.build.version.sdk`
- ABI: `adb shell getprop ro.product.cpu.abi`
- Donanım/SoC: `adb shell getprop ro.hardware`, `adb shell getprop ro.soc.model`
- Launcher adı ve sürümü
- Launcher içindeki Java/JRE sürümü
- Launcher renderer ayarı (değiştirmeden kaydet)
- Ayrılan bellek (MB), ekran çözünürlüğü, Minecraft grafik ayarları

Testten önce uçak modunu aç, arka plan uygulamalarını kapat, ekran parlaklığını sabitle, pil seviyesini %50 üzerine getir. Cihaz sıcaklığını kaydet (`adb shell dumpsys battery`). Her koşu arasında en az 2 dakika bekle.

## 4. Kurulum

1. Oyunu kapat.
2. Eski Secco JAR'ını `<instance>/mods/` klasöründen kaldır.
3. Minecraft 1.20.1 için `jars/secco-suite-mc1.20.1-0.1.0.jar` dosyasını, Minecraft 1.21.1 için `jars/secco-suite-mc1.21.1-0.1.0.jar` dosyasını `mods/` klasörüne kopyala.
4. Sürüme uygun Fabric API JAR'ının `mods/` içinde olduğunu doğrula.
5. `<instance>/config/secco-suite/` klasörünü oluştur.
6. Mevcut `config.properties` dosyasını yedekle ve test profilini kopyala:
   - Açık test: `profiles/particle-on/config.properties` -> `<instance>/config/secco-suite/config.properties`
   - Kapalı kontrol: `profiles/particle-off/config.properties` -> `<instance>/config/secco-suite/config.properties`
7. Varsa `<instance>/config/secco-suite/safe-mode.properties` dosyasını sil veya oyun içinde `/seccobench safe-mode reset` çalıştır. Safe mode açıksa optimizasyon modülleri çalışmaz.
8. Eski `config/secco-suite/benchmark/` ve `logs/secco-suite/` içeriğini arşivle veya temizle.

Not: `particle-on` profilinde `particle` açıktır; diğer optimizasyon modülleri (`world`, `smooth`, `memory`, `entity`, `logic`) iki profilde de kapalıdır. Böylece iki profil arasındaki tek fark particle optimizasyonudur. `diagnostics` ve `benchmark` altyapısı iki profilde de açıktır.

## 5. Test dünyası ve ayarlar

Her iki sürüm için ayrı, aynı koşullarda bir test dünyası hazırla:

- Dünya türü: Superflat, seed `12345`, cheats açık.
- Grafik: Fancy, Render Distance `6` chunk, Simulation Distance `6` chunk, Smooth Lighting açık, Clouds kapalı, Particles `All`.
- FPS sınırı/VSync: iki profilde aynı olsun; ayarı kaydet.
- GUI scale: sabit ve iki profilde aynı.
- Oyun içi komutlarla ortamı sabitle (her koşudan önce veya dünya açılışında):

```mcfunction
/gamemode survival @s
/tp @s 0 -60 0 0 20
/time set 6000
/weather clear
/gamerule doDaylightCycle false
/gamerule doWeatherCycle false
/gamerule doMobSpawning false
/gamerule doFireTick false
/gamerule randomTickSpeed 0
/difficulty peaceful
/kill @e[type=!player]
```

Oyuncu koşu boyunca hareket etmemeli ve kamerayı çevirmemelidir.

## 6. Test datapack'i

Datapack, particle ve emitter sahnelerini oyun içi komutlarla tekrarlanabilir yapar.

- 1.20.1: `datapacks/secco_test-mc1.20.1.zip` dosyasını `<world>/datapacks/` klasörüne kopyala.
- 1.21.1: `datapacks/secco_test-mc1.21.1.zip` dosyasını `<world>/datapacks/` klasörüne kopyala.

Alternatif olarak ilgili `secco_test` klasörünü `<world>/datapacks/` içine kopyalayabilirsin. Sonra dünyaya gir ve `/reload` çalıştır. Sohbette `[Secco] Test datapack loaded...` mesajı görünmelidir.

Datapack içindeki `secco_test:tick` fonksiyonu şu modları kullanır:

```mcfunction
/scoreboard players set #mode secco_test 0
/scoreboard players set #mode secco_test 1
/scoreboard players set #mode secco_test 2
/scoreboard players set #mode secco_test 3
```

- `0`: particle üretimi kapalı.
- `1`: normal particle sahnesi. Her tick 80 flame particle üretir.
- `2`: emitter ömrü sahnesi. Her 10 tick'te totem kullanımı tetiklenir; her `EmitterParticle` 30 tick yaşar ve ölür. Böylece aynı anda yaklaşık 3 emitter bulunur ve emitter silme yolu her tick çalışır.
- `3`: yoğun sahne. Her tick 80 flame + 60 smoke particle üretir; her 5 tick'te totem emitter tetiklenir. Aynı anda yaklaşık 6 emitter bulunur.

Not: Totem kullanımı vanilla istemcide `ParticleManager.addEmitter` çağrısını tetikler ve `newEmitterParticles` kuyruğunu kullanır. Bu yol, optimizasyonun değiştirdiği tek particle yoludur. Datapack komutları bu ortamda Minecraft çalıştırılmadan hazırlandı; cihazda ilk açılışta `/reload` ve `tellraw` mesajı ile doğrulanmalıdır.

## 7. Test matrisi

Her Minecraft sürümü (1.20.1 ve 1.21.1) için ayrı ayrı uygula.

### A. Ölçüm koşusu düzeni

Her profil (`particle-off` ve `particle-on`) ve her sahne için:

1. Dünyaya gir, sabit konuma gel, HUD görünür olsun.
2. Sahneler arasında `/scoreboard players set #mode secco_test 0` yapıp 5 saniye bekle.
3. İlgili modu seç (`1`, `2` veya `3`).
4. 60 saniye ısınma yap, sonra `/seccobench stop` ile raporu arşivle veya oturumu sıfırlamak için beklemeden yeni oturum başlat.
5. `/seccobench start` çalıştır.
6. 120 saniye boyunca oyunu açık ve sabit tut. Sohbet/menü açma.
7. 120 saniye sonunda `/seccobench stop` çalıştır. Rapor dosyası `<instance>/config/secco-suite/benchmark/report-*.json` olarak yazılır.
8. Koşuyu en az 3 kez tekrarla. Profil sırasını dönüşümlü yap (OFF, ON, OFF, ON, ...). Her koşu arasında 2 dakika bekle.
9. Rapor dosyalarını koşu adıyla kopyala; örnek: `mc1.20.1_off_mode2_run1.json`.

### B. Kontrol listesi

| No | Test | Nasıl | Başarı kriteri | Durum |
|---|---|---|---|---|
| 1 | Modül açık normal particle (1.20.1 / 1.21.1) | `particle-on`, mode 1 | Çökme yok; particle görünümü `particle-off` ile aynı; rapor JSON yazıldı; `/seccobench modules` içinde `particle \| ENABLED` | NOT TESTED |
| 2 | Yoğun particle + emitter | `particle-on`, mode 3 | Çökme yok; particle/emitter davranışı bozulmadı; rapor yazıldı | NOT TESTED |
| 3 | Emitter ömrü sonu | `particle-on`, mode 2 | Emitter'ler ölünce kuyruktan çıkar; particle davranışı vanilla ile aynı; rapor yazıldı | NOT TESTED |
| 4 | Reentrant tick / exception güvenliği (gerçek runtime) | Vanilla komutlarıyla tetiklenemez; ayrı test modu gerekir | Gerçek runtime kanıtı | NOT TESTED |
| 5 | Modül kapalı vanilla davranışı | `particle-off`, mode 1/2/3 | `/seccobench modules` içinde `particle \| DISABLED_CONFIG`; davranış vanilla; rapor yazıldı | NOT TESTED |
| 6 | Lithium / ModernFix / FerriteCore çakışma engeli | `particle-on` profili + ilgili modu kur | `/seccobench modules` içinde `particle \| DISABLED_CONFLICT`; modül çalışmaz; loglar kaydedildi | NOT TESTED |
| 7 | Uzun süreli bellek / referans sızıntısı | mode 2 veya 3 ile 20-30 dakika; 5 saniyelik snapshot'lar | Isınma sonrası heap/RSS kalıcı ve sürekli artmıyor; mode 0'a dönünce particle'lar temizleniyor | NOT TESTED |
| 8 | Android log ve sonuç dışa aktarma | Bölüm 9'daki dosyaları kopyala | JSON ve JSONL dosyaları eksiksiz açılıyor | NOT TESTED |

### C. Vanilla ve Secco karşılaştırması

Aynı dünya, aynı ayarlar, aynı sıcaklık/koşullar için üç tür koşu yap:

- **Gerçek vanilla (opsiyonel davranış kontrolü):** Secco JAR'ı `mods/` içinden kaldır, aynı dünyada mode 1/2/3 çalıştır. Secco raporu üretilmez; FPS için launcher FPS sayacı veya Android ekran/FPS aracını kullan. Bu koşu Secco'nun particle görünümünü değiştirmediğini kontrol eder.
- **Kontrol (Particle OFF):** Secco kurulu, `particle-off` profili. Bu, vanilla particle yolu ve Secco ölçüm aracı aynı koşullarda çalışır.
- **Secco (Particle ON):** Secco kurulu, `particle-on` profili.

Ana sayısal karşılaştırma **Particle OFF vs Particle ON** arasında aynı Secco rapor ölçümleriyle yapılır. İki profil de aynı JAR, aynı dünya, aynı ayarlar ve aynı datapack ile çalışır. Gerçek vanilla koşusu ayrıca görsel davranış ve FPS kontrolü için kullanılır.

## 8. Ölçümlerin alınması

### Secco raporundaki alanlar

Her `report-*.json` dosyası şunları içerir:

- `session.avg_fps` - ortalama FPS
- `session.low_1_percent_fps` - 1% low FPS
- `session.frametime_ms.avg`, `p50`, `p95`, `p99`, `max` - frametime (ms)
- `session.hitch.gt50ms`, `gt100ms` - hitch sayıları
- `session.gc.count_delta`, `time_ms_delta`, `total_count`, `total_time_ms` - GC
- `session.memory.heap_used_kb`, `heap_committed_kb`, `heap_max_kb`, `rss_kb`, `hwm_kb`, `threads` - bellek
- `session.server_ticks` ve `session.client_ticks` - sunucu/istemci tick süreleri
- `modules` - hangi modüllerin aktif olduğu (profil doğrulaması)
- `environment` - Minecraft sürümü, Fabric Loader/API, Java, OS/arch, android bayrağı, mod listesi

Sınırlar:
- Frametime yüzdelikleri en fazla 8192 örnek tutan ring buffer'dan hesaplanır; `avg_fps` tüm oturumu kapsar. 120 saniyelik koşuda yüksek FPS'de (yaklaşık 68 FPS üzeri) yüzdelikler son 8192 kareyi kapsar. Bunu not et.
- Secco raporu **allocation rate alanı içermez**. Bu Stage 17'de kod değişikliği yapılmadan kapatılmadı.
- Android'de `ManagementFactory` GC sayaçları 0 veya -1 dönebilir. Rapordaki `gc` değeri kaynak olarak not edilmeli; gerekirse `adb logcat -s art` ile çapraz kontrol yapılmalı.

### Allocation rate ölçümü (ayrı koşu)

Allocation rate için aynı sahnede ayrı bir koşu yap:

1. Android Studio Memory Profiler ile cihaza bağlan (USB debugging açık).
2. `particle-off` profiliyle mode 2 sahnesini 60 saniye kaydet; allocation rate (MB/s) ve GC olaylarını kaydet.
3. Aynı işlemi `particle-on` profiliyle tekrarla.
4. Profiler koşusunun FPS/frametime ölçümü için kullanılmayacağını unutma; profiler ek yük getirir.
5. Sonuçları `results-template.csv` dosyasına `allocation_rate_mb_s` ve `allocation_source` alanlarıyla yaz.

Android Studio Profiler yoksa: `adb shell dumpsys meminfo <pid>` ile bellek değişimini kaydet, `adb shell logcat -s art` ile GC loglarını topla; allocation rate için bu ölçümlerin sınırlı olduğunu not et ve sonucu INCONCLUSIVE işaretle.

## 9. Log ve sonuç dışa aktarma

Oyun içi dosyalar (instance klasörüne göre):

- `<instance>/config/secco-suite/config.properties`
- `<instance>/config/secco-suite/benchmark/report-*.json`
- `<instance>/logs/secco-suite/secco-suite.log` ve `.old`
- `<instance>/logs/latest.log`
- `<instance>/crash-reports/` (varsa)

Android'de instance klasörü launcher'a göre değişir. Örnekler:
- `/storage/emulated/0/Android/data/<launcher_package>/files/...`
- `/storage/emulated/0/FCL/.minecraft/...`
- `/storage/emulated/0/PojavLauncher/...`

Dosyaları cihazdaki dosya yöneticisiyle paylaşılan klasöre kopyala veya USB ile dışa aktar. `adb` erişimi varsa:

```bash
adb shell dumpsys meminfo <pid> > meminfo.txt
adb logcat -d -s art > art-gc.log
adb shell getprop > props.txt
# Örnek pull; gerçek instance yolunu launcher'a göre değiştir:
adb pull "/storage/emulated/0/.../config/secco-suite/benchmark" ./results/benchmark
adb pull "/storage/emulated/0/.../logs/secco-suite" ./results/secco-logs
adb pull "/storage/emulated/0/.../logs/latest.log" ./results/latest.log
```

Her koşu klasörüne şunları koy:
- `report-*.json`
- `secco-suite.log`
- `latest.log`
- `device-info.txt`
- `allocation-profiler-notu.txt` (veya ekran görüntüsü)
- `results-template.csv` satırı

Örnek klasör adı: `results/mc1.20.1/off_mode2_run1/`.

## 10. Loglama ve dışa aktarma kontrol sonucu

Kod incelemesiyle yapılan statik kontrol (gerçek cihazda doğrulanmadı):

- Diagnostik log: JSONL, döndürmeli (rotasyonlu), UTF-8. `logs/secco-suite/secco-suite.log` yoluna yazar.
- Benchmark raporu: JSON, `config/secco-suite/benchmark/report-*.json` yoluna yazar.
- Android algılama: `/system/build.prop` varsa `android=true` olarak rapora yazılır.
- Bellek: `/proc/self/status` üzerinden RSS/HWM/thread okuyabilir; `/proc` erişimi Android'de kısıtlıysa -1 sentinel oluşur.
- GC: `ManagementFactory` üzerinden okunur; ART'de sayaç desteği cihazda doğrulanmalıdır.
- Allocation rate rapor alanı yoktur (yukarıdaki ayrı profiler yöntemi gerekir).
- Renderer'a müdahale yoktur; mevcut `HudRenderCallback` yalnızca kare zamanı kaydı için kullanılır.

Bu kontrol sonuçları **statik inceleme PASS**'tir; gerçek cihazda log dışa aktarma **NOT TESTED**'dır.

## 11. Sonuç durumları

- **PASS**: Yalnızca gerçek cihazda çalıştırılan ve başarı kriteri gözlenen test.
- **FAIL**: Çökme, yanlış davranış veya ölçüm/rapor hatası gözlenen test.
- **INCONCLUSIVE**: Veri gürültülü, eksik veya karşılaştırma koşulları eşit değil.
- **NOT TESTED**: Cihazda henüz çalıştırılmayan test.

Bu kit teslim edildiğinde gerçek cihaz testlerinin tamamı **NOT TESTED**'dır. PASS yazmak için cihazda gözlem ve kayıt zorunludur.
