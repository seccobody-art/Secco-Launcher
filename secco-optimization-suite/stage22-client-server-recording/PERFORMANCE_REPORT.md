# Stage 22 - Performance Report (Client / Integrated Server / Recording)

Hedef cihaz: Samsung Galaxy A23 4G, Snapdragon 680, Adreno 610, 4 GB RAM, Android 14,
Minecraft 1.21.11 Fabric.

**Android cihaz durumu: NOT TESTED.** Bu ortamda Android cihaz, `adb`, emulator/system
image ve `/dev/kvm` yoktur. Aşağıdaki senaryolarda cihaz FPS/frametime/GC/RSS/kayıt verisi
yoktur. Stage 22'de eklenen kanca optimizasyonunun JVM harness sonuçları
`OPTIMIZATION_REPORT.md` içindedir; bunlar FPS kazancı ya da cihaz kanıtı değildir.

## Senaryo durumları

| # | Senaryo | Durum | Kanıt |
|---|---|---|---|
| 1 | Tek oyunculu dünya, kayıt KAPALI | **NOT TESTED** | Cihaz yok; `results_client_rec_off.csv` boş |
| 2 | Tek oyunculu dünya, kayıt AÇIK | **NOT TESTED** | Cihaz yok; `results_client_rec_on.csv` boş |
| 3 | Sunucu, kayıt KAPALI | **Kısmi PASS (yalnız 1.21.11 dedicated sunucu, Linux JVM, 1 koşu) / Android NOT TESTED** | `results/server_*` |
| 4 | Sunucu, kayıt AÇIK | **NOT TESTED** | Dedicated sunucuda ekran/kayıt yok; Android cihaz ölçümü yok |

Sunucu karşılaştırması (`suite-off` vs `suite-on`) tek koşu olduğu için performans
açısından **INCONCLUSIVE**'dır; aşağıdaki değerler sadece gözlemdir.

## Ekran kaydı algılama

Ekran kaydını başka bir uygulama `MediaProjection` ile yapar. Mod bunun iç durumuna
güvenilir biçimde erişemez. Stage 22 kayıt algılama eklemedi ve kayıt sürecine erişim
varsaymıyor. REC OFF / REC ON koşuları test sırasında elle ayrılır.

## Ölçülecek metrikler (REC OFF ve REC ON ayrı ayrı)

- Ortalama FPS: `session.avg_fps`
- 1% low: `session.low_1_percent_fps`
- P95 / P99 frametime: `session.frametime_ms.p95/p99`
- GC pause sayısı/süresi: `session.gc.count_delta / time_ms_delta` (tek başına pause
  dağılımı için ayrıca `adb logcat -s art` veya `logcat -b all -d`)
- Allocation hızı: Android Studio Memory Profiler veya Perfetto (ayrı koşu; FPS koşusuna
  karıştırılmaz)
- Java heap: `session.memory.heap_used_kb / heap_max_kb`
- Process RSS: `session.memory.rss_kb`, `hwm_kb`; ayrıca `adb shell dumpsys meminfo <paket>`
- Integrated server tick: `server_ticks.avg_ms / p50_ms / p95_ms / p99_ms / max_ms`
- Takılma: `session.hitch.gt50ms / gt100ms`, `frametime_ms.max`

## Cihaz protokolü (Android)

Koşullar (her senaryo ve kayıt durumu için ayrı): **vanilla** (Secco yok), **suite-off**
(Secco var, 6 optimizasyon modülü kapalı), **suite-on** (varsayılan modüller açık).
Datapack sahneleri `stage20-android-client-validation` (`secco_test`) ile aynıdır.

- Aynı dünya (Superflat, seed 12345), sabit konum `/tp @s 0 -60 0 0 20`,
  `/time set 6000`, açık hava, peaceful, hareketsiz oyuncu.
- Aynı grafik ayarları (Fancy, Render Distance 6, Simulation Distance 6, Clouds off,
  Particles All), aynı launcher renderer, GUI scale ve kayıt uygulaması (çözünürlük,
  bitrate, fps sabit; örn. 720p30).
- Her koşu: 60 s ısınma, `/seccobench start`, 120 s yakalama, `/seccobench stop`.
- Her koşul×senaryo için en az **3 koşu**, koşul sırası dönüşümlü, koşular arası ≥2 dk.
- Pil %, sıcaklık, arka plan uygulamaları kaydedilir; aynı parmak izi zorunludur.
- REC OFF ve REC ON koşularında kayıt uygulamasının dışında hiçbir şey değişmez.

Sonuçları CSV'lere yaz:

- Tek oyunculu, kayıt kapalı: `results_client_rec_off.csv`
- Tek oyunculu, kayıt açık: `results_client_rec_on.csv`
- Sunucu (istemci/entegre veya LAN), kayıt kapalı: `results_server_rec_off.csv`
- Sunucu, kayıt açık: `results_server_rec_on.csv`

Sonra:

```bash
python3 analyze_performance.py --csv results_client_rec_off.csv
```

Boş CSV **NOT TESTED**, 3'ten az koşu veya farklı parmak izi **INCONCLUSIVE** döner.
Script tek koşudan hız kazancı iddiası üretmez.

### Bellek / kapanma teşhisi komutları

```bash
adb logcat -b all -d > logcat_all.txt
grep -E "lmkd|lowmemorykiller|am_kill|am_anr|Killing|FATAL EXCEPTION|OutOfMemory|Fatal signal|DEBUG" logcat_all.txt
adb shell dumpsys meminfo <launcher_package> > meminfo.txt
adb shell dumpsys battery > battery.txt
adb shell dumpsys thermalservice > thermal.txt 2>/dev/null
```

Ayrıca oyun klasöründen `latest.log`, `logs/secco-suite/secco-suite.log`,
`config/secco-suite/benchmark/report-*.json`, `crash-reports/` ve varsa `hs_err_pid*.log`
toplanır. Android süreç öldürmesi (`lmkd`/`am_kill`, Java trace yok), OOM
(`java.lang.OutOfMemoryError`), native crash (`Fatal signal`, tombstone, `hs_err`) ve ANR
ayrı ayrı raporlanır. `stage20-android-client-validation/collect_android_logs.sh` ve
`verify_client_log.py` aynı cihaz düzeninde kullanılabilir.

Kayıt açıkken düşüşün kaynağı `ANALYSIS_REPORT.md` bölüm Aşama 2'deki ayrımla yorumlanır:
GC/allocation/heat/server tick/frametime birlikte okunur. Cihaz verisi olmadan bu
ayrım **INCONCLUSIVE**'dır.

## Dedicated 1.21.11 sunucu testi (bu ortamda yapıldı)

Ortam: Linux amd64, 4 vCPU, JDK 21.0.13.1, `-Xmx1500M`, Minecraft 1.21.11 + Fabric Loader
0.20.1 + Fabric API 0.141.7+1.21.11, aynı dünya kopyası, ekran yok, oyuncu yok.
Her koşuya `/seccobench start`, 45 s, `/seccobench stop`, `stop` gönderildi. Stage 22
1.21.11 JAR'ı `mods/` içine kopyalandı; sunucu dizini `scratchpad/fabric-server-1.21.11-stage22`.

| Koşul | Açılış/kapanış | Tick sayısı (45 s) | Tick avg ms | p50 | p95 | p99 | max | GC delta | Heap used KB | RSS KB | Modül durumu |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| vanilla (mod yok) | PASS (exit 0, `Done`/`Stopping`, seccobench yok) | — | — | — | — | — | — | — | — | — | — |
| suite-off | PASS (exit 0) | 899 | 0.501 | 0.381 | 1.031 | 1.723 | 6.351 | 0 | 220316 | 812496 | 6 optimizasyon modülü DISABLED_CONFIG |
| suite-on | PASS (exit 0) | 899 | 0.516 | 0.401 | 1.118 | 1.948 | 4.201 | 0 | 241613 | 912888 | 8 modül ENABLED |

Notlar:

- Her iki Suite koşusunda da 45 s'de 899 tick (~19.98 TPS) ve 0 GC farkı görüldü.
- suite-on ve suite-off tek koşu, boş/idle dünya ve farklı ısınma sırasıdır; aradaki
  farklar (avg 0.516 vs 0.501 ms, heap/RSS) ölçüm gürültüsü ve ilk koşu etkisiyle
  açıklanabilir. **Performans karşılaştırması: INCONCLUSIVE.** Hız kazancı iddiası yoktur.
- Bu test istemci testi değildir; istemci render, entegre sunucu paylaşımı, kayıt ve
  Android davranışı kanıtlanmaz.
- Ayrıntı: `results/server_suite_on/`, `results/server_suite_off/`,
  `results/server_vanilla/` (console + latest.log + server_report_1.json).
