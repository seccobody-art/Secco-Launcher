package com.secco.launcher.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.secco.launcher.core.settings.AppLanguage
import com.secco.launcher.core.settings.GlassIntensity

/**
 * Arayüzdeki bütün yazılar burada durur. Ekranlar metni sabit yazmaz,
 * LocalSeccoStrings üzerinden seçili dilde okur.
 *
 * Yeni bir yazı eklemek için: buraya bir alan ekle, iki dilde de doldur,
 * ekranda strings.alanAdi olarak kullan.
 */
data class SeccoStrings(
    val localeTag: String,
    val datePattern: String,

    // Navigasyon
    val navHome: String,
    val navVersions: String,
    val navAccounts: String,
    val navDownloads: String,
    val navMods: String,
    val navSettings: String,
    val menu: String,

    // Ana sayfa
    val welcome: String,
    val quickActions: String,
    val systemStatus: String,
    val launchGame: String,
    val launchToast: String,
    val noVersionYet: String,
    val addVersion: String,
    val addVersionHint: String,
    val addAccount: String,
    val addAccountHint: String,
    val openSettings: String,
    val openSettingsHint: String,

    // Sistem durumu etiketleri
    val labelJava: String,
    val labelRam: String,
    val labelRender: String,
    val labelAccount: String,
    val notDetected: String,
    val notConfigured: String,
    val notSelected: String,
    val noneYet: String,

    // Yer tutucu ekranlar
    val versionsTitle: String,
    val versionsBody: String,
    val accountsTitle: String,
    val accountsBody: String,
    val downloadsTitle: String,
    val downloadsBody: String,
    val modsTitle: String,
    val modsBody: String,

    // Ayarlar ekranı
    val appearance: String,
    val appearanceSubtitle: String,
    val accentColor: String,
    val accentSubtitle: String,
    val customColor: String,
    val livePreview: String,
    val useThisColor: String,
    val backToTheme: String,
    val hue: String,
    val saturation: String,
    val brightness: String,
    val glassBlur: String,
    val glassSubtitle: String,
    val glassOff: String,
    val glassLight: String,
    val glassStrong: String,
    val language: String,
    val languageSubtitle: String,
    val turkish: String,
    val english: String
) {
    fun glassLabel(intensity: GlassIntensity): String = when (intensity) {
        GlassIntensity.Off -> glassOff
        GlassIntensity.Light -> glassLight
        GlassIntensity.Strong -> glassStrong
    }
}

private val TurkishStrings = SeccoStrings(
    localeTag = "tr",
    datePattern = "d MMMM EEEE",

    navHome = "Ana Sayfa",
    navVersions = "Sürümler",
    navAccounts = "Hesaplar",
    navDownloads = "İndirmeler",
    navMods = "Modlar",
    navSettings = "Ayarlar",
    menu = "Menü",

    welcome = "Hoş geldin",
    quickActions = "Hızlı İşlemler",
    systemStatus = "Sistem Durumu",
    launchGame = "Oyun Başlat",
    launchToast = "Oyun başlatma çekirdeği Faz 6'da eklenecek.",
    noVersionYet = "Henüz sürüm yok",
    addVersion = "Sürüm Ekle",
    addVersionHint = "Faz 4'te gelecek",
    addAccount = "Hesap Ekle",
    addAccountHint = "Faz 3'te gelecek",
    openSettings = "Ayarlar",
    openSettingsHint = "Tema, cam ve dil",

    labelJava = "Java",
    labelRam = "RAM",
    labelRender = "Render",
    labelAccount = "Hesap",
    notDetected = "Algılanmadı",
    notConfigured = "Ayarlanmadı",
    notSelected = "Seçilmedi",
    noneYet = "Yok",

    versionsTitle = "Sürümler",
    versionsBody = "Sürüm listesi, indirme, silme ve sürüme özel ayarlar Faz 4'te eklenecek.",
    accountsTitle = "Hesaplar",
    accountsBody = "Offline ve Microsoft hesap girişi Faz 3'te eklenecek.",
    downloadsTitle = "İndirmeler",
    downloadsBody = "İndirme kuyruğu Faz 4'te, mod/shader mağazası Faz 8'de eklenecek.",
    modsTitle = "Modlar",
    modsBody = "Mod, shader ve resource pack yönetimi Faz 8'de eklenecek.",

    appearance = "Görünüm",
    appearanceSubtitle = "Dokuz hazır tema. Seçtiğin an bütün arayüz değişir.",
    accentColor = "Vurgu Rengi",
    accentSubtitle = "Temanın ana rengini değiştirir. Butonlar, seçili menü ve simgeler " +
        "bu rengi kullanır.",
    customColor = "Özel renk",
    livePreview = "canlı önizleme",
    useThisColor = "Bu rengi kullan",
    backToTheme = "Temaya dön",
    hue = "Ton (renk)",
    saturation = "Doygunluk",
    brightness = "Parlaklık",
    glassBlur = "Cam Bulanıklığı",
    glassSubtitle = "Cam panellerin arkasındaki arka planı bulanıklaştırır. Kapalı en az " +
        "pil tüketimidir; Android 12'den eski cihazlarda bulanıklık yerine sadece renk " +
        "tonu görünür.",
    glassOff = "Kapalı",
    glassLight = "Hafif",
    glassStrong = "Güçlü",
    language = "Dil",
    languageSubtitle = "Arayüz yazıları seçtiğin dilde gösterilir.",
    turkish = "Türkçe",
    english = "English"
)

private val EnglishStrings = SeccoStrings(
    localeTag = "en",
    datePattern = "EEEE, MMMM d",

    navHome = "Home",
    navVersions = "Versions",
    navAccounts = "Accounts",
    navDownloads = "Downloads",
    navMods = "Mods",
    navSettings = "Settings",
    menu = "Menu",

    welcome = "Welcome",
    quickActions = "Quick Actions",
    systemStatus = "System Status",
    launchGame = "Launch Game",
    launchToast = "The game launch core arrives in Phase 6.",
    noVersionYet = "No version yet",
    addVersion = "Add Version",
    addVersionHint = "Coming in Phase 4",
    addAccount = "Add Account",
    addAccountHint = "Coming in Phase 3",
    openSettings = "Settings",
    openSettingsHint = "Theme, glass and language",

    labelJava = "Java",
    labelRam = "RAM",
    labelRender = "Renderer",
    labelAccount = "Account",
    notDetected = "Not detected",
    notConfigured = "Not set",
    notSelected = "Not selected",
    noneYet = "None",

    versionsTitle = "Versions",
    versionsBody = "Version list, download, delete and per-version settings arrive in Phase 4.",
    accountsTitle = "Accounts",
    accountsBody = "Offline and Microsoft sign-in arrive in Phase 3.",
    downloadsTitle = "Downloads",
    downloadsBody = "The download queue arrives in Phase 4, the mod/shader store in Phase 8.",
    modsTitle = "Mods",
    modsBody = "Mod, shader and resource pack management arrives in Phase 8.",

    appearance = "Appearance",
    appearanceSubtitle = "Nine ready themes. The whole interface changes the moment you pick one.",
    accentColor = "Accent Color",
    accentSubtitle = "Changes the theme's main color. Buttons, the selected menu item and " +
        "icons use this color.",
    customColor = "Custom color",
    livePreview = "live preview",
    useThisColor = "Use this color",
    backToTheme = "Back to theme",
    hue = "Hue",
    saturation = "Saturation",
    brightness = "Brightness",
    glassBlur = "Glass Blur",
    glassSubtitle = "Blurs the background behind glass panels. Off uses the least battery; " +
        "on devices older than Android 12 only a color tint shows instead of a blur.",
    glassOff = "Off",
    glassLight = "Light",
    glassStrong = "Strong",
    language = "Language",
    languageSubtitle = "Interface text is shown in the language you pick.",
    turkish = "Türkçe",
    english = "English"
)

fun stringsFor(language: AppLanguage): SeccoStrings = when (language) {
    AppLanguage.Turkish -> TurkishStrings
    AppLanguage.English -> EnglishStrings
}

/** Aktif dilin metinleri. SeccoTheme tarafından sağlanır. */
val LocalSeccoStrings = staticCompositionLocalOf { TurkishStrings }
