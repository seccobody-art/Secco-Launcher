package com.secco.launcher.core.settings

/**
 * Hazır tema listesi. Her tema bir renk paletine karşılık gelir (ui/theme/Palette.kt).
 * storageKey: DataStore'a yazılan sabit metin; displayName'i sonradan değiştirmek kayıtlı
 * ayarı bozmaz.
 */
enum class ThemePreset(val storageKey: String, val displayName: String) {
    Aurora("aurora", "Aurora"),
    Galaxy("galaxy", "Galaxy"),
    Marine("marine", "Marine"),
    Emerald("emerald", "Zümrüt"),
    Sunset("sunset", "Gün Batımı"),
    Sakura("sakura", "Sakura"),
    Cyberpunk("cyberpunk", "Cyberpunk"),
    Mono("mono", "Mono"),
    Obsidian("obsidian", "Obsidyen");

    companion object {
        fun fromKey(key: String?): ThemePreset = entries.firstOrNull { it.storageKey == key } ?: Aurora
    }
}

/**
 * Kullanıcı ayarları. Hepsi DataStore'da saklanır, uygulama açılışında okunur.
 *
 * customAccentArgb: null ise temanın kendi vurgu rengi kullanılır.
 */
data class SeccoSettings(
    val theme: ThemePreset = ThemePreset.Aurora,
    val customAccentArgb: Int? = null
)
