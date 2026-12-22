/*
 * Secco Launcher
 * Derived from Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery and contributors)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.movtery.zalithlauncher.ui.screens.content.versions

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.shader.IrisConfigState
import com.movtery.zalithlauncher.game.shader.IrisModInfo
import com.movtery.zalithlauncher.game.shader.ShaderBuiltinProfile
import com.movtery.zalithlauncher.game.shader.ShaderCheckItem
import com.movtery.zalithlauncher.game.shader.ShaderCheckStatus
import com.movtery.zalithlauncher.game.shader.ShaderCheckType
import com.movtery.zalithlauncher.game.shader.ShaderCompatibilityChecker
import com.movtery.zalithlauncher.game.shader.ShaderCompatibilityLevel
import com.movtery.zalithlauncher.game.shader.ShaderCompatibilityResult
import com.movtery.zalithlauncher.game.shader.ShaderError
import com.movtery.zalithlauncher.game.shader.ShaderManagerException
import com.movtery.zalithlauncher.game.shader.ShaderOption
import com.movtery.zalithlauncher.game.shader.ShaderOptionKind
import com.movtery.zalithlauncher.game.shader.ShaderPackDetails
import com.movtery.zalithlauncher.game.shader.ShaderPackManager
import com.movtery.zalithlauncher.game.shader.ShaderPackSummary
import com.movtery.zalithlauncher.game.shader.ShaderProfile
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.CardTitleLayout
import com.movtery.zalithlauncher.ui.components.DefaultSwitch
import com.movtery.zalithlauncher.ui.components.IconTextButton
import com.movtery.zalithlauncher.ui.components.ScalingLabel
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.SimpleEditDialog
import com.movtery.zalithlauncher.ui.components.SimpleTextInputField
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.rememberAnimatedContext
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.versions.layouts.VersionChunkBackground
import com.movtery.zalithlauncher.ui.theme.itemColor
import com.movtery.zalithlauncher.ui.theme.onItemColor
import com.movtery.zalithlauncher.utils.file.formatFileSize
import com.movtery.zalithlauncher.viewmodel.ErrorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private data class DetailSnapshot(
    val irisMod: IrisModInfo?,
    val details: ShaderPackDetails,
    val compatibility: ShaderCompatibilityResult,
    val effectiveValues: Map<String, String>,
    val builtinProfiles: Map<ShaderBuiltinProfile, ShaderProfile>,
    val activeProfile: ShaderBuiltinProfile?
)

private class ShaderManagerViewModel(private val version: Version) : ViewModel() {
    var packs by mutableStateOf<List<ShaderPackSummary>>(emptyList())
        private set
    var irisMod by mutableStateOf<IrisModInfo?>(null)
        private set
    var irisConfig by mutableStateOf(IrisConfigState(null, false))
        private set
    var loading by mutableStateOf(true)
        private set
    var selectedFile by mutableStateOf<String?>(null)
        private set
    var details by mutableStateOf<ShaderPackDetails?>(null)
        private set
    var compatibility by mutableStateOf<ShaderCompatibilityResult?>(null)
        private set
    var values by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var builtinProfiles by mutableStateOf<Map<ShaderBuiltinProfile, ShaderProfile>>(emptyMap())
        private set
    var activeProfile by mutableStateOf<ShaderBuiltinProfile?>(null)
        private set
    var detailLoading by mutableStateOf(false)
        private set
    var glslCacheMb by mutableStateOf<Int?>(null)
        private set

    private var refreshJob: Job? = null
    private var detailJob: Job? = null

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            loading = true
            val snapshot = withContext(Dispatchers.IO) {
                Triple(
                    ShaderPackManager.listSummaries(version),
                    ShaderPackManager.findIrisMod(version),
                    ShaderPackManager.readIrisConfig(version)
                )
            }
            packs = snapshot.first
            irisMod = snapshot.second
            irisConfig = snapshot.third
            loading = false
            if (selectedFile != null) reloadSelected()
        }
    }

    fun refreshCacheInfo() {
        viewModelScope.launch {
            glslCacheMb = withContext(Dispatchers.IO) { ShaderPackManager.readRendererGlslCacheMb() }
        }
    }

    fun openPack(fileName: String) {
        selectedFile = fileName
        reloadSelected()
    }

    fun closePack() {
        detailJob?.cancel()
        selectedFile = null
        details = null
        compatibility = null
        values = emptyMap()
        builtinProfiles = emptyMap()
        activeProfile = null
        detailLoading = false
    }

    fun reloadSelected() {
        val file = selectedFile ?: return
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            detailLoading = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val iris = ShaderPackManager.findIrisMod(version)
                    val d = ShaderPackManager.loadDetails(version, file)
                    val stored = ShaderPackManager.loadOptionValues(version, file)
                    val compat = ShaderCompatibilityChecker.evaluate(
                        version,
                        ShaderPackManager.gameDir(version),
                        d.summary,
                        d,
                        iris
                    )
                    val mapped = ShaderPackManager.mapBuiltinProfiles(d)
                    val effective = ShaderPackManager.effectiveValues(d, stored)
                    val active = ShaderPackManager.detectActiveProfile(d, mapped, effective)
                    DetailSnapshot(iris, d, compat, effective, mapped, active)
                }
            }
            if (selectedFile == file) {
                result.onSuccess { s ->
                    irisMod = s.irisMod
                    details = s.details
                    compatibility = s.compatibility
                    values = s.effectiveValues
                    builtinProfiles = s.builtinProfiles
                    activeProfile = s.activeProfile
                }.onFailure {
                    closePack()
                }
            }
            detailLoading = false
        }
    }

    fun saveOption(option: ShaderOption, value: String, onResult: (Result<Map<String, String>>) -> Unit) {
        val d = details ?: return
        val file = selectedFile ?: return
        if (values[option.name] == value) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ShaderPackManager.setOptionValue(version, file, d, option.name, value)
            }
            result.onSuccess { newValues ->
                values = newValues
                activeProfile = ShaderPackManager.detectActiveProfile(d, builtinProfiles, newValues)
            }
            onResult(result)
        }
    }

    fun resetOptions(onResult: (Result<Map<String, String>>) -> Unit) {
        val d = details ?: return
        val file = selectedFile ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ShaderPackManager.resetOptionValues(version, file)
                    .map { emptyMap<String, String>() }
            }
            result.onSuccess { newValues ->
                values = newValues
                activeProfile = ShaderPackManager.detectActiveProfile(d, builtinProfiles, newValues)
            }
            onResult(result)
        }
    }

    fun applyProfile(
        builtin: ShaderBuiltinProfile,
        onResult: (Result<Map<String, String>>) -> Unit
    ) {
        val d = details ?: return
        val file = selectedFile ?: return
        val profile = builtinProfiles[builtin] ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ShaderPackManager.applyProfile(version, file, d, profile)
            }
            result.onSuccess { newValues ->
                values = newValues
                activeProfile = ShaderPackManager.detectActiveProfile(d, builtinProfiles, newValues)
            }
            onResult(result)
        }
    }
}

private fun shaderErrorRes(error: ShaderError): Int = when (error) {
    ShaderError.INVALID_ZIP -> R.string.shader_error_invalid_zip
    ShaderError.NO_SHADERS_DIR -> R.string.shader_error_no_shaders_dir
    ShaderError.UNSAFE_ENTRY -> R.string.shader_error_unsafe_entry
    ShaderError.TOO_LARGE -> R.string.shader_error_too_large
    ShaderError.DUPLICATE_NAME -> R.string.shader_manager_duplicate_name
    ShaderError.DUPLICATE_CONTENT -> R.string.shader_manager_duplicate_content
    ShaderError.IO_FAILED -> R.string.shader_error_io
    ShaderError.IRIS_NOT_INSTALLED -> R.string.shader_error_iris_missing
    ShaderError.UNSUPPORTED_LOADER -> R.string.shader_error_no_loader
    ShaderError.PACK_NOT_FOUND -> R.string.shader_error_pack_missing
    ShaderError.INVALID_NAME -> R.string.shader_error_invalid_name
    ShaderError.NAME_EXISTS -> R.string.shader_manager_duplicate_name
}

@Composable
private fun rememberShaderManagerViewModel(version: Version) = viewModel(
    key = version.getVersionName() + "_" + version.getGameHome().hashCode() + "_shader_manager"
) {
    ShaderManagerViewModel(version)
}

@Composable
fun ShadersManagerScreen(
    mainScreenKey: TitledNavKey?,
    versionsScreenKey: TitledNavKey?,
    version: Version,
    backToMainScreen: () -> Unit,
    swapToDownload: () -> Unit,
    submitError: (ErrorViewModel.ThrowableMessage) -> Unit
) {
    if (!version.isValid()) {
        backToMainScreen()
        return
    }

    BaseScreen(
        levels1 = listOf(Pair(NestedNavKey.VersionSettings::class.java, mainScreenKey)),
        Triple(NormalNavKey.Versions.ShadersManager, versionsScreenKey, false),
    ) { isVisible ->
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val viewModel = rememberShaderManagerViewModel(version)
        val ctx = rememberAnimatedContext(isVisible = isVisible)
        val shaderpacksDir = remember(version) { ShaderPackManager.shaderpacksDir(version) }

        var query by remember { mutableStateOf("") }
        var renameTarget by remember { mutableStateOf<ShaderPackSummary?>(null) }
        var deleteTarget by remember { mutableStateOf<ShaderPackSummary?>(null) }

        LaunchedEffect(version) {
            viewModel.refresh()
            viewModel.refreshCacheInfo()
        }

        fun showError(error: Throwable) {
            val e = error as? ShaderManagerException
                ?: ShaderManagerException(ShaderError.IO_FAILED, error.message)
            val text = context.getString(shaderErrorRes(e.error)) +
                (e.detail?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }

        fun runAction(block: suspend () -> Unit) {
            scope.launch {
                try {
                    block()
                    viewModel.refresh()
                    viewModel.reloadSelected()
                } catch (e: Exception) {
                    showError(e)
                }
            }
        }

        fun toggleEnable(fileName: String, enable: Boolean) {
            runAction {
                withContext(Dispatchers.IO) {
                    val result = if (enable) {
                        ShaderPackManager.enablePack(version, fileName)
                    } else {
                        ShaderPackManager.disableShaders(version)
                    }
                    result.getOrThrow()
                }
            }
        }

        val importLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetMultipleContents()
        ) { uris ->
            if (uris.isNotEmpty()) {
                scope.launch {
                    var ok = 0
                    val failures = ArrayList<ShaderManagerException>()
                    withContext(Dispatchers.IO) {
                        uris.forEach { uri ->
                            val result = ShaderPackManager.importFromUri(context, version, uri)
                            result.onSuccess { ok++ }.onFailure { error ->
                                failures.add(
                                    error as? ShaderManagerException
                                        ?: ShaderManagerException(ShaderError.IO_FAILED, error.message)
                                )
                            }
                        }
                    }
                    viewModel.refresh()
                    val message = if (failures.isEmpty()) {
                        context.getString(R.string.shader_manager_import_ok, ok)
                    } else {
                        context.getString(R.string.shader_manager_import_partial, ok, failures.size) + " " +
                            failures.joinToString("; ") { context.getString(shaderErrorRes(it.error)) }
                    }
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        }

        // Delete confirmation dialog
        deleteTarget?.let { target ->
            SimpleAlertDialog(
                title = stringResource(R.string.generic_warning),
                text = stringResource(R.string.shader_pack_manage_delete_warning, target.fileName),
                onDismiss = { deleteTarget = null },
                onConfirm = {
                    deleteTarget = null
                    runAction {
                        withContext(Dispatchers.IO) {
                            ShaderPackManager.deletePack(version, target.fileName).getOrThrow()
                        }
                        if (viewModel.selectedFile == target.fileName) viewModel.closePack()
                    }
                }
            )
        }

        // Rename dialog
        renameTarget?.let { target ->
            var newName by remember(target.fileName) {
                mutableStateOf(target.fileName.removeSuffix(".zip"))
            }
            val invalid = viewModel.let { ShaderPackManager.validatePackNameOnly(newName) }
            val exists = File(shaderpacksDir, if (newName.trim().endsWith(".zip", true)) newName.trim() else "${newName.trim()}.zip").exists() &&
                !newName.trim().equals(target.fileName.removeSuffix(".zip"), true)
            SimpleEditDialog(
                title = stringResource(R.string.generic_rename),
                value = newName,
                onValueChange = { newName = it },
                label = { Text(stringResource(R.string.shader_pack_manage_name)) },
                isError = invalid != null || exists,
                supportingText = {
                    when {
                        invalid != null -> Text(stringResource(R.string.shader_error_invalid_name))
                        exists -> Text(stringResource(R.string.shader_pack_manage_exists))
                    }
                },
                singleLine = true,
                onDismissRequest = { renameTarget = null },
                onConfirm = {
                    if (invalid == null && !exists) {
                        renameTarget = null
                        runAction {
                            val oldName = target.fileName
                            val renamed = withContext(Dispatchers.IO) {
                                ShaderPackManager.renamePack(version, oldName, newName).getOrThrow()
                            }
                            if (viewModel.selectedFile == oldName) {
                                viewModel.openPack(renamed)
                            }
                        }
                    }
                }
            )
        }

        VersionChunkBackground(
            modifier = Modifier
                .fillMaxSize()
                .padding(all = 12.dp)
                .animated(ctx),
            paddingValues = PaddingValues()
        ) {
            val selected = viewModel.selectedFile
            if (selected == null) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            modifier = Modifier.weight(1f),
                            text = stringResource(R.string.shader_manager_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        IconButton(onClick = { viewModel.refresh() }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = stringResource(R.string.generic_refresh)
                            )
                        }
                    }

                    InstanceInfoCard(viewModel, version)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SimpleTextInputField(
                            modifier = Modifier.weight(1f),
                            value = query,
                            onValueChange = { query = it },
                            hint = {
                                Text(
                                    text = stringResource(R.string.generic_search),
                                    style = TextStyle(color = MaterialTheme.colorScheme.onSurface).copy(fontSize = 12.sp)
                                )
                            },
                            color = itemColor(),
                            contentColor = onItemColor(),
                            singleLine = true
                        )
                        IconTextButton(
                            onClick = { importLauncher.launch("application/zip") },
                            painter = painterResource(R.drawable.ic_add),
                            text = stringResource(R.string.generic_import)
                        )
                        IconButton(onClick = swapToDownload) {
                            Icon(
                                painter = painterResource(R.drawable.ic_download_2_filled),
                                contentDescription = stringResource(R.string.generic_download)
                            )
                        }
                    }

                    val filtered = remember(viewModel.packs, query) {
                        val q = query.trim()
                        if (q.isEmpty()) viewModel.packs
                        else viewModel.packs.filter {
                            it.fileName.contains(q, true) ||
                                (it.description?.contains(q, true) == true)
                        }
                    }

                    when {
                        viewModel.loading && viewModel.packs.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        viewModel.packs.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                ScalingLabel(text = stringResource(R.string.shader_pack_manage_no_packs))
                            }
                        }
                        filtered.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                ScalingLabel(text = stringResource(R.string.generic_no_matching_items))
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filtered, key = { it.fileName }) { summary ->
                                    ShaderPackRow(
                                        summary = summary,
                                        irisInstalled = viewModel.irisMod != null,
                                        isEnabled = viewModel.irisConfig.enableShaders &&
                                            viewModel.irisConfig.shaderPack == summary.fileName,
                                        onClick = { viewModel.openPack(summary.fileName) },
                                        onToggleEnable = { checked -> toggleEnable(summary.fileName, checked) },
                                        onRename = { renameTarget = summary },
                                        onDelete = { deleteTarget = summary }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val summary = viewModel.details?.summary
                    ?: viewModel.packs.firstOrNull { it.fileName == selected }
                ShaderDetailContent(
                    viewModel = viewModel,
                    summary = summary,
                    onBack = { viewModel.closePack() },
                    onToggleEnable = { checked -> toggleEnable(selected, checked) },
                    onRename = { renameTarget = summary },
                    onDelete = { deleteTarget = summary },
                    showError = { showError(it) }
                )
            }
        }
    }
}

@Composable
private fun InstanceInfoCard(viewModel: ShaderManagerViewModel, version: Version) {
    val loader = remember(version) {
        version.getVersionInfo()?.loaderInfos
            ?.joinToString(", ") { "${it.loader.displayName} ${it.version}".trim() }
            ?.takeIf { it.isNotBlank() }
            ?: version.getVersionInfo()?.primaryLoader?.let { "${it.loader.displayName} ${it.version}".trim() }
    }
    val mc = version.getVersionInfo()?.minecraftVersion ?: version.getVersionName()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = stringResource(R.string.shader_manager_instance_line, mc, loader ?: stringResource(R.string.shader_manager_loader_none)),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = viewModel.irisMod?.let {
                    stringResource(R.string.shader_manager_iris_installed, it.version)
                } ?: stringResource(R.string.shader_manager_iris_missing),
                style = MaterialTheme.typography.bodySmall,
                color = if (viewModel.irisMod != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            val active = viewModel.irisConfig.shaderPack.takeIf { viewModel.irisConfig.enableShaders }
            Text(
                text = if (active != null) {
                    stringResource(R.string.shader_manager_active, active)
                } else {
                    stringResource(R.string.shader_manager_active_none)
                },
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                modifier = Modifier.padding(top = 2.dp),
                text = stringResource(R.string.shader_manager_iris_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun ShaderPackRow(
    summary: ShaderPackSummary,
    irisInstalled: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit,
    onToggleEnable: (Boolean) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = itemColor(),
        contentColor = onItemColor()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = summary.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1
                )
                Text(
                    text = stringResource(
                        R.string.shader_manager_pack_subtitle,
                        summary.version ?: "?",
                        formatFileSize(summary.fileSize)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isEnabled) {
                        StatusBadge(
                            text = stringResource(R.string.shader_manager_badge_enabled),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!summary.valid) {
                        StatusBadge(
                            text = stringResource(R.string.shader_compat_incompatible),
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        val level = when {
                            !irisInstalled -> ShaderCompatibilityLevel.INCOMPATIBLE
                            summary.requiredFeatures.any {
                                it.uppercase() in setOf("COMPUTE_SHADERS", "SSBO", "CUSTOM_IMAGES", "REVERSED_CULLING")
                            } -> ShaderCompatibilityLevel.PARTIALLY_COMPATIBLE
                            else -> ShaderCompatibilityLevel.UNKNOWN
                        }
                        StatusBadge(
                            text = compatLabel(level),
                            color = compatColor(level)
                        )
                    }
                }
            }
            DefaultSwitch(
                checked = isEnabled,
                enabled = irisInstalled && summary.valid,
                onCheckedChange = onToggleEnable
            )
            IconButton(onClick = onRename) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit_outlined),
                    contentDescription = stringResource(R.string.generic_rename)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete_outlined),
                    contentDescription = stringResource(R.string.generic_delete)
                )
            }
        }
    }
}

@Composable
private fun ShaderDetailContent(
    viewModel: ShaderManagerViewModel,
    summary: ShaderPackSummary?,
    onBack: () -> Unit,
    onToggleEnable: (Boolean) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    showError: (Throwable) -> Unit
) {
    val details = viewModel.details
    val compatibility = viewModel.compatibility

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.generic_back)
                )
            }
            Text(
                modifier = Modifier.weight(1f),
                text = summary?.fileName ?: viewModel.selectedFile ?: "",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1
            )
            if (details == null && viewModel.detailLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            } else if (summary != null) {
                DefaultSwitch(
                    checked = viewModel.irisConfig.enableShaders && viewModel.irisConfig.shaderPack == summary.fileName,
                    enabled = viewModel.irisMod != null && summary.valid,
                    onCheckedChange = onToggleEnable
                )
            }
        }

        if (details == null || compatibility == null || summary == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (viewModel.detailLoading) {
                    CircularProgressIndicator()
                } else {
                    ScalingLabel(text = stringResource(R.string.shader_error_pack_missing))
                }
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScrollWithBar(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Overview
            SectionCard(stringResource(R.string.shader_manager_section_overview)) {
                InfoLine(stringResource(R.string.shader_manager_label_version), summary.version ?: "?")
                summary.description?.let {
                    InfoLine(stringResource(R.string.shader_manager_label_description), it)
                }
                InfoLine(stringResource(R.string.shader_manager_label_file), summary.fileName)
                InfoLine(stringResource(R.string.shader_manager_label_size), formatFileSize(summary.fileSize))
                val state = when {
                    viewModel.irisConfig.enableShaders && viewModel.irisConfig.shaderPack == summary.fileName ->
                        stringResource(R.string.shader_manager_badge_enabled)
                    viewModel.irisConfig.shaderPack == summary.fileName ->
                        stringResource(R.string.shader_manager_badge_selected_disabled)
                    else -> stringResource(R.string.shader_manager_badge_not_active)
                }
                InfoLine(stringResource(R.string.shader_manager_label_state), state)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onRename) {
                        Text(stringResource(R.string.generic_rename))
                    }
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.generic_delete))
                    }
                }
            }

            // Compatibility
            SectionCard(stringResource(R.string.shader_manager_section_compatibility)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusBadge(
                        text = compatLabel(compatibility.level),
                        color = compatColor(compatibility.level)
                    )
                    Text(
                        text = stringResource(R.string.shader_manager_compat_no_claim),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                compatibility.checks.forEach { check ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusBadge(
                            text = checkStatusLabel(check.status),
                            color = when (check.status) {
                                ShaderCheckStatus.PASS -> MaterialTheme.colorScheme.primary
                                ShaderCheckStatus.WARN -> MaterialTheme.colorScheme.tertiary
                                ShaderCheckStatus.FAIL -> MaterialTheme.colorScheme.error
                                ShaderCheckStatus.UNKNOWN -> MaterialTheme.colorScheme.outline
                            }
                        )
                        Text(
                            modifier = Modifier.weight(1f),
                            text = checkText(check),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Profiles
            SectionCard(stringResource(R.string.shader_manager_section_profiles)) {
                val mapped = viewModel.builtinProfiles
                val active = viewModel.activeProfile
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = active == ShaderBuiltinProfile.PERFORMANCE,
                        enabled = mapped.containsKey(ShaderBuiltinProfile.PERFORMANCE),
                        onClick = {
                            viewModel.applyProfile(ShaderBuiltinProfile.PERFORMANCE) { result ->
                                result.onFailure(showError)
                            }
                        },
                        label = { Text(stringResource(R.string.shader_manager_profile_performance)) }
                    )
                    FilterChip(
                        selected = active == ShaderBuiltinProfile.BALANCED,
                        enabled = mapped.containsKey(ShaderBuiltinProfile.BALANCED),
                        onClick = {
                            viewModel.applyProfile(ShaderBuiltinProfile.BALANCED) { result ->
                                result.onFailure(showError)
                            }
                        },
                        label = { Text(stringResource(R.string.shader_manager_profile_balanced)) }
                    )
                    FilterChip(
                        selected = active == ShaderBuiltinProfile.QUALITY,
                        enabled = mapped.containsKey(ShaderBuiltinProfile.QUALITY),
                        onClick = {
                            viewModel.applyProfile(ShaderBuiltinProfile.QUALITY) { result ->
                                result.onFailure(showError)
                            }
                        },
                        label = { Text(stringResource(R.string.shader_manager_profile_quality)) }
                    )
                    FilterChip(
                        selected = active == null,
                        onClick = {},
                        label = { Text(stringResource(R.string.shader_manager_profile_custom)) }
                    )
                }
                mapped.entries.forEach { (builtin, profile) ->
                    Text(
                        modifier = Modifier.padding(top = 2.dp),
                        text = stringResource(
                            R.string.shader_manager_profile_uses,
                            builtinLabel(builtin),
                            profile.name
                        ),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (mapped.size < ShaderBuiltinProfile.entries.size) {
                    Text(
                        modifier = Modifier.padding(top = 4.dp),
                        text = stringResource(R.string.shader_manager_profile_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }

            // Settings
            SectionCard(stringResource(R.string.shader_manager_section_settings)) {
                if (details.options.isEmpty()) {
                    Text(
                        text = stringResource(R.string.shader_manager_no_options),
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text(
                        text = stringResource(R.string.shader_manager_settings_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    details.options.forEach { option ->
                        key(option.name) {
                            ShaderOptionRow(
                                option = option,
                                currentValue = viewModel.values[option.name] ?: option.defaultValue,
                                onSave = { value ->
                                    viewModel.saveOption(option, value) { result ->
                                        result.onFailure(showError)
                                    }
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            viewModel.resetOptions { result -> result.onFailure(showError) }
                        }
                    ) {
                        Text(stringResource(R.string.shader_manager_reset_options))
                    }
                }
            }

            // Analysis
            val analysis = details.analysis
            SectionCard(stringResource(R.string.shader_manager_section_analysis)) {
                Text(
                    text = stringResource(R.string.shader_manager_analysis_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                InfoLine(
                    stringResource(R.string.shader_manager_analysis_files),
                    stringResource(R.string.shader_manager_analysis_files_value, analysis.sourceFiles, analysis.sourceLines)
                )
                InfoLine(
                    stringResource(R.string.shader_manager_analysis_texture),
                    analysis.textureSamples.toString()
                )
                InfoLine(stringResource(R.string.shader_manager_analysis_loops), analysis.loops.toString())
                InfoLine(stringResource(R.string.shader_manager_analysis_branches), analysis.branches.toString())
                if (analysis.expensiveMath.isNotEmpty()) {
                    InfoLine(
                        stringResource(R.string.shader_manager_analysis_math),
                        analysis.expensiveMath.entries.joinToString(", ") { "${it.key}×${it.value}" }
                    )
                }
                if (analysis.repeatedExpressions.isNotEmpty()) {
                    Text(
                        modifier = Modifier.padding(top = 4.dp),
                        text = stringResource(R.string.shader_manager_analysis_repeated),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    analysis.repeatedExpressions.forEach { (expr, count) ->
                        Text(
                            text = "$count×  $expr",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                if (analysis.glslVersions.isNotEmpty()) {
                    InfoLine(
                        stringResource(R.string.shader_manager_analysis_glsl),
                        analysis.glslVersions.joinToString(", ")
                    )
                }
            }

            // Renderer shader cache status (read-only)
            SectionCard(stringResource(R.string.shader_manager_section_cache)) {
                InfoLine(
                    stringResource(R.string.shader_manager_cache_glsl),
                    viewModel.glslCacheMb?.let { "$it MB" }
                        ?: stringResource(R.string.shader_manager_cache_default)
                )
                Text(
                    modifier = Modifier.padding(top = 4.dp),
                    text = stringResource(R.string.shader_manager_cache_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ShaderOptionRow(
    option: ShaderOption,
    currentValue: String,
    onSave: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        when (option.kind) {
            ShaderOptionKind.BOOLEAN -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = option.label, style = MaterialTheme.typography.bodyMedium)
                        option.comment?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                    Checkbox(
                        checked = currentValue.equals("true", true),
                        onCheckedChange = { onSave(it.toString()) }
                    )
                }
            }
            ShaderOptionKind.SLIDER -> {
                val values = option.values
                val currentIndex = values.indexOf(currentValue).coerceAtLeast(0)
                var dragValue by remember(option.name, currentValue) {
                    mutableFloatStateOf(currentIndex.toFloat())
                }
                val selectedIndex = dragValue.roundToInt().coerceIn(0, (values.size - 1).coerceAtLeast(0))
                Text(
                    text = option.label + ": " + option.prefix + option.valueLabel(currentValue) + option.suffix,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (values.size > 1) {
                    Slider(
                        value = dragValue,
                        valueRange = 0f..values.lastIndex.toFloat(),
                        steps = (values.size - 2).coerceAtLeast(0),
                        onValueChange = { dragValue = it },
                        onValueChangeFinished = {
                            onSave(values[selectedIndex.coerceIn(values.indices)])
                        }
                    )
                }
                option.comment?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
            ShaderOptionKind.CHOICE -> {
                var expanded by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = option.label, style = MaterialTheme.typography.bodyMedium)
                        option.comment?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                    Box {
                        TextButton(onClick = { expanded = true }) {
                            Text(option.prefix + option.valueLabel(currentValue) + option.suffix)
                        }
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            option.values.forEach { value ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            (if (value == currentValue) "✓ " else "") +
                                                option.valueLabel(value)
                                        )
                                    },
                                    onClick = {
                                        expanded = false
                                        onSave(value)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            modifier = Modifier.width(112.dp),
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        Text(
            modifier = Modifier.weight(1f),
            text = value,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = color.copy(alpha = 0.18f),
        contentColor = color
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            text = text,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun compatLabel(level: ShaderCompatibilityLevel): String = stringResource(
    when (level) {
        ShaderCompatibilityLevel.COMPATIBLE -> R.string.shader_compat_compatible
        ShaderCompatibilityLevel.PARTIALLY_COMPATIBLE -> R.string.shader_compat_partial
        ShaderCompatibilityLevel.INCOMPATIBLE -> R.string.shader_compat_incompatible
        ShaderCompatibilityLevel.UNKNOWN -> R.string.shader_compat_unknown
    }
)

@Composable
private fun compatColor(level: ShaderCompatibilityLevel): Color = when (level) {
    ShaderCompatibilityLevel.COMPATIBLE -> MaterialTheme.colorScheme.primary
    ShaderCompatibilityLevel.PARTIALLY_COMPATIBLE -> MaterialTheme.colorScheme.tertiary
    ShaderCompatibilityLevel.INCOMPATIBLE -> MaterialTheme.colorScheme.error
    ShaderCompatibilityLevel.UNKNOWN -> MaterialTheme.colorScheme.outline
}

@Composable
private fun checkStatusLabel(status: ShaderCheckStatus): String = stringResource(
    when (status) {
        ShaderCheckStatus.PASS -> R.string.shader_check_pass
        ShaderCheckStatus.WARN -> R.string.shader_check_warn
        ShaderCheckStatus.FAIL -> R.string.shader_check_fail
        ShaderCheckStatus.UNKNOWN -> R.string.shader_check_unknown
    }
)

@Composable
private fun checkText(check: ShaderCheckItem): String {
    val title = stringResource(
        when (check.type) {
            ShaderCheckType.PACK_ZIP -> R.string.shader_check_pack_zip
            ShaderCheckType.SHADERS_DIR -> R.string.shader_check_shaders_dir
            ShaderCheckType.MINECRAFT_VERSION -> R.string.shader_check_minecraft
            ShaderCheckType.MOD_LOADER -> R.string.shader_check_loader
            ShaderCheckType.IRIS_MOD -> R.string.shader_check_iris
            ShaderCheckType.REQUIRED_FEATURES -> R.string.shader_check_features
            ShaderCheckType.GLSL_VERSION -> R.string.shader_check_glsl
            ShaderCheckType.OPENGL_REQUIREMENT -> R.string.shader_check_opengl
            ShaderCheckType.RUNTIME_TEST -> R.string.shader_check_runtime
        }
    )
    val extra = when (check.type) {
        ShaderCheckType.PACK_ZIP -> check.arg
        ShaderCheckType.MINECRAFT_VERSION -> check.arg
        ShaderCheckType.MOD_LOADER -> check.arg.ifBlank { stringResource(R.string.shader_manager_loader_none) }
        ShaderCheckType.IRIS_MOD -> check.arg.ifBlank { stringResource(R.string.shader_manager_iris_missing) }
        ShaderCheckType.REQUIRED_FEATURES -> check.arg
        ShaderCheckType.GLSL_VERSION -> check.arg.ifBlank { stringResource(R.string.shader_check_not_declared) }
        ShaderCheckType.OPENGL_REQUIREMENT -> check.arg
        ShaderCheckType.RUNTIME_TEST -> stringResource(R.string.shader_check_runtime_note)
        ShaderCheckType.SHADERS_DIR -> ""
    }
    return if (extra.isBlank()) title else "$title: $extra"
}

@Composable
private fun builtinLabel(profile: ShaderBuiltinProfile): String = stringResource(
    when (profile) {
        ShaderBuiltinProfile.PERFORMANCE -> R.string.shader_manager_profile_performance
        ShaderBuiltinProfile.BALANCED -> R.string.shader_manager_profile_balanced
        ShaderBuiltinProfile.QUALITY -> R.string.shader_manager_profile_quality
    }
)
