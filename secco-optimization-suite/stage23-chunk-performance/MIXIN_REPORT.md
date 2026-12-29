# AŞAMA 23 — Mixin Raporu

Üç sürüm için bağımsız adaptör dosyaları kullanıldı; hepsi aynı iki redirect'i hedefler:

| Sürüm | Mixin sınıfı | Hedef sınıf (intermediary) | Hedef metot | Redirect 1 | Redirect 2 |
|---|---|---|---|---|---|
| 1.20.1 | `versions/v1_20_1/.../MixinChunkOcclusionDataBuilder` | `net.minecraft.class_852` | `method_3687` (`getOpenFaces`) | `INVOKE EnumSet.noneOf` | `NEW IntArrayFIFOQueue` |
| 1.21.1 | `versions/v1_21_1/.../MixinChunkOcclusionDataBuilder` | `net.minecraft.class_852` | `method_3687` | `INVOKE EnumSet.noneOf` | `NEW IntArrayFIFOQueue` |
| 1.21.11 | `versions/v1_21_11/.../MixinChunkOcclusionDataBuilder` | `net.minecraft.class_852` | `method_3687` | `INVOKE EnumSet.noneOf` | `NEW IntArrayFIFOQueue` |

Redirect 2 hedefi `@At(value = "NEW", target = "()Lit/unimi/dsi/fastutil/ints/IntArrayFIFOQueue;")`
biçimindedir. Handler'lar modül kapalıyken vanilla `EnumSet.noneOf` / `new IntArrayFIFOQueue()`
çağırır; açıkken `ChunkOcclusionScratch.faces()` / `queue()` kullanır.

## Statik doğrulama

- Üç JAR da yeniden derlendi ve `secco-suite.client.mixins.json` içinde
  `MixinChunkOcclusionDataBuilder` client listesinde.
- `javap -v` / `strings` kontrolünde üç JAR'da da hedef sınıf `class_852`, metot
  `method_3687`, iki redirect hedefi ve `ChunkOptimization.isEnabled` referansları var
  (`results/mixin_bytecode_check.txt`).
- 1.21.11 intermediary `class_852.method_3687(int)` çıktısı doğrulandı.
- `V1_21_11AdapterTest` mixin config'i ve bytecode'daki iki redirect hedefini doğrular:
  **PASS** (7/7 test).
- `ChunkOptimizationModuleTest` aç/kapa ve sodium/embeddium/sedium çakışmalarını doğrular:
  **PASS** (2/2 test).

## Runtime doğrulaması

- Android istemci Mixin uygulanması: **NOT TESTED** (cihaz yok).
- 1.21.11 dedicated sunucu: başlangıçta `chunk | ENABLED | OPTIMIZATION | conflicts=[]`,
  `Chunk optimization module enabled: occlusion scratch reuse.` logu var; EXIT=0.
  Dedicated sunucu istemci chunk renderer'ını çalıştırmaz, bu yüzden Mixin'in istemci
  runtime kanıtı sayılmaz.
- Secco Renderer, Sedium, Sodium dosyalarına ve mevcut Particle Optimization
  redirect'lerine dokunulmadı.
