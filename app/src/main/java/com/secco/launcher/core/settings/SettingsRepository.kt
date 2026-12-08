package com.secco.launcher.core.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.settingsDataStore by preferencesDataStore(name = "secco_settings")

/**
 * Ayarların tek okuma/yazma noktası.
 *
 * - Okuma: [settings] akışı; değer değişince arayüz kendiliğinden güncellenir.
 * - Yazma: setTheme / setCustomAccent gibi fonksiyonlar arka planda çalışır,
 *   arayüzü bekletmez.
 */
class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val customAccent = intPreferencesKey("custom_accent")
    }

    val settings: Flow<SeccoSettings> = appContext.settingsDataStore.data.map { prefs ->
        SeccoSettings(
            theme = ThemePreset.fromKey(prefs[Keys.theme]),
            customAccentArgb = prefs[Keys.customAccent]
        )
    }

    fun setTheme(theme: ThemePreset) {
        scope.launch {
            appContext.settingsDataStore.edit { prefs -> prefs[Keys.theme] = theme.storageKey }
        }
    }

    /** null verilirse özel renk silinir, temanın kendi vurgu rengine dönülür. */
    fun setCustomAccent(argb: Int?) {
        scope.launch {
            appContext.settingsDataStore.edit { prefs ->
                if (argb == null) {
                    prefs.remove(Keys.customAccent)
                } else {
                    prefs[Keys.customAccent] = argb
                }
            }
        }
    }
}
