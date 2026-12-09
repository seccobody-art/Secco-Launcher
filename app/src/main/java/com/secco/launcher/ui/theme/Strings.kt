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
    val navWebsite: String,
    val navDonate: String,
    val navTikTok: String,
    val navDelChunk: String,
    val navChunkBase: String,
    val menu: String,

    // Üst bar
    val topBarBack: String,
    val topBarGlass: String,
    val topBarHide: String,
    val topBarFiles: String,
    val versionPill: String,

    // Yeni sayfalar (yer tutucu)
    val websiteTitle: String,
    val websiteBody: String,
    val donateTitle: String,
    val donateBody: String,
    val tiktokTitle: String,
    val tiktokBody: String,
    val delchunkTitle: String,
    val delchunkBody: String,
    val chunkbaseTitle: String,
    val chunkbaseBody: String,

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
    val downloadsTitle: String,
    val downloadsBody: String,
    val modsTitle: String,
    val modsBody: String,

    // Hesaplar ekranı
    val accountsSubtitle: String,
    val activeAccount: String,
    val noAccountSelected: String,
    val offlineAccount: String,
    val offlineAccountSubtitle: String,
    val usernameLabel: String,
    val usernameHint: String,
    val usernameError: String,
    val accountAlreadyExists: String,
    val offlineAddAction: String,
    val microsoftAccount: String,
    val microsoftSubtitle: String,
    val microsoftSignIn: String,
    val microsoftNotConfiguredTitle: String,
    val microsoftNotConfiguredBody: String,
    val ok: String,
    val savedAccounts: String,
    val noSavedAccounts: String,
    val accountTypeOffline: String,
    val accountTypeMicrosoft: String,
    val removeAccount: String,
    val activeBadge: String,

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
    val english: String,

    // Sürümler ekranı
    val versionsSearchHint: String,
    val versionsFilterAll: String,
    val versionsFilterRelease: String,
    val versionsFilterSnapshot: String,
    val versionsFilterOld: String,
    val versionsCountSuffix: String,
    val versionsTypeRelease: String,
    val versionsTypeSnapshot: String,
    val versionsLegacyBadge: String,
    val versionsReleasedLabel: String,
    val versionsSelect: String,
    val versionsSelected: String,
    val versionsDownload: String,
    val versionsDownloadStarted: String,
    val versionsSettings: String,
    val versionsClose: String,
    val versionsPrev: String,
    val versionsNext: String,
    val versionsEmpty: String,
    val versionsEmptyHint: String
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
    navDownloads = "İndir",
    navMods = "SeccoMods",
    navSettings = "Ayarlar",
    navWebsite = "Web Sayfası",
    navDonate = "Bağış",
    navTikTok = "TikTok Canlı",
    navDelChunk = "DelChunk",
    navChunkBase = "ChunkBase",
    menu = "Menü",

    topBarBack = "Geri",
    topBarGlass = "Liquid Glass",
    topBarHide = "Arayüzü gizle",
    topBarFiles = "Dosyalar",
    versionPill = "r1.8.3 - Part 2",

    websiteTitle = "Web Sayfası",
    websiteBody = "Secco web sayfası Faz 9'da bağlanacak.",
    donateTitle = "Bağış",
    donateBody = "Bağış sayfası Faz 9'da eklenecek.",
    tiktokTitle = "TikTok Canlı",
    tiktokBody = "Canlı yayın ekranı Faz 7'de eklenecek.",
    delchunkTitle = "DelChunk",
    delchunkBody = "DelChunk aracı Faz 7'de eklenecek.",
    chunkbaseTitle = "ChunkBase",
    chunkbaseBody = "ChunkBase ekranı Faz 7'de eklenecek.",

    welcome = "Hoş geldin",
    quickActions = "Hızlı İşlemler",
    systemStatus = "Sistem Durumu",
    launchGame = "Oyun Başlat",
    launchToast = "Oyun başlatma çekirdeği Faz 6'da eklenecek.",
    noVersionYet = "Henüz sürüm yok",
    addVersion = "Sürüm Ekle",
    addVersionHint = "Faz 4'te gelecek",
    addAccount = "Hesap Ekle",
    addAccountHint = "Offline veya Microsoft",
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
    accountsSubtitle = "Offline hesap ekleyebilir veya Microsoft hesabınla giriş yapabilirsin.",
    activeAccount = "Aktif Hesap",
    noAccountSelected = "Henüz hesap seçilmedi",
    offlineAccount = "Offline Hesap",
    offlineAccountSubtitle = "İnternet gerekmez. Sunucular bu hesabı çevrimdışı " +
        "kullanıcı olarak görür.",
    usernameLabel = "Kullanıcı adı",
    usernameHint = "ör. SeccoPlayer",
    usernameError = "3-16 karakter olmalı; sadece harf, sayı ve alt çizgi (_) kullan.",
    accountAlreadyExists = "Bu kullanıcı adı zaten kayıtlı.",
    offlineAddAction = "Offline hesap ekle",
    microsoftAccount = "Microsoft Hesabı",
    microsoftSubtitle = "Orijinal Minecraft hesabınla giriş yap. Premium sunucular ve " +
        "mağaza bu hesabı ister.",
    microsoftSignIn = "Microsoft ile giriş yap",
    microsoftNotConfiguredTitle = "Microsoft girişi iskeleti hazır",
    microsoftNotConfiguredBody = "Giriş adresi ve yönlendirme altyapısı hazır. Azure " +
        "uygulama kimliği (client ID) Adım 2'de eklenince bu düğme tarayıcıyı açacak.",
    ok = "Tamam",
    savedAccounts = "Kayıtlı Hesaplar",
    noSavedAccounts = "Henüz hesap yok. Yukarıdan ekle.",
    accountTypeOffline = "Offline",
    accountTypeMicrosoft = "Microsoft",
    removeAccount = "Hesabı sil",
    activeBadge = "Aktif",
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
    navDownloads = "Download",
    navMods = "SeccoMods",
    navSettings = "Settings",
    navWebsite = "Website",
    navDonate = "Donate",
    navTikTok = "TikTok Live",
    navDelChunk = "DelChunk",
    navChunkBase = "ChunkBase",
    menu = "Menu",

    topBarBack = "Back",
    topBarGlass = "Liquid Glass",
    topBarHide = "Hide interface",
    topBarFiles = "Files",
    versionPill = "r1.8.3 - Part 2",

    websiteTitle = "Website",
    websiteBody = "The Secco website connects in Phase 9.",
    donateTitle = "Donate",
    donateBody = "The donate page arrives in Phase 9.",
    tiktokTitle = "TikTok Live",
    tiktokBody = "The live stream screen arrives in Phase 7.",
    delchunkTitle = "DelChunk",
    delchunkBody = "The DelChunk tool arrives in Phase 7.",
    chunkbaseTitle = "ChunkBase",
    chunkbaseBody = "The ChunkBase screen arrives in Phase 7.",

    welcome = "Welcome",
    quickActions = "Quick Actions",
    systemStatus = "System Status",
    launchGame = "Launch Game",
    launchToast = "The game launch core arrives in Phase 6.",
    noVersionYet = "No version yet",
    addVersion = "Add Version",
    addVersionHint = "Coming in Phase 4",
    addAccount = "Add Account",
    addAccountHint = "Offline or Microsoft",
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
    accountsSubtitle = "Add an offline account or sign in with your Microsoft account.",
    activeAccount = "Active Account",
    noAccountSelected = "No account selected yet",
    offlineAccount = "Offline Account",
    offlineAccountSubtitle = "No internet needed. Servers see this account as an " +
        "offline player.",
    usernameLabel = "Username",
    usernameHint = "e.g. SeccoPlayer",
    usernameError = "Must be 3-16 characters; use only letters, numbers and underscore (_).",
    accountAlreadyExists = "This username is already saved.",
    offlineAddAction = "Add offline account",
    microsoftAccount = "Microsoft Account",
    microsoftSubtitle = "Sign in with your original Minecraft account. Premium servers " +
        "and the store need it.",
    microsoftSignIn = "Sign in with Microsoft",
    microsoftNotConfiguredTitle = "Microsoft sign-in skeleton is ready",
    microsoftNotConfiguredBody = "The sign-in URL and redirect handling are ready. When " +
        "the Azure app client ID is added in Step 2, this button will open the browser.",
    ok = "OK",
    savedAccounts = "Saved Accounts",
    noSavedAccounts = "No accounts yet. Add one above.",
    accountTypeOffline = "Offline",
    accountTypeMicrosoft = "Microsoft",
    removeAccount = "Remove account",
    activeBadge = "Active",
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
