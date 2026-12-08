package com.secco.launcher

import android.app.Application
import com.secco.launcher.core.settings.SettingsRepository

/**
 * Uygulama genelinde tek örnek (singleton) tutulan yer.
 * Faz 2: ayar deposu burada oluşturulur; Activity ve ekranlar buradan okur.
 * Faz 3'te hesap deposu da buraya eklenecek.
 */
class SeccoApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
    }
}
