# Secco Launcher

Android icin Minecraft Java Launcher. Su an **Faz 1**: arayuz kabugu (cam panel tasarim dili, alti sayfa, responsive yerlesim).

Bu depo **bilgisayarsiz**, sadece telefon + GitHub ile gelistirilecek sekilde kuruldu:
APK'yi GitHub Actions derler, sen telefonuna indirip kurarsin.

## Telefonla gelistirme akisi (ozet)

1. Kodu GitHub web arayuzunde dosya olarak yapistir (dosya yolu = paket yolu).
2. `main` dalina her push'ta **APK Derle** is akisi otomatik calisir.
3. Actions sayfasinda **Artifacts > SeccoLauncher-debug-apk** ile APK'yi indir.
4. Telefonda kur (bilinmeyen kaynak izni gerekir).

Daha kolay indirme: **Releases** bolumunde bir surum (etiket: `v0.1.0`) olustur.
Etiket push edilince APK dogrudan Release'e eklenir, telefondan tek dokunusla iner.

## Ilk kurulum (tek sefer)

Sirasıyla:

1. `main` dalina `.github/workflows/android-build.yml` dosyasini ekle.
2. Depoya `tools/bootstrap.b64` dosyasini ekle (Faz 1 kaynaklarinin sifreli/gzip'li hali).
3. `.github/workflows/bootstrap.yml` dosyasini ekle.
4. **Actions > Kaynak Dosyalari Yerlestir > Run workflow** de.
5. Is bitince **Actions > APK Derle > Run workflow** de, APK'yi indir.

Bootstrap bittikten sonra `tools/bootstrap.b64` ve `.github/workflows/bootstrap.yml`
silinebilir; bir daha gerekmez.

## Her yeni fazda

- Degisen dosyayi GitHub'da ac, icerigini yeni kodla degistir, **Commit** et.
- Yeni dosya icin: **Add file > Create new file**, dosya adi alanina tam yolu yaz
  (ornek: `app/src/main/java/com/secco/launcher/ui/screens/AyarlarScreen.kt`), icerigi yapistir.
- Sonra **Actions > APK Derle** (ya da otomatik calisan derlemeyi) bekle, APK'yi indir, test et.

## Notlar

- Depoyu **public** yaparsan Actions dakikalari sinirsizdir. Private'da aylik ucretsiz kota vardir (~2000 dk).
- `local.properties`, `*.apk`, `build/` gibi dosyalar `.gitignore` ile disarida tutulur; bunlari yuklemeye ugrasma.
- `gradle/wrapper/gradle-wrapper.jar` (ikili dosya) telefonda yuklenemez; gerek yok.
  Actions, Gradle 8.9'u kendisi kurar.
- Depoya asla sifre, anahtar, token koyma; gerekiyorsa **Settings > Secrets** kullan.

## Yol haritasi

Faz 1 iskelet (tamam) -> Faz 2 ayarlar + tema + dil -> Faz 3 hesaplar -> Faz 4 surumler ->
Faz 5 Java -> Faz 6 oyun baslatma -> Faz 7 performans -> Faz 8 magaza -> Faz 9 skin ->
Faz 10 dosya/yedekleme -> Faz 11 oyun ici HUD -> Faz 12 ChunkBase/DelChunk/gamepad -> Faz 13 mod API.
