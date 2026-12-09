package com.secco.launcher.core.accounts

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID

private val Context.accountsDataStore by preferencesDataStore(name = "secco_accounts")

/** Hesapların anlık durumu: liste ve seçili hesap. */
data class AccountsState(
    val accounts: List<MinecraftAccount> = emptyList(),
    val activeId: String? = null
) {
    val activeAccount: MinecraftAccount?
        get() = accounts.firstOrNull { it.id == activeId }
}

/**
 * Hesap deposu. Ayarlardan ayrı bir DataStore dosyası kullanır (secco_accounts).
 *
 * Format: her hesap tek satır "tür|id|kullanıcıAdı|uuid". Kullanıcı adı kuralı
 * "|" karakterine izin vermediği için ayrıştırma güvenlidir.
 */
class AccountsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private object Keys {
        val accounts = stringPreferencesKey("accounts")
        val active = stringPreferencesKey("active_id")
    }

    val state: Flow<AccountsState> = appContext.accountsDataStore.data.map { prefs ->
        AccountsState(
            accounts = decode(prefs[Keys.accounts] ?: ""),
            activeId = prefs[Keys.active]
        )
    }

    /** Offline hesap ekler ve hiç aktif hesap yoksa onu aktif yapar. */
    fun addOfflineAccount(username: String) {
        if (!isValidUsername(username)) return
        scope.launch {
            appContext.accountsDataStore.edit { prefs ->
                val current = decode(prefs[Keys.accounts] ?: "")
                if (current.any { it.username.equals(username, ignoreCase = true) }) {
                    return@edit
                }
                val account = offlineAccountOf(username)
                prefs[Keys.accounts] = encode(current + account)
                if (prefs[Keys.active] == null) {
                    prefs[Keys.active] = account.id
                }
            }
        }
    }

    /**
     * Microsoft girişi tamamlandıktan sonra hesabı kaydeder.
     * Adım 2'de giriş zinciri bu metodu çağıracak.
     */
    fun addMicrosoftAccount(username: String, uuid: UUID) {
        scope.launch {
            appContext.accountsDataStore.edit { prefs ->
                val current = decode(prefs[Keys.accounts] ?: "")
                val account = MinecraftAccount(
                    id = uuid.toString(),
                    type = AccountType.Microsoft,
                    username = username,
                    uuid = uuid
                )
                val updated = current.filterNot { it.id == account.id } + account
                prefs[Keys.accounts] = encode(updated)
                if (prefs[Keys.active] == null) {
                    prefs[Keys.active] = account.id
                }
            }
        }
    }

    /** Hesabı siler. Silinen hesap aktifse kalan ilk hesap aktif olur. */
    fun removeAccount(id: String) {
        scope.launch {
            appContext.accountsDataStore.edit { prefs ->
                val remaining = decode(prefs[Keys.accounts] ?: "").filterNot { it.id == id }
                prefs[Keys.accounts] = encode(remaining)
                if (prefs[Keys.active] == id) {
                    val next = remaining.firstOrNull()?.id
                    if (next == null) {
                        prefs.remove(Keys.active)
                    } else {
                        prefs[Keys.active] = next
                    }
                }
            }
        }
    }

    /** Aktif hesabı değiştirir. */
    fun setActiveAccount(id: String) {
        scope.launch {
            appContext.accountsDataStore.edit { prefs ->
                prefs[Keys.active] = id
            }
        }
    }

    private fun encode(accounts: List<MinecraftAccount>): String =
        accounts.joinToString("\n") { account ->
            listOf(
                account.type.name,
                account.id,
                account.username,
                account.uuid.toString()
            ).joinToString("|")
        }

    private fun decode(raw: String): List<MinecraftAccount> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != 4) return@mapNotNull null
            val type = AccountType.entries.firstOrNull { it.name == parts[0] }
                ?: return@mapNotNull null
            val uuid = runCatching { UUID.fromString(parts[3]) }.getOrNull()
                ?: return@mapNotNull null
            MinecraftAccount(
                id = parts[1],
                type = type,
                username = parts[2],
                uuid = uuid
            )
        }.toList()
    }
}
