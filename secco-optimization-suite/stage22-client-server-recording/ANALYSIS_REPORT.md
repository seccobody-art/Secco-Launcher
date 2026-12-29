# Stage 22 - Aşama 1 ve 2 Analizi

Kapsam: Minecraft 1.21.11 Fabric, Samsung Galaxy A23 4G hedefi. Bu analiz kaynak kodu
incelemesine ve mevcut Suite ölçüm araçlarına dayanır. Android cihaz verisi yoktur;
cihazla ilgili her yargı NOT TESTED'dır.

## A. Client rendering

İncelenen yollar:

- **Frame dispatch**: `SeccoSuiteClient` -> `HudRenderCallback` -> `SuiteCore.onFrame` ->
  `BenchmarkModule.onFrame` (`BenchmarkRecorder.recordFrame`, `synchronized`, halka tampon,
  saniyede bir bakım) + `SmoothOptimizationModule.onFrame` (`synchronized`, 64'lük halka,
  `ThrottleFlags` atomik). Stage 21 dispatch önbelleğinden sonra bu kancanın Suite maliyeti
  JVM'de 47 ns/frame olarak ölçüldü (Stage 21 raporu). Bu aşamada değiştirilmedi.
- **Client tick**: `ClientTickEvents.START/END` -> `SuiteCore` -> `SmoothOptimizationModule`,
  `BenchmarkModule`. Stage 21 sonrası 25 ns/tick (JVM).
- **Chunk rebuild / chunk upload**: Suite bu vanilya yollarına karışmaz. Secco Renderer ve
  Sodium dosyaları sınırdır; dokunulmadı. Bu yüzden cihazda chunk rebuild/upload kaynaklı
  takılmalar ancak vanilya/custom launcher tarafında ölçülebilir; Suite bunu değiştirmez.
- **Particle güncellemesi**: Mevcut `MixinParticleManager` emitter scratch-listesi
  optimizasyonu korunur; algoritma değiştirilmedi. `ParticleManager.tick` ayrıca zamanlama
  kancası taşır (Stage 22'de hızlı yol eklendi).
- **Entity render hazırlığı**: Suite'in bu yola enjeksiyonu yoktur; değiştirilmedi.
- **Frametime spike kaynakları**: `BenchmarkRecorder` >50 ms / >100 ms sayar, p50/p95/p99/max
  üretir. `SubsystemProfiler` (yalnız `profiling.enabled=true` iken) WORLD, CHUNK, ENTITY,
  BLOCK_ENTITY, PATHFINDING, PARTICLE, SOUND sürelerini 4096'lık halkada toplar. Profiling
  açıkken `record()` kilitlidir ve ölçümün kendisi maliyet ekler; FPS koşusundan ayrı
  tutulmalıdır.

## B. Integrated server (tek oyunculu dünya)

İncelenen yollar:

- **Server tick süresi**: `ServerTickEvents.START/END` -> `SuiteCore` -> `BenchmarkModule`
  (tick süresi ölçümü), `EntityOptimizationModule`, `LogicOptimizationModule` (64'lük halka,
  20/25 ms ağır tick eşiği), `MemoryOptimizationModule` (20 tickte bir heap örneği).
  Stage 21 sonrası dispatch 4 modüle iner; bu aşamada değiştirilmedi.
- **Entity tick**: Vanilya `ServerWorld.tickEntity(Entity)` her entity için her tick çağrılır.
  `MixinServerWorld` HEAD/RETURN kancaları vardı. **Öncesinde** profiling kapalı olsa bile
  RETURN tarafı `ThreadLocal.get()` + `remove()` yapıyordu; JVM harness'te bu çift 32 bayt
  ayırıyor ve ~53-96 ns harcıyordu (tahsis, ThreadLocal girdisinin her çağrıda oluşturulup
  silinmesinden gelir). Kalabalık tek oyunculu dünyada bu, tick başına entity sayısı kadar
  tekrar eder ve sürekli çöp üretir.
- **Block entity tick**: `World.tickBlockEntities()` dünya tick'inde bir kez; aynı kanca
  deseni.
- **Chunk tick**: `ServerWorld.tickChunk(WorldChunk, int)` her tick'lenen chunk için; aynı
  desen.
- **Pathfinding**: `PathNodeNavigator.findPathToAny(...)` her yol isteğinde; aynı desen,
  sonuç ve algoritma değiştirilmedi.
- **World update / scheduled block tick / redstone**: Suite bu vanilya mantığına dokunmaz.
- **Tek oyunculu server tick gecikmesi**: Entegre sunucu, istemci ve kayıt uygulaması aynı
  SoC/CPU/RAM'i paylaşır. Suite'in bu yoldaki kendi maliyeti artık kanca çifti başına
  JVM'de ~3-4 ns ve 0 bayttır. Cihazda tick gecikmesinin Suite'ten mi, kayıttan mı, termal
  kısılmadan mı geldiği cihaz ölçümü olmadan ayrılamaz; `report-*.json` içindeki
  `server_ticks` p50/p95/p99 ve `gc` alanları bunun için vardır.

## C. Memory ve uygulama kapanmaları

Mevcut araçlar:

- `MemoryOptimizationModule`: 20 server tickte bir (yaklaşık 1 s) `Runtime` heap kullanılan/max
  örneği alır, 64'lük sabit halka, %85 eşikte baskı bayrağı; hot path'te ayırma yapmaz.
- `MemorySampler.capture()`: heap used/committed/max, GC MXBean sayı/süre, `/proc/self/status`
  içinden VmRSS, VmHWM, Threads. Android'de `/proc` erişimi kısıtlıysa -1 döner.
- `BenchmarkRecorder` raporu: oturum boyunca GC sayı/süre farkı, heap, RSS, HWM, thread.
- `BenchmarkRecorder` bakımı her saniye çalışır; varsayılan 5 saniyede bir `diagnostics.snapshot`
  çağırır. Bu çağrı oyun thread'inde `MemorySampler.capture()` (dosya okuma + string
  ayırma) yapar. Bu, ileride ayrı bir aşamada ele alınabilecek periyodik bir adaydır;
  Stage 22 tek değişiklik kuralı için buna dokunulmadı.

### Android uygulama kapatması ≠ JVM crash

| Bulgu | Anlamı | Nerede görülür |
|---|---|---|
| Süreç kaybolur, Java stack trace yok, `hs_err_pid*.log` yok | Android süreç öldürmesi (bellek baskısı/LMK veya kullanıcı/OS) olası | `adb logcat` içinde `lmkd`, `am_kill`, `lowmemorykiller`, `Killing ... (adj ...)`; `dumpsys activity processes` |
| `java.lang.OutOfMemoryError` / `GC overhead limit exceeded` | Java heap tükendi | `latest.log`, `secco-suite.log`, logcat `FATAL EXCEPTION` |
| `Fatal signal 11/7/6` (SIGSEGV/SIGBUS/SIGABRT), tombstone, `hs_err_pid*.log` | Native/JVM crash | `/data/tombstones` (root gerekebilir), oyun klasörü `hs_err_pid*.log`, logcat `DEBUG` |
| Uygulama yanıt vermiyor, sistem ANR diyaloğu | Ana thread bloke | `adb logcat -b events | grep am_anr`, `dumpsys activity lastanr` |

Bu ayrım önemlidir: Android'in süreci kapatması bir Java hatası ya da mod çökmesi değildir.
Stage 22'de bu belirtileri toplayan bir cihaz protokolü `PERFORMANCE_REPORT.md` içindedir;
gerçek cihaz logu olmadığı için sonuç **NOT TESTED**'dır.

## Aşama 2 - Kayıt senaryosu

Ekran kaydı başka bir uygulamanın `MediaProjection` oturumudur. Minecraft modu bunun
iç durumuna güvenilir biçimde erişemez; Stage 22 kayıt algılama eklemez ve kayıt sürecine
erişim varsaymaz. Koşular test sırasında **REC OFF** ve **REC ON** olarak elle ayrılır.

Kayıt açıkken beklenen ek yük kaynakları (hipotez, cihazda doğrulanmadı):

- Video encode (donanım/yazılım) ve yakalama: CPU/GPU ve bellek bandı tüketimi.
- Ekran içeriğinin SurfaceFlinger üzerinden ikinci kez kopyalanması: GPU/bellek bandı.
- Kayıt dosyası yazımı: depolama I/O ve sayfa önbelleği.
- Ek ısı: termal kısılma (CPU/GPU frekans düşüşü) ve pil tüketimi.
- Kayıt uygulamasının kendi Java/native belleği: toplam RSS ve sistem bellek baskısı.

Ölçümde kaynak ayrımı nasıl yapılır:

1. **FPS/frametime düşer, GC/dakika ve allocation aynı kalır, server tick aynı kalır**:
   kayıt yükü büyük olasılıkla render/encoder/CPU paylaşımı veya termal kaynaklıdır.
2. **GC/dakika veya allocation artar**: Suite/kanca değil, bellek üretimi veya kayıt
   uygulamasının kendi tahsisi/GC'si baskı yapıyordur; `logcat -s art` ve ayrı profiler
   koşusu gerekir (`adb logcat -b all -d | grep -E "art|GC|am_kill|lmkd"`).
3. **Integrated server tick de artar**: CPU paylaşımı/termal kısılma veya sistem belleği
   baskısı; sıcaklık ve pil verisiyle birlikte yorumlanır.
4. **RSS artışı + süreç kaybı**: Android LMK/OS öldürmesi olabilir; `am_kill`/`lmkd` logu
   aranır, JVM crash/OOM ile karıştırılmaz.

Bu hipotezler cihaz verisi olmadan kanıtlanmış değildir; sonuç **INCONCLUSIVE / NOT TESTED**.
