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
    quickActions = "Hızl
