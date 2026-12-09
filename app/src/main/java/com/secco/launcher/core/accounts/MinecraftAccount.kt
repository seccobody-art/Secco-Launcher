package com.secco.launcher.core.accounts

import java.nio.charset.StandardCharsets
import java.util.UUID

/** Hesap türü. Offline: internet gerekmez. Microsoft: orijinal (premium) hesap. */
enum class AccountType {
    Offline,
    Microsoft
}

/**
 * Bir Minecraft hesabı.
 *
 * id: listede ve aktif seçimde kullanılan sabit kimlik.
 * uuid: oyunun kullanacağı kimlik. Offline hesapta kullanıcı adından üretilir.
 */
data class MinecraftAccount(
    val id: String,
    val type: AccountType,
    val username: String,
    val uuid: UUID
)

/** Minecraft kullanıcı adı kuralı: 3-16 karakter, harf, sayı ve alt çizgi. */
private val USERNAME_PATTERN = Regex("^[A-Za-z0-9_]{3,16}$")

fun isValidUsername(name: String): Boolean = USERNAME_PATTERN.matches(name)

/**
 * Offline UUID'si. Minecraft'ın kullandığı yöntemin aynısı:
 * "OfflinePlayer:<ad>" metninin MD5 tabanlı UUID'si (sürüm 3).
 * Bu yüzden aynı ad her zaman aynı UUID'yi verir.
 */
fun offlineUuidOf(username: String): UUID {
    val bytes = ("OfflinePlayer:" + username).toByteArray(StandardCharsets.UTF_8)
    return UUID.nameUUIDFromBytes(bytes)
}

/** Kullanıcı adından offline hesap üretir. Adın geçerli olduğu varsayılır. */
fun offlineAccountOf(username: String): MinecraftAccount {
    val uuid = offlineUuidOf(username)
    return MinecraftAccount(
        id = uuid.toString(),
        type = AccountType.Offline,
        username = username,
        uuid = uuid
    )
}
