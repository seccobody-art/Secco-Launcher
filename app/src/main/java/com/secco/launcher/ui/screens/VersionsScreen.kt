package com.secco.launcher.ui.screens

import android.widget.Toast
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
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.secco.launcher.ui.components.ChipGroup
import com.secco.launcher.ui.components.DottedDivider
import com.secco.launcher.ui.components.GradientIconBox
import com.secco.launcher.ui.components.GradientPill
import com.secco.launcher.ui.components.MonoLabel
import com.secco.launcher.ui.components.SeccoPanel
import com.secco.launcher.ui.components.SeccoPill
import com.secco.launcher.ui.components.SectionHeader
import com.secco.launcher.ui.components.StatusBadge
import com.secco.launcher.ui.theme.LocalSeccoStrings
import com.secco.launcher.ui.theme.SeccoGradientEnd
import com.secco.launcher.ui.theme.SeccoMonoTiny
import com.secco.launcher.ui.theme.SeccoOnSurface
import com.secco.launcher.ui.theme.SeccoOnSurfaceMuted
import com.secco.launcher.ui.theme.SeccoPanelBorder
import com.secco.launcher.ui.theme.SeccoStrings

/** Sürüm türü. */
private enum class VersionType { Release, Snapshot }

/** Listede gösterilen tek bir Minecraft Java sürümü. */
private data class SeccoVersion(
    val id: String,
    val type: VersionType,
    val released: String,
    val legacy: Boolean = false
)

/**
 * Yerel sürüm kataloğu.
 * Faz 4'te bu liste Mojang sürüm manifestosundan (version_manifest_v2.json) okunacak.
 * O zamana kadar gerçek Java sürüm kimlikleri ve çıkış tarihleri kullanılır.
 */
private val versionCatalog: List<SeccoVersion> = listOf(
    SeccoVersion("1.21.4", VersionType.Release, "2024-12-03"),
    SeccoVersion("1.21.3", VersionType.Release, "2024-10-23"),
    SeccoVersion("1.21.1", VersionType.Release, "2024-08-08"),
    SeccoVersion("1.20.6", VersionType.Release, "2024-04-29"),
    SeccoVersion("1.20.4", VersionType.Release, "2023-12-07"),
    SeccoVersion("1.20.1", VersionType.Release, "2023-06-12"),
    SeccoVersion("1.19.4", VersionType.Release, "2023-03-14"),
    SeccoVersion("1.18.2", VersionType.Release, "2022-02-28"),
    SeccoVersion("1.16.5", VersionType.Release, "2021-01-14"),
    SeccoVersion("1.12.2", VersionType.Release, "2017-09-18", legacy = true),
    SeccoVersion("1.8.9", VersionType.Release, "2015-12-09", legacy = true),
    SeccoVersion("1.7.10", VersionType.Release, "2014-06-26", legacy = true),
    SeccoVersion("24w14a", VersionType.Snapshot, "2024-04-03"),
    SeccoVersion("23w45a", VersionType.Snapshot, "2023-11-08"),
    SeccoVersion("22w42a", VersionType.Snapshot, "2022-10-19")
)

/**
 * Sürümler sayfası ("HANGAR //").
 * Üstte arama, tür filtreleri ve seçili sürüm paneli; altta sürüm kartları ızgarası.
 * Geniş ekranda 3, orta ekranda 2, dar ekranda 1 sütun.
 */
@Composable
fun VersionsScreen(modifier: Modifier = Modifier) {
    val strings = LocalSeccoStrings.current
    val context = LocalContext.current
    val toast: (String) -> Unit = { message ->
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(0) }
    var page by rememberSaveable { mutableStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }

    val filtered = remember(query, filter) {
        versionCatalog.filter { version ->
            val matchesQuery = query.isBlank() ||
                version.id.contains(query.trim(), ignoreCase = true)
            val matchesFilter = when (filter) {
                1 -> version.type == VersionType.Release && !version.legacy
                2 -> version.type == VersionType.Snapshot
                3 -> version.legacy
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val pageSize = 6
    val pageCount = maxOf(1, (filtered.size + pageSize - 1) / pageSize)
    val safePage = page.coerceIn(0, pageCount - 1)
    val visible = filtered.drop(safePage * pageSize).take(pageSize)
    val selected = versionCatalog.firstOrNull { it.id == selectedId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(
                label = "HANGAR //",
                title = strings.versionsTitle,
                modifier = Modifier.weight(1f)
            )
            StatusBadge(text = "${versionCatalog.size} ${strings.versionsCountSuffix}")
        }

        SearchField(
            query = query,
            hint = strings.versionsSearchHint,
            onQueryChange = {
                query = it
                page = 0
            },
            modifier = Modifier.fillMaxWidth()
        )

        ChipGroup(
            options = listOf(
                strings.versionsFilterAll,
                strings.versionsFilterRelease,
                strings.versionsFilterSnapshot,
                strings.versionsFilterOld
            ),
            selectedIndex = filter,
            onSelect = {
                filter = it
                page = 0
            }
        )

        if (selected != null) {
            SelectedVersionPanel(
                version = selected,
                strings = strings,
                onDownload = { toast(strings.versionsDownloadStarted) },
                onSettings = { toast(strings.notReadyToast) },
                onClose = { selectedId = null }
            )
        }

        MonoLabel(
            text = "${filtered.size} ${strings.versionsCountSuffix}",
            color = SeccoGradientEnd
        )

        if (visible.isEmpty()) {
            SeccoPanel(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = strings.versionsEmpty,
                    style = MaterialTheme.typography.titleMedium,
                    color = SeccoOnSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.versionsEmptyHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurfaceMuted
                )
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columns = when {
                    maxWidth >= 900.dp -> 3
                    maxWidth >= 620.dp -> 2
                    else -> 1
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    visible.chunked(columns).forEach { rowVersions ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            rowVersions.forEach { version ->
                                VersionCard(
                                    modifier = Modifier.weight(1f),
                                    version = version,
                                    strings = strings,
                                    selected = version.id == selectedId,
                                    onClick = { selectedId = version.id }
                                )
                            }
                            repeat(columns - rowVersions.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Pager(
                page = safePage,
                pageCount = pageCount,
                strings = strings,
                onPage = { page = it }
            )
        }
    }
}

/** Arama alanı: cam zemin, büyüteç, ipucu yazısı. */
@Composable
private fun SearchField(
    query: String,
    hint: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x33000000))
            .border(1.dp, SeccoPanelBorder.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = SeccoOnSurfaceMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurfaceMuted
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = SeccoOnSurface,
                    fontSize = MaterialTheme.typography.bodyLarge.fontSize
                ),
                cursorBrush = SolidColor(SeccoGradientEnd),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Sürüm kartı: tür, kimlik, çıkış tarihi ve seç düğmesi. */
@Composable
private fun VersionCard(
    modifier: Modifier,
    version: SeccoVersion,
    strings: SeccoStrings,
    selected: Boolean,
    onClick: () -> Unit
) {
    val typeLabel = when (version.type) {
        VersionType.Release -> strings.versionsTypeRelease
        VersionType.Snapshot -> strings.versionsTypeSnapshot
    }

    SeccoPanel(
        modifier = modifier.clickable(onClick = onClick),
        corner = 22.dp,
        borderColor = if (selected) SeccoGradientEnd else SeccoPanelBorder,
        glow = selected
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GradientIconBox(
                icon = Icons.Rounded.Layers,
                size = 38.dp
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                MonoLabel(text = typeLabel, color = SeccoGradientEnd)
                Text(
                    text = version.id,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SeccoOnSurface
                )
            }
            if (version.legacy) {
                StatusBadge(text = strings.versionsLegacyBadge)
            }
        }
        Spacer(Modifier.height(10.dp))
        DottedDivider()
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.versionsReleasedLabel,
                    style = SeccoMonoTiny,
                    color = SeccoOnSurfaceMuted
                )
                Text(
                    text = version.released,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeccoOnSurface
                )
            }
            SeccoPill(
                text = if (selected) strings.versionsSelected else strings.versionsSelect,
                selected = selected,
                onClick = onClick
            )
        }
    }
}

/** Seçili sürüm paneli: büyük kimlik, tarih, indir ve ayarlar. */
@Composable
private fun SelectedVersionPanel(
    version: SeccoVersion,
    strings: SeccoStrings,
    onDownload: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit
) {
    SeccoPanel(modifier = Modifier.fillMaxWidth(), corner = 26.dp, glow = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonoLabel(text = "MC // ${version.id}", color = SeccoGradientEnd)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = strings.versionsClose,
                    tint = SeccoOnSurfaceMuted
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = version.id,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = SeccoOnSurface
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${strings.versionsReleasedLabel}: ${version.released}",
            style = MaterialTheme.typography.bodyMedium,
            color = SeccoOnSurfaceMuted
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradientPill(
                text = strings.versionsDownload,
                icon = Icons.Rounded.Download,
                onClick = onDownload
            )
            SeccoPill(
                text = strings.versionsSettings,
                selected = false,
                icon = Icons.Rounded.Settings,
                onClick = onSettings
            )
        }
    }
}

/** Sayfa geçişi: ‹ 1 / 2 › */
@Composable
private fun Pager(
    page: Int,
    pageCount: Int,
    strings: SeccoStrings,
    onPage: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { if (page > 0) onPage(page - 1) },
            enabled = page > 0,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = strings.versionsPrev,
                tint = if (page > 0) SeccoOnSurface else SeccoOnSurfaceMuted.copy(alpha = 0.4f)
            )
        }
        Text(
            text = "${page + 1} / $pageCount",
            style = SeccoMonoTiny,
            color = SeccoGradientEnd,
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0x33000000))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        )
        IconButton(
            onClick = { if (page < pageCount - 1) onPage(page + 1) },
            enabled = page < pageCount - 1,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = strings.versionsNext,
                tint = if (page < pageCount - 1) SeccoOnSurface
                else SeccoOnSurfaceMuted.copy(alpha = 0.4f)
            )
        }
    }
}
