package com.secco.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secco.launcher.core.accounts.AccountType
import com.secco.launcher.core.accounts.MinecraftAccount
import com.secco.launcher.core.accounts.isValidUsername
import com.secco.launcher.ui.components.DottedDivider
import com.secco.launcher.ui.components.GradientPill
import com.secco.launcher.ui.components.MonoLabel
import com.secco.launcher.ui.components.SeccoModal
import com.secco.launcher.ui.components.SeccoPanel
import com.secco.launcher.ui.components.SeccoPill
import com.secco.launcher.ui.components.SectionHeader
import com.secco.launcher.ui.components.StatusBadge
import com.secco.launcher.ui.theme.LocalSeccoStrings
import com.secco.launcher.ui.theme.SeccoEly
import com.secco.launcher.ui.theme.SeccoGradientEnd
import com.secco.launcher.ui.theme.SeccoGradientStart
import com.secco.launcher.ui.theme.SeccoMicrosoft
import com.secco.launcher.ui.theme.SeccoMonoTiny
import com.secco.launcher.ui.theme.SeccoOffline
import com.secco.launcher.ui.theme.SeccoOnSurface
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted
import com.secco.launcher.ui.theme.SeccoPanelBorder

/**
 * Hesaplar sayfası ("PROFILES //"), v3 cam tasarımı.
 * - Aktif hesap paneli ve skin önizlemesi
 * - Üç giriş yöntemi: Microsoft, Ely.by, Offline
 * - Kayıtlı hesaplar: seç, aktif yap, sil
 *
 * Microsoft ve Ely.by girişi şimdilik bilgi penceresi açar.
 * Gerçek giriş zinciri Faz 3 Adım 2-3'te bağlanacak.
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
    var showOffline by rememberSaveable { mutableStateOf(false) }
    var showMicrosoft by rememberSaveable { mutableStateOf(false) }
    var showEly by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(
                label = strings.accountsLabel,
                title = strings.accountsTitle,
                modifier = Modifier.weight(1f)
            )
            StatusBadge(text = "${accounts.size}")
        }

        Text(
            text = strings.accountsSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SeccoOnSurfaceMuted
        )

        // Aktif hesap paneli
        SeccoPanel(
            modifier = Modifier.fillMaxWidth(),
            corner = 26.dp,
            glow = true,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonoLabel(text = strings.accountsActiveLabel, color = SeccoGradientEnd)
                Spacer(Modifier.weight(1f))
                if (activeAccount != null) {
                    StatusBadge(text = strings.activeBadge, color = SeccoGradientEnd)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (activeAccount == null) {
                Text(
                    text = strings.noAccountSelected,
                    style = MaterialTheme.typography.titleMedium,
                    color = SeccoOnSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.noSavedAccounts,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurfaceMuted
                )
            } else {
                ActiveAccountBody(account = activeAccount)
            }
        }

        // Giriş yöntemleri
        MonoLabel(text = strings.accountsMethodLabel, color = SeccoGradientEnd)

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 700.dp
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MethodCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.AccountCircle,
                        accent = SeccoMicrosoft,
                        title = strings.microsoftAccount,
                        description = strings.microsoftSubtitle,
                        onClick = { showMicrosoft = true }
                    )
                    MethodCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Public,
                        accent = SeccoEly,
                        title = strings.accountsElyTitle,
                        description = strings.accountsElySubtitle,
                        onClick = { showEly = true }
                    )
                    MethodCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Person,
                        accent = SeccoOffline,
                        title = strings.offlineAccount,
                        description = strings.offlineAccountSubtitle,
                        onClick = { showOffline = true }
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MethodCard(
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.AccountCircle,
                        accent = SeccoMicrosoft,
                        title = strings.microsoftAccount,
                        description = strings.microsoftSubtitle,
                        onClick = { showMicrosoft = true }
                    )
                    MethodCard(
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.Public,
                        accent = SeccoEly,
                        title = strings.accountsElyTitle,
                        description = strings.accountsElySubtitle,
                        onClick = { showEly = true }
                    )
                    MethodCard(
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.Person,
                        accent = SeccoOffline,
                        title = strings.offlineAccount,
                        description = strings.offlineAccountSubtitle,
                        onClick = { showOffline = true }
                    )
                }
            }
        }

        // Kayıtlı hesaplar
        MonoLabel(text = strings.savedAccounts, color = SeccoGradientEnd)

        SeccoPanel(modifier = Modifier.fillMaxWidth(), corner = 24.dp) {
            if (accounts.isEmpty()) {
                Text(
                    text = strings.noSavedAccounts,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurfaceMuted
                )
            } else {
                accounts.forEachIndexed { index, account ->
                    if (index > 0) {
                        Spacer(Modifier.height(10.dp))
                        DottedDivider()
                        Spacer(Modifier.height(10.dp))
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

    if (showOffline) {
        SeccoModal(
            label = strings.accountsMethodLabel,
            title = strings.offlineAccount,
            onDismiss = { showOffline = false },
            actions = {
                SeccoPill(
                    text = strings.accountsCancel,
                    selected = false,
                    onClick = { showOffline = false }
                )
                GradientPill(
                    text = strings.offlineAddAction,
                    enabled = username.isNotBlank(),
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
                            showOffline = false
                        }
                    }
                )
            }
        ) {
            Text(
                text = strings.offlineAccountSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SeccoOnSurfaceMuted
            )
            Spacer(Modifier.height(12.dp))
            MonoLabel(text = strings.usernameLabel, color = SeccoOnSurfaceMuted)
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x33000000))
                    .border(
                        1.dp,
                        if (error != null) Color(0xFFFF6B6B) else SeccoPanelBorder.copy(alpha = 0.35f),
                        RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                if (username.isEmpty()) {
                    Text(
                        text = strings.usernameHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SeccoOnSurfaceMuted
                    )
                }
                BasicTextField(
                    value = username,
                    onValueChange = {
                        username = it
                        error = null
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = SeccoOnSurface,
                        fontSize = MaterialTheme.typography.bodyLarge.fontSize
                    ),
                    cursorBrush = SolidColor(SeccoGradientEnd),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            val message = error
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFFF8A7A)
                )
            }
        }
    }

    if (showMicrosoft) {
        SeccoModal(
            label = "MICROSOFT //",
            title = strings.microsoftNotConfiguredTitle,
            onDismiss = { showMicrosoft = false },
            actions = {
                GradientPill(
                    text = strings.ok,
                    onClick = { showMicrosoft = false }
                )
            }
        ) {
            Text(
                text = strings.microsoftNotConfiguredBody,
                style = MaterialTheme.typography.bodyMedium,
                color = SeccoOnSurfaceMuted
            )
        }
    }

    if (showEly) {
        SeccoModal(
            label = "ELY.BY //",
            title = strings.accountsElyInfoTitle,
            onDismiss = { showEly = false },
            actions = {
                GradientPill(
                    text = strings.ok,
                    onClick = { showEly = false }
                )
            }
        ) {
            Text(
                text = strings.accountsElyInfoBody,
                style = MaterialTheme.typography.bodyMedium,
                color = SeccoOnSurfaceMuted
            )
        }
    }
}

/** Aktif hesap: solda skin önizlemesi, sağda ad, tür ve UUID. */
@Composable
private fun ActiveAccountBody(account: MinecraftAccount) {
    val strings = LocalSeccoStrings.current
    val accent = accentOf(account.type)
    val typeLabel = typeLabelOf(account.type)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SkinPreview(account = account, accent = accent)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            MonoLabel(text = typeLabel, color = accent)
            Spacer(Modifier.height(2.dp))
            Text(
                text = account.username,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = SeccoOnSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${strings.accountsUuidLabel}: ${account.uuid.toString().take(8)}",
                style = SeccoMonoTiny,
                color = SeccoOnSurfaceMuted
            )
            Spacer(Modifier.height(10.dp))
            MonoLabel(text = strings.accountsSkinLabel, color = SeccoGradientEnd)
            Spacer(Modifier.height(2.dp))
            Text(
                text = strings.accountsSkinNote,
                style = MaterialTheme.typography.bodyMedium,
                color = SeccoOnSurfaceMuted
            )
        }
    }
}

/**
 * Deri önizlemesi. Gerçek deri dosyası henüz indirilmediği için
 * gradyan bir siluet çizilir: baş, gövde ve kollar.
 */
@Composable
private fun SkinPreview(account: MinecraftAccount, accent: Color) {
    Box(
        modifier = Modifier
            .size(width = 96.dp, height = 128.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0x33000000))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.linearGradient(listOf(SeccoGradientStart, SeccoGradientEnd))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = account.username.take(1).uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A0B04)
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(width = 7.dp, height = 40.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent.copy(alpha = 0.55f))
                )
                Spacer(Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .size(width = 30.dp, height = 40.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent.copy(alpha = 0.35f))
                )
                Spacer(Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .size(width = 7.dp, height = 40.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent.copy(alpha = 0.55f))
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 26.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.45f))
                )
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 26.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.45f))
                )
            }
        }
    }
}

/** Giriş yöntemi kartı: renkli ikon, başlık, açıklama ve ›. */
@Composable
private fun MethodCard(
    modifier: Modifier,
    icon: ImageVector,
    accent: Color,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    SeccoPanel(
        modifier = modifier.clickable(onClick = onClick),
        corner = 22.dp,
        borderColor = accent.copy(alpha = 0.45f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.18f))
                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SeccoOnSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurfaceMuted
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = SeccoOnSurfaceMuted
            )
        }
    }
}

/** Kayıtlı hesap satırı: avatar, ad, tür, aktif yap ve sil. */
@Composable
private fun SavedAccountRow(
    account: MinecraftAccount,
    selected: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    val strings = LocalSeccoStrings.current
    val accent = accentOf(account.type)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.2f))
                .border(1.dp, accent.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = account.username.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SeccoOnSurface
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.username,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = SeccoOnSurface
            )
            Text(
                text = typeLabelOf(account.type) + "  •  " + account.uuid.toString().take(8),
                style = SeccoMonoTiny,
                color = SeccoOnSurfaceMuted
            )
        }
        if (selected) {
            StatusBadge(text = strings.activeBadge, color = SeccoGradientEnd)
        } else {
            SeccoPill(
                text = strings.accountsMakeActive,
                selected = false,
                onClick = onSelect
            )
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = strings.removeAccount,
                tint = SeccoOnSurfaceMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun accentOf(type: AccountType): Color = when (type) {
    AccountType.Microsoft -> SeccoMicrosoft
    AccountType.Offline -> SeccoOffline
}

@Composable
private fun typeLabelOf(type: AccountType): String {
    val strings = LocalSeccoStrings.current
    return when (type) {
        AccountType.Microsoft -> strings.accountTypeMicrosoft
        AccountType.Offline -> strings.accountTypeOffline
    }
}
