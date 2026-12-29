# AŞAMA 26 — Otomatik OFF/ON Karşılaştırma Raporu

- Ham CSV: `results/STAGE26_RAW_RESULTS.csv`
- Genel durum: **NOT TESTED**
- Veri satırı: 0
- Anlamlılık eşiği: alpha = 0.05; her koşulda en az 3 geçerli koşu.

Not: **PASS** yalnız bu koşullarda en az bir yönlü metrikte istatistiksel olarak anlamlı
iyileşme ve anlamlı kötüleşme olmamasıdır. **FAIL** anlamlı kötüleşme vardır.
**INCONCLUSIVE** örneklem yetersiz, fark anlamsız veya veride geçersiz satır vardır.
**NOT TESTED** hiç veri yoktur. Bu rapor cihazda test yapıldığını göstermez.

Önemli: 3'e 3 koşuda iki yönlü exact permütasyon testinde en küçük p = 0.10'dur;
p < 0.05 için her koşulda en az 4 geçerli koşu gerekir (öneri: 5+).

## Senaryo özeti

| Senaryo | Kayıt | suite-off | chunk-on | Durum | Gerekçe / not |
|---|---|---:|---:|---|---|
| stationary | off | 0 | 0 | **NOT TESTED** | veri yok |
| stationary | on | 0 | 0 | **NOT TESTED** | veri yok |
| fast_camera | off | 0 | 0 | **NOT TESTED** | veri yok |
| fast_camera | on | 0 | 0 | **NOT TESTED** | veri yok |
| new_chunk_loading | off | 0 | 0 | **NOT TESTED** | veri yok |
| new_chunk_loading | on | 0 | 0 | **NOT TESTED** | veri yok |
| chunk_rebuild | off | 0 | 0 | **NOT TESTED** | veri yok |
| chunk_rebuild | on | 0 | 0 | **NOT TESTED** | veri yok |
| long_exploration | off | 0 | 0 | **NOT TESTED** | veri yok |
| long_exploration | on | 0 | 0 | **NOT TESTED** | veri yok |

## Ana metrikler

### stationary — kayıt off — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

### stationary — kayıt on — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

### fast_camera — kayıt off — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

### fast_camera — kayıt on — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

### new_chunk_loading — kayıt off — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

### new_chunk_loading — kayıt on — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

### chunk_rebuild — kayıt off — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

### chunk_rebuild — kayıt on — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

### long_exploration — kayıt off — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

### long_exploration — kayıt on — **NOT TESTED**

**NOT TESTED** — bu senaryo/kayıt için veri yok.

