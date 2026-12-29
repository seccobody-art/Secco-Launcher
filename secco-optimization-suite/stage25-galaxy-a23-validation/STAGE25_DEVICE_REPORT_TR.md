# AŞAMA 25 — Galaxy A23 4G Cihaz Doğrulama Raporu

Tarih: 2026-12-28  
Hedef cihaz: Samsung Galaxy A23 4G — Snapdragon 680, Adreno 610, 4 GB RAM, Android 14  
Oyun: Minecraft 1.21.11 Fabric  
Karşılaştırma: A) Suite OFF, B) Suite ON (yalnız Chunk Optimization açık)

## 1. Cihaz testi durumu: **NOT TESTED**

Bu ortamda fiziksel Android cihaz, `adb` bağlantısı, emülatör veya `/dev/kvm` yoktur. Cihaz yakalama klasörü de yoktur; Stage 24 istemci CSV'leri yalnız başlık satırıdır. Bu nedenle **hiçbir cihaz koşusu yapılmadı ve hiçbir cihaz metriği üretilmedi.**

| Kontrol | Durum |
|---|---|
| Cihaz erişimi | **NOT TESTED** (adb yok, cihaz yok) |
| Stage 23 ve Stage 24 Mixin'in istemci runtime doğrulaması | **NOT TESTED** |
| Stage 24 profilleri ve sabit dünya (disk kontrolü) | **PASS** |
| Cihaz performans koşuları | **NOT TESTED** (0 koşu) |
| Crash / uygulama kapanması gözlemi | **NOT TESTED** |

## 2. Test planı (cihazda uygulanacak)

Protokol: `stage24-android-performance-test/TEST_PROTOCOL_TR.md`.  
Her koşudan önce `world/Stage24Base.zip` dosyası temiz `saves/Stage24Base` olarak geri yüklenir. İki profilde aynı launcher, renderer, çözünürlük, grafik ayarları, render/simulation distance (6), VSync, dünya ve modlar kullanılır. "Kayıt" = ekran kaydı; benchmark kaydı her iki durumda da açıktır.

| # | Senaryo | Stage 24 karşılığı | Durum |
|---|---|---|---|
| 1 | Sabit konumda bekleme | Doğrudan fonksiyon yok; `stationary` senaryosu eksik (bkz. engeller) | **NOT TESTED** |
| 2 | Hızlı kamera dönüşleri | `camera_rotation` var; 10°/s sabit dönüş, "hızlı" değil | **NOT TESTED** |
| 3 | Daha önce keşfedilmemiş chunk bölgelerine ilerleme | `new_chunk_loading` (10000,100,0; +X; 1 blok/tick) | **NOT TESTED** |
| 4 | Chunk yükleme ve yeniden oluşturma | `new_chunk_loading` yükleme/rebuild üretir; ayrı rebuild senaryosu yok | **NOT TESTED** |
| 5 | Uzun süreli keşif | `exploration` rotası daha uzun süre çalıştırılabilir; ayrı senaryo adı yok | **NOT TESTED** |
| 6 | Kayıt kapalı performans | Ayrı CSV: `results_client_rec_off.csv`; ekran kaydı kapalı | **NOT TESTED** |
| 7 | Kayıt açık performans | Ayrı CSV: `results_client_rec_on.csv`; ekran kaydı açık | **NOT TESTED** |

### Gerekli minimum koşu sayısı

- 5 temel senaryo × 2 profil (suite-off / chunk-on) × 2 kayıt durumu (kapalı / açık) × en az 3 tekrar = **60 geçerli koşu**.
- Koşul sırası dengeli değiştirilmeli; koşular arasında cihaz soğutulmalı (en az 2 dk).
- Ekran kaydı açık/kapalı koşular karıştırılmamalı.

### Koşu başına adımlar

1. Temiz `Stage24Base` dünyasını geri yükle, instance'ı aç, dünyaya gir.
2. `/function secco24:setup` çalıştır.
3. İlgili senaryo fonksiyonunu çalıştır (veya sabit bekleme için uygun sabit konumda kal).
4. 60 s ısınma bekle; ekran kaydı gerekiyorsa kaydı başlat.
5. `/seccobench start` → 120 s (uzun keşifte daha uzun) bekle → `/seccobench stop`.
6. `/function secco24:stop`; ekran kaydını durdur.
7. Report JSON, `latest.log`, `config.properties`, cihaz bilgisi, pil/sıcaklık, crash varsa crash raporunu ve ekran kaydı dosyasını aynı capture klasörüne koy.
8. Her koşuyu `export_results.py` ile ilgili CSV'ye ekle; `ChunkOcclusionDataBuilder=APPLIED` ve `SectionBuilder=APPLIED` satırlarını doğrula.

## 3. Ölçülecek değerler ve durum

| Metrik | Durum | Not |
|---|---|---|
| Average FPS | **NOT TESTED** | Cihaz koşusu yok |
| 1% low FPS | **NOT TESTED** | Cihaz koşusu yok |
| Frametime P50 | **NOT TESTED** | Cihaz koşusu yok |
| Frametime P95 | **NOT TESTED** | Cihaz koşusu yok |
| Frametime P99 | **NOT TESTED** | Cihaz koşusu yok |
| Maximum frametime | **NOT TESTED** | Cihaz koşusu yok |
| Chunk rebuild süreleri | **NOT TESTED** | Cihazda ölçülmedi; JVM/dedicated sunucu kanıt değil |
| Chunk rebuild sayısı | **NOT TESTED** | Cihaz koşusu yok |
| GC sıklığı ve süresi | **NOT TESTED** | Cihaz koşusu yok |
| Heap kullanımı | **NOT TESTED** | Cihaz koşusu yok |
| Chunk rebuild allocation azalması | **NOT TESTED** | Cihazda doğrudan allocation ölçümü yok; yalnız GC/heap dolaylı |
| Uygulama kapanması / crash | **NOT TESTED** | Cihaz koşusu yok |

## 4. Analiz soruları

| Soru | Durum | Açıklama |
|---|---|---|
| Chunk rebuild allocation azalması gerçek cihazda görülüyor mu? | **NOT TESTED** | Doğrudan allocation telemetrisi yok; cihaz verisi yok. |
| Frametime daha stabil mi? | **NOT TESTED** | P50/P95/P99 verisi yok. |
| Kamera takılmaları azalıyor mu? | **NOT TESTED** | Takılma sayacı ve kamera verisi yok. |
| FPS değişimi pozitif, negatif mi, nötr mü? | **NOT TESTED** | Karşılaştırılacak FPS verisi yok. |
| Kayıt açıkken optimizasyonun etkisi değişiyor mu? | **NOT TESTED** | Kayıt açık/kapalı koşu yok. |
| Fark istatistiksel olarak anlamlı mı? | **NOT TESTED** | Veri yok; Stage 24 analiz aracı anlamlılık testi içermiyor. |

## 5. Cihaz verisi için eksikler

1. **Fiziksel cihaz / ADB erişimi**: ana engel.
2. **Senaryo fonksiyonları**: sabit bekleme, hızlı kamera, ayrı rebuild ve uzun keşif için Stage 24 datapack'i yeterli değil.
3. **CSV/analiz aracı**: `export_results.py` yalnız 3 senaryo adı kabul eder; crash/uygulama kapanması ve SoC/GPU alanları yoktur. `analyze_performance.py` yalnız medyan/yüzde farkı verir; anlamlılık testi ve `STAGE25_COMPARISON.csv` üretimi yoktur.
4. **Allocation ölçümü**: rebuild başına allocation sayısı/baytı kaydedilmiyor.
5. **Mixin runtime kanıtı**: istemci logunda iki `APPLIED` satırı olmadan hiçbir cihaz koşusu geçerli sayılmamalıdır.

## 6. Sonuç

Stage 23 optimizasyonunun Galaxy A23 4G üzerindeki etkisi bu aşamada **doğrulanmadı**. Tüm cihaz sonuçları **NOT TESTED**; karşılaştırma yapılamadı; performans kazancı veya regresyon iddiası yoktur. Gerçek cihaz yakalama dosyaları sağlandığında analiz ve karşılaştırma yeniden çalıştırılmalıdır.
