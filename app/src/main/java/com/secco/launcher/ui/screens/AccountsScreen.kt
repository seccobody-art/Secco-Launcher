package com.secco.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.secco.launcher.core.accounts.AccountType
import com.secco.launcher.core.accounts.MinecraftAccount
import com.secco.launcher.core.accounts.isValidUsername
import com.secco.launcher.ui.components.GlassPanel
import com.secco.launcher.ui.theme.LocalSeccoStrings
import com.secco.launcher.ui.theme.SeccoAccent
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted

/**
 * Hesaplar ekranı (Faz 3, Adım 1).
 * - Aktif hesap özeti
 * - Offline hesap ekleme (çalışır, kalıcı)
 * - Microsoft giriş düğmesi (iskelet: istemci kimliği eklenince çalışacak)
 * - Kayıtlı hesaplar listesi: seç, sil
 */
@Composable
fun AccountsScreen(
    accounts: List<MinecraftAccount>,
    activeId: String?,
    onAddOffline: (String) -> Unit,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalSeccoStrings.current
    val activeAccount = accounts.firstOrNull { it.id == activeId }

    var username by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var showMicrosoftInfo by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = strings.accountsSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(12.dp))

        // Aktif hesap
        GlassPanel(modifier = Modifier.fillMaxWidth(), strong = true) {
            Text(text = strings.activeAccount, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            if (activeAccount == null) {
                Text(
                    text = strings.noAccountSelected,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurfaceMuted
                )
            } else {
                AccountRowContent(account = activeAccount, showActiveBadge = true)
            }
        }

        Spacer(Modifier.height(12.dp))

        // Offline hesap ekleme
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Text(text = strings.offlineAccount, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                text = strings.offlineAccountSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SeccoOnSurfaceMuted
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it
                    error = null
                },
                label = { Text(text = strings.usernameLabel) },
                placeholder = { Text(text = strings.usernameHint) },
                singleLine = true,
                isError = error != null,
                supportingText = {
                    val message = error
                    if (message != null) {
                        Text(text = message)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val name = username.trim()
                    val problem = when {
                        !isValidUsername(name) -> strings.usernameError
                        accounts.any { it.username.equals(name, ignoreCase = true) } ->
                            strings.accountAlreadyExists
                        else -> null
                    }
                    error = problem
                    if (problem == null) {
                        onAddOffline(name)
                        username = ""
                    }
                },
                enabled = username.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = strings.offlineAddAction)
            }
        }

        Spacer(Modifier.height(12.dp))

        // Microsoft girişi (iskelet)
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Text(text = strings.microsoftAccount, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                text = strings.microsoftSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SeccoOnSurfaceMuted
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { showMicrosoftInfo = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(text = strings.microsoftSignIn)
            }
        }

        Spacer(Modifier.height(12.dp))

        // Kayıtlı hesaplar
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Text(text = strings.savedAccounts, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            if (accounts.isEmpty()) {
                Text(
                    text = strings.noSavedAccounts,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurfaceMuted
                )
            } else {
                accounts.forEachIndexed { index, account ->
                    if (index > 0) {
                        Spacer(Modifier.height(4.dp))
                    }
                    SavedAccountRow(
                        account = account,
                        selected = account.id == activeId,
                        onSelect = { onSelect(account.id) },
                        onRemove = { onRemove(account.id) }
                    )
                }
            }
        }
    }

    if (showMicrosoftInfo) {
        AlertDialog(
            onDismissRequest = { showMicrosoftInfo = false },
            confirmButton = {
                TextButton(onClick = { showMicrosoftInfo = false }) {
                    Text(text = strings.ok)
                }
            },
            title = { Text(text = strings.microsoftNotConfiguredTitle) },
            text = { Text(text = strings.microsoftNotConfiguredBody) }
        )
    }
}

@Composable
private fun SavedAccountRow(
    account: MinecraftAccount,
    selected: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    val strings = LocalSeccoStrings.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onSelect
        )
        AccountRowContent(account = account, showActiveBadge = selected)
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = strings.removeAccount,
                tint = SeccoOnSurfaceMuted
            )
        }
    }
}

@Composable
private fun AccountRowContent(
    account: MinecraftAccount,
    showActiveBadge: Boolean
) {
    val strings = LocalSeccoStrings.current
    val typeLabel = when (account.type) {
        AccountType.Offline -> strings.accountTypeOffline
        AccountType.Microsoft -> strings.accountTypeMicrosoft
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(SeccoAccent.copy(alpha = 0.22f))
                .border(1.dp, SeccoAccent.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = account.username.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                   color = Color.White
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = account.username,
                    style = MaterialTheme.typography.titleMedium
                )
                if (showActiveBadge) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = strings.activeBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = SeccoAccent
                    )
                }
            }
            Text(
                text = typeLabel + "  •  " + account.uuid.toString().take(8),
                style = MaterialTheme.typography.labelSmall,
                color = SeccoOnSurfaceMuted
            )
        }
    }
}
