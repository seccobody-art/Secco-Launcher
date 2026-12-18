/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.content.settings

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.nonInteractiveScrollbar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movtery.layer_controller.utils.newRandomFileName
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.control.ControlData
import com.movtery.zalithlauncher.game.control.ControlManager
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.AnimatedDirection
import com.movtery.zalithlauncher.ui.components.AnimatedRow
import com.movtery.zalithlauncher.ui.components.BackgroundCard
import com.movtery.zalithlauncher.ui.components.CardTitleLayout
import com.movtery.zalithlauncher.ui.components.EdgeDirection
import com.movtery.zalithlauncher.ui.components.IconTextButton
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.ScalingActionButton
import com.movtery.zalithlauncher.ui.components.ScalingLabel
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.elements.ImportMultipleFileButton
import com.movtery.zalithlauncher.ui.theme.itemColor
import com.movtery.zalithlauncher.ui.theme.onItemColor
import com.movtery.zalithlauncher.utils.animation.getAnimateTween
import com.movtery.zalithlauncher.utils.file.shareFile
import com.movtery.zalithlauncher.utils.string.getMessageOrToString
import com.movtery.zalithlauncher.viewmodel.ErrorViewModel
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.io.FileUtils
import java.io.File

private sealed interface ControlOperation {
    data object None : ControlOperation
    /** 删除控制布局 */
    data class Delete(val data: ControlData) : ControlOperation
}

private class ControlViewModel : ViewModel() {
    var operation by mutableStateOf<ControlOperation>(ControlOperation.None)

    fun copyNew(
        data: ControlData,
        submitError: (Exception) -> Unit
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val file = File(PathManager.DIR_CONTROL_LAYOUTS, "${newRandomFileName()}.json")
                try {
                    data.file.copyTo(file, overwrite = true)
                } catch (e: Exception) {
                    submitError(e)
                    FileUtils.deleteQuietly(file)
                }
                ControlManager.refresh()
            }
        }
    }

    override fun onCleared() {
        viewModelScope.cancel()
    }
}

@Composable
private fun rememberControlViewModel() = viewModel(
    key = NormalNavKey.Settings.ControlManager.toString()
) {
    ControlViewModel()
}

@Composable
fun ControlManageScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?,
    eventViewModel: EventViewModel,
    submitError: (ErrorViewModel.ThrowableMessage) -> Unit
) {
    val viewModel = rememberControlViewModel()
    val dataList by ControlManager.dataList.collectAsStateWithLifecycle()
    val context = LocalContext.current

    when (val operation = viewModel.operation) {
        is ControlOperation.None -> {}
        is ControlOperation.Delete -> {
            val data = operation.data
            SimpleAlertDialog(
                title = stringResource(R.string.generic_warning),
                text = stringResource(R.string.control_manage_delete_message, data.displayName),
                onDismiss = {
                    viewModel.operation = ControlOperation.None
                },
                onConfirm = {
                    ControlManager.deleteControl(data)
                    viewModel.operation = ControlOperation.None
                }
            )
        }
    }

    BaseScreen(
        Triple(key, mainScreenKey, false),
        Triple(NormalNavKey.Settings.ControlManager, settingsScreenKey, false)
    ) { isVisible ->
        val selectedLayout by ControlManager.selectedLayout.collectAsStateWithLifecycle()
        val isRefreshing by ControlManager.isRefreshing.collectAsStateWithLifecycle()

        AnimatedRow(
            modifier = Modifier
                .fillMaxSize()
                .padding(all = 12.dp),
            isVisible = isVisible
        ) {
            AnimatedItem { ctx ->
                ControlLayoutList(
                    modifier = Modifier
                        .weight(0.5f)
                        .animated(ctx, from = AnimatedDirection.Right),
                    dataList = dataList,
                    isLoading = isRefreshing,
                    onRefresh = {
                        ControlManager.refresh()
                    },
                    onCopy = { data ->
                        viewModel.copyNew(data) { e ->
                            submitError(
                                ErrorViewModel.ThrowableMessage(
                                    title = androidText(R.string.control_manage_failed_to_save),
                                    message = androidText(e.getMessageOrToString())
                                )
                            )
                        }
                    },
                    onDelete = { data ->
                        viewModel.operation = ControlOperation.Delete(data)
                    },
                    eventViewModel = eventViewModel,
                )
            }

            AnimatedItem { ctx ->
                ControlLayoutInfo(
                    modifier = Modifier
                        .weight(0.5f)
                        .animated(ctx, from = AnimatedDirection.Right),
                    isLoading = isRefreshing,
                    data = selectedLayout,
                    onShareLayout = { data ->
                        shareFile(context, data.file)
                    }
                )
            }
        }
    }
}

/**
 * 左侧：控制布局展示列表
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ControlLayoutList(
    modifier: Modifier = Modifier,
    dataList: List<ControlData>,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onCopy: (ControlData) -> Unit,
    onDelete: (ControlData) -> Unit,
    eventViewModel: EventViewModel,
) {
    BackgroundCard(
        modifier = modifier.fillMaxHeight(),
        shape = MaterialTheme.shapes.extraLarge
    ) {
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
        } else {
            ControlListHeader(
                modifier = Modifier.fillMaxWidth(),
                onRefresh = onRefresh,
                eventViewModel = eventViewModel,
            )

            if (dataList.isNotEmpty()) {
                val scrollState = rememberLazyListState()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .nonInteractiveScrollbar(
                            state = scrollState.scrollIndicatorState!!,
                            orientation = Orientation.Vertical,
                        ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    state = scrollState,
                ) {
                    items(dataList) { data ->
                        ControlLayoutItem(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            data = data,
                            selected = data.file.name == AllSettings.controlLayout.state,
                            onSelected = { ControlManager.selectControl(data) },
                            onCopy = { onCopy(data) },
                            onDelete = { onDelete(data) }
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    ScalingLabel(text = stringResource(R.string.control_manage_list_empty))
                }
            }
        }
    }
}

/**
 * 左侧：控制布局列表顶部操作栏
 */
@Composable
private fun ControlListHeader(
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit,
    eventViewModel: EventViewModel,
) {
    CardTitleLayout {
        val scrollState = rememberScrollState()

        Row(
            modifier = Modifier
                .fadeEdge(
                    state = scrollState,
                    length = 32.dp,
                    direction = EdgeDirection.Horizontal
                )
                .then(
                    modifier
                        .horizontalScroll(state = scrollState)
                        .padding(all = 8.dp)
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTextButton(
                onClick = onRefresh,
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = stringResource(R.string.generic_refresh),
                text = stringResource(R.string.generic_refresh),
            )
            ImportMultipleFileButton(
                extension = "json",
                progressUris = { uris ->
                    eventViewModel.sendEvent(EventViewModel.Event.ImportControls(uris))
                }
            )
        }
    }
}

/**
 * 控制布局单项外观
 */
@Composable
private fun ControlLayoutItem(
    modifier: Modifier = Modifier,
    data: ControlData,
    selected: Boolean,
    onSelected: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    color: Color = itemColor(),
    contentColor: Color = onItemColor(),
) {
    val scale = remember { androidx.compose.animation.core.Animatable(initialValue = 0.95f) }
    LaunchedEffect(Unit) {
        scale.animateTo(targetValue = 1f, animationSpec = getAnimateTween())
    }
    Surface(
        modifier = modifier.graphicsLayer(scaleY = scale.value, scaleX = scale.value),
        color = color,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.large,
        onClick = {
            if (selected) return@Surface
            onSelected()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape = MaterialTheme.shapes.large)
                .padding(all = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                enabled = data.isSupport,
                onClick = {
                    if (selected) return@RadioButton
                    onSelected()
                }
            )
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarqueeText(
                        modifier = Modifier.weight(1f, fill = false),
                        text = data.displayName,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                MarqueeText(
                    text = data.file.name,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            //复制
            IconButton(
                onClick = onCopy
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_copy_all_outlined),
                    contentDescription = stringResource(R.string.generic_copy)
                )
            }
            //删除
            IconButton(
                onClick = onDelete
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete_outlined),
                    contentDescription = stringResource(R.string.generic_delete)
                )
            }
        }
    }
}

/**
 * 右侧：控制布局详细信息
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ControlLayoutInfo(
    modifier: Modifier = Modifier,
    isLoading: Boolean,
    data: ControlData? = null,
    onShareLayout: (ControlData) -> Unit
) {
    BackgroundCard(
        modifier = modifier.fillMaxHeight(),
        shape = MaterialTheme.shapes.extraLarge
    ) {
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
        } else if (data == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                ScalingLabel(text = stringResource(R.string.control_manage_info_empty))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(all = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = itemColor(),
                    contentColor = onItemColor(),
                    shape = MaterialTheme.shapes.large
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(all = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.control_manage_create_new_name),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        MarqueeText(
                            modifier = Modifier.weight(1f),
                            text = data.displayName,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = itemColor(),
                    contentColor = onItemColor(),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(all = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.control_manage_info_description),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Zalith Launcher 1 / Mojo Launcher / PojavLauncher layout",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ScalingActionButton(
                        onClick = { onShareLayout(data) }
                    ) {
                        MarqueeText(
                            text = stringResource(R.string.generic_share)
                        )
                    }
                }
            }
        }
    }
}
