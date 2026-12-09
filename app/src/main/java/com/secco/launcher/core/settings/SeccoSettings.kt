package com.secco.launcher.core.settings

/**
 * Hazır tema listesi. Her tema bir renk paletine karşılık gelir (ui/theme/Palette.kt).
 * storageKey: DataStore'a yazılan sabit metin; görünen adı sonradan değiştirmek kayıtlı
 * ayarı bozmaz. Adlar iki dilde tutulur, ekranlar seçili dile göre okur.
 */
enum class ThemePreset(
    val storageKey: String,
    val displayNameTr: String,
    val displayNameEn: String
) {
    Aurora("aurora", "Aurora", "Aurora"),
    Galaxy("galaxy", "Galaxy", "Galaxy"),
    Marine("marine", "Marine", "Marine"),
    Emerald("emerald", "Zümrüt", "Emerald"),
    Sunset("sunset", "Gün Batımı", "Sunset"),
    Sakura("sakura", "Sakura", "Sakura"),
    Cyberpunk("cyberpunk", "Cyberpunk", "Cyberpunk"),
    Mono("mono", "Mono", "Mono"),
    Obsidian("obsidian", "Obsidyen", "Obsidian");

    fun displayName(language: AppLanguage): String =
        if (language == AppLanguage.English) displayNameEn else displayNameTr

    companion object {
        fun fromKey(key: String?): ThemePreset =
            entries.firstOrNull { it.storageKey == key } ?: Aurora
    }
}

/** Arayüz dili. */
enum class AppLanguage(val storageKey: String, val localeTag: String) {
    Turkish("tr", "tr"),
    English("en", "en");

    companion object {
        fun fromKey(key: String?): AppLanguage =
            entries.firstOrNull { it.storageKey == key } ?: Turkish
    }
}

/**
 * Cam panellerin bulanıklık yoğunluğu.
 * Off: en az pil tüketimi (düşük donanımlı cihazlar için güvenli seçenek).
 */
enum class GlassIntensity(val storageKey: String) {
    Off("off"),
    Light("light"),
    Strong("strong");

    companion object {
        fun fromKey(key: String?): GlassIntensity =
            entries.firstOrNull { it.storageKey == key } ?: Light
    }
}

/**
 * Kullanıcı ayarları. Hepsi DataStore'da saklanır, uygulama açılışında okunur.
 *
 * customAccentArgb: null ise temanın kendi vurgu rengi kullanılır.
 */
data class SeccoSettings(
    val theme: ThemePreset = ThemePreset.Obsidian,
    val customAccentArgb: Int? = null,
    val glassIntensity: GlassIntensity = GlassIntensity.Light,
    val language: AppLanguage = AppLanguage.Turkish
)
