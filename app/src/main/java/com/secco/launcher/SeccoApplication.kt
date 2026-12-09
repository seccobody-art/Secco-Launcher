package com.secco.launcher

import android.app.Application
import com.secco.launcher.core.accounts.AccountsRepository
import com.secco.launcher.core.settings.SettingsRepository

/**
 * Uygulama genelinde tek örnek (singleton) tutulan yer.
 * Faz 2: ayar deposu burada oluşturulur; Activity ve ekranlar buradan okur.
 * Faz 3: hesap deposu da burada oluşturulur.
 */
class SeccoApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var accountsRepository: AccountsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        accountsRepository = AccountsRepository(this)
    }
}
