# Stage 21 - Creator Performance Optimization

Hedef: Samsung Galaxy A23 4G (Snapdragon 680, Adreno 610, 4 GB RAM, Android 14),
Minecraft 1.21.11 Fabric, ekran kaydı alarak YouTube/Shorts içeriği üretmek.

Bu aşamada `common` modülünde **gerçek bir CPU optimizasyonu** eklendi: `SuiteCore`
kancalarını yalnızca o kancayı gerçekten uygulayan modüllere gönderiyor. Önceden her
frame/tick kancası 8 modülün tamamına gidiyordu; boş varsayılan metotları olan modüller
için de çağrı yapılıyordu. Varsayılan 8 modülle çağrı sayısı: frame 8 → 2, istemci tick
8 → 2, sunucu tick 8 → 4, chunk yükleme 8 → 2.

## Durum

| Alan | Durum | Kanıt |
|---|---|---|
| Optimizasyon kaynak kodu | **PASS** | `common/src/main/java/com/secco/suite/core/SuiteCore.java` |
| Unit testler (JVM) | **PASS** | `:common:test` (42 test) |
| 1.21.11 adaptör test + derleme | **PASS** | `:versions:v1_21_11:test`, `:versions:v1_21_11:build` |
| 1.20.1 / 1.21.1 JAR derleme | **PASS** | `:versions:v1_20_1:build`, `:versions:v1_21_1:build` |
| Öncesi/sonrası ölçüm (JVM harness) | **PASS (yalnız JVM)** | `results/dispatch_baseline.txt`, `results/dispatch_after.txt` |
| Android cihaz FPS / frametime ölçümü | **NOT TESTED** | Cihaz, `adb`, emulator, `/dev/kvm` yok |
| Ekran kaydı AÇIK / KAPALI ölçümü | **NOT TESTED** | Cihaz yok |
| İstemci Mixin runtime doğrulaması | **NOT TESTED** | Cihaz yok; Stage 21'de yeni Mixin eklenmedi |

JVM harness sonucu (Suite'in kendi kanca maliyeti, 60 FPS desktop JVM; **FPS kazancı
değildir**):

| Kanca | Önce ns | Sonra ns | Değişim |
|---|---:|---:|---:|
| `onFrame` | 101.3 | 47.2 | -53.4% |
| `onClientTickStart` | 76.2 | 25.7 | -66.3% |
| `onClientTickEnd` | 76.3 | 24.9 | -67.4% |
| `onServerTickStart` | 98.0 | 67.2 | -31.4% |
| `onServerTickEnd` | 81.0 | 45.0 | -44.4% |
| `onChunkLoad` | 487.6 | 402.6 | -17.4% |

Allocation: tüm kancalarda önce ve sonra 0.00 bayt/işlem.

## Ekran kaydı algılama

Android ekran kaydı başka bir uygulamanın `MediaProjection` oturumudur. Minecraft modu
bunu güvenilir biçimde göremez; tahmin yöntemleri güvenilir değildir ve oyun davranışını
bozabilir. Bu yüzden Stage 21 kayıt algılama eklemedi ve kayıt sürecine erişim varsaymıyor.
Kayıt AÇIK / KAPALI koşulları test sırasında elle ayrılır.

## Sınırlar

- Secco Renderer, Sedium, Sodium dosyalarına dokunulmadı.
- Mevcut Particle Optimization algoritması değiştirilmedi.
- 1.20.1 ve 1.21.1 desteği korundu; üç sürüm için ayrı JAR derlendi.
- Oyun davranışı, tick sırası/değerleri, entity AI, hareket, çarpışma, redstone, dünya
  verisi değişmedi.

## Dosyalar

- `OPTIMIZATION_REPORT.md`: teknik açıklama, etkilenen metotlar, öncesi/sonrası, riskler
- `PERFORMANCE_REPORT.md`: kayıt AÇIK/KAPALI cihaz protokolü (şu an NOT TESTED)
- `MIXIN_REPORT.md`: Mixin doğrulama durumu
- `validation_report.json`: makine okunur durum özeti
- `bench/DispatchBenchmark.java`: JVM harness
- `results/`: harness öncesi/sonrası çıktıları
- `jars/`: 1.20.1, 1.21.1, 1.21.11 JAR dosyaları
- `results-template.csv`: cihaz ölçüm şablonu

## Cihaz testi

`PERFORMANCE_REPORT.md` adımlarını uygula. Kayıt kapalı ve açık sonuçları ayrı tablolara
yaz. En az 3 koşu ve aynı cihaz/ayar parmak izi gerekir; aksi halde sonuç `INCONCLUSIVE`
veya boş veride `NOT TESTED` olur.
