@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.blens.ui.scan

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blens.core.model.ScanState
import com.blens.core.model.SignalTier
import com.blens.core.model.Source
import com.blens.core.permissions.BluetoothPermissions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    onBack: () -> Unit,
    onDeviceClick: (String) -> Unit,
    viewModel: ScanViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var permissionGranted by remember { mutableStateOf(BluetoothPermissions.hasAll(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        permissionGranted = result.values.all { it } || BluetoothPermissions.hasAll(context)
    }

    var searchValue by remember { mutableStateOf(TextFieldValue(ui.query)) }
    var sortSheetVisible by remember { mutableStateOf(false) }
    var anchorKey by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = ui.searching) { viewModel.closeSearch() }

    // 外部清除/恢复 query 时同步输入框
    LaunchedEffect(ui.query) {
        if (searchValue.text != ui.query) {
            searchValue = TextFieldValue(ui.query, selection = TextRange(ui.query.length))
        }
    }

    // 用户滚动：滚动期间持续冻结，停止滚动后再延 3 秒
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            viewModel.onScrollStateChanged(scrolling)
        }
    }

    // 退出搜索后按"锚点设备"恢复滚动位置（不能按 index 恢复，数据集已变化）
    LaunchedEffect(ui.searching) {
        if (ui.searching) {
            anchorKey = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
        } else {
            val target = anchorKey
            anchorKey = null
            if (target != null) {
                val index = ui.items.indexOfFirst { it.itemKey == target }
                if (index >= 0) listState.scrollToItem(index)
            }
        }
    }

    Scaffold(
        topBar = {
            if (ui.searching) {
                SearchBar(
                    value = searchValue,
                    onValueChange = { value ->
                        searchValue = value
                        // 拼音 IME 组词期间不触发过滤，避免字母噪声
                        if (value.composition == null) viewModel.onQueryChange(value.text)
                    },
                    onExit = { viewModel.closeSearch() },
                    onClear = {
                        searchValue = TextFieldValue("")
                        viewModel.onQueryChange("")
                    },
                )
            } else {
                TopAppBar(
                    title = { Text("蓝牙透镜") },
                    navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                    actions = {
                        IconButton(onClick = { viewModel.openSearch() }) {
                            Icon(Icons.Filled.Search, contentDescription = "搜索设备名称")
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            ScanStatusCard(
                state = ui,
                onToggle = viewModel::toggleScan,
                onOpenSort = { sortSheetVisible = true },
                onToggleLock = viewModel::toggleLock,
                onRetry = viewModel::retry,
            )

            // 筛选与搜索正交叠加：搜索期间也保留筛选入口
            FilterChips(
                selected = ui.sourceFilter,
                onSelect = viewModel::onFilterChange,
            )

            if (ui.hiddenByFilterCount > 0) {
                Text(
                    text = if (ui.searchMode) {
                        "有 ${ui.hiddenByFilterCount} 个结果被筛选条件隐藏，选择「全部」查看"
                    } else {
                        "有 ${ui.hiddenByFilterCount} 台设备被筛选条件隐藏，选择「全部」查看"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            when {
                !permissionGranted -> PermissionPrompt {
                    val required = BluetoothPermissions.required().toTypedArray()
                    permissionLauncher.launch(required)
                }

                ui.scanState == ScanState.ERROR && !ui.hasDevices -> ErrorContent(
                    onRetry = viewModel::retry,
                )

                else -> DeviceList(
                    ui = ui,
                    listState = listState,
                    onDeviceClick = onDeviceClick,
                    onToggle = viewModel::toggleScan,
                    onClearSearch = {
                        searchValue = TextFieldValue("")
                        viewModel.onQueryChange("")
                    },
                    onListInteraction = viewModel::onListInteraction,
                )
            }
        }
    }

    if (sortSheetVisible) {
        SortSheet(
            current = ui.sortMode,
            locked = ui.locked,
            onSelect = { mode ->
                viewModel.onSortModeChange(mode)
                sortSheetVisible = false
            },
            onToggleLock = viewModel::toggleLock,
            onForceReorder = {
                viewModel.forceReorder()
                sortSheetVisible = false
            },
            onDismiss = { sortSheetVisible = false },
        )
    }
}

// ------------------------------------------------------------------ 顶部状态区

@Composable
private fun ScanStatusCard(
    state: ScanUiState,
    onToggle: () -> Unit,
    onOpenSort: () -> Unit,
    onToggleLock: () -> Unit,
    onRetry: () -> Unit,
) {
    Surface(tonalElevation = 2.dp) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScanDot(state.scanState)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusText(state),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                if (state.scanState == ScanState.ERROR) {
                    TextButton(onClick = onRetry) { Text("重试") }
                } else {
                    TextButton(onClick = onOpenSort) { Text("排序") }
                    if (state.sortMode == ScanSortMode.SIGNAL_STABLE) {
                        TextButton(onClick = onToggleLock) {
                            Text(if (state.locked) "已锁定" else "锁定排序")
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = countText(state),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (state.scanning) {
                    OutlinedButton(onClick = onToggle) { Text("停止扫描") }
                } else {
                    Button(onClick = onToggle) { Text("开始扫描") }
                }
            }
        }
    }
}

@Composable
private fun ScanDot(state: ScanState) {
    val active = state == ScanState.SCANNING || state == ScanState.STARTING
    val color = when (state) {
        ScanState.ERROR -> MaterialTheme.colorScheme.error
        ScanState.SCANNING, ScanState.STARTING -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val alpha = if (active) {
        val transition = rememberInfiniteTransition(label = "scan-dot")
        val animated by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "scan-dot-alpha",
        )
        animated
    } else {
        1f
    }
    Box(
        Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha)),
    )
}

private fun statusText(ui: ScanUiState): String = when (ui.scanState) {
    ScanState.IDLE -> "空闲"
    ScanState.STARTING -> "启动中…"
    ScanState.SCANNING -> if (ui.classicPaused) "扫描中 · 经典扫描间歇" else "扫描中"
    ScanState.PAUSED -> "经典扫描间歇（自动继续）"
    ScanState.STOPPED -> "已停止"
    ScanState.ERROR -> "扫描失败"
}

private fun countText(ui: ScanUiState): String = if (ui.searchMode) {
    "${ui.totalCount} 个结果"
} else {
    "共 ${ui.totalCount} 台 · 近 ${ui.nearCount} / 中 ${ui.mediumCount} / 远 ${ui.farCount}"
}

// ---------------------------------------------------------------------- 搜索

@Composable
private fun SearchBar(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onExit: () -> Unit,
    onClear: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    Surface(tonalElevation = 3.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onExit) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "退出搜索")
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                decorationBox = { innerTextField ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (value.text.isEmpty()) {
                                Text(
                                    text = "搜索设备名称",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            innerTextField()
                        }
                        if (value.text.isNotEmpty()) {
                            IconButton(
                                onClick = onClear,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "清除搜索",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                },
            )
        }
    }
}

// ---------------------------------------------------------------------- 筛选

@Composable
private fun FilterChips(
    selected: SourceFilter,
    onSelect: (SourceFilter) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (filter in SourceFilter.entries) {
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = { Text(filter.label) },
            )
        }
    }
}

// ---------------------------------------------------------------------- 列表

@Composable
private fun DeviceList(
    ui: ScanUiState,
    listState: LazyListState,
    onDeviceClick: (String) -> Unit,
    onToggle: () -> Unit,
    onClearSearch: () -> Unit,
    onListInteraction: () -> Unit,
) {
    if (ui.items.isEmpty()) {
        EmptyContent(
            ui = ui,
            onToggle = onToggle,
            onClearSearch = onClearSearch,
        )
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
    ) {
        items(ui.items, key = { it.itemKey }) { item ->
            when (item) {
                is TierSectionItem -> TierHeader(item)
                is DeviceItem -> DeviceRow(
                    row = item.row,
                    onClick = {
                        onListInteraction()
                        onDeviceClick(item.row.key)
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun TierHeader(item: TierSectionItem) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = tierLabel(item.tier),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = item.count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
        Spacer(Modifier.width(8.dp))
        HorizontalDivider(Modifier.weight(1f))
    }
}

@Composable
private fun DeviceRow(
    row: ScanRow,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = highlightedName(row),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle(row),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.isLost) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SignalBars(row)
            Spacer(Modifier.width(10.dp))
            Text(
                text = row.rssi?.let { "$it" } ?: "—",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = if (row.isLost) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        HorizontalDivider(Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun SignalBars(row: ScanRow) {
    val color = when (row.tier) {
        SignalTier.NEAR -> MaterialTheme.colorScheme.primary
        SignalTier.MEDIUM -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        SignalTier.FAR -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        SignalTier.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }
    val filledBars = SignalTier.bars(row.tier)
    Row(verticalAlignment = Alignment.Bottom) {
        for (index in 1..3) {
            val filled = index <= filledBars
            Box(
                Modifier
                    .padding(start = 2.dp)
                    .size(width = 3.dp, height = (3 + index * 3).dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (filled) color else color.copy(alpha = 0.24f)),
            )
        }
    }
}

@Composable
private fun highlightedName(row: ScanRow): AnnotatedString {
    val highlightColor = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        append(row.displayName)
        if (row.matchRanges.isNotEmpty()) {
            for (range in row.matchRanges) {
                val start = range.first.coerceIn(0, length)
                val end = (range.last + 1).coerceIn(start, length)
                if (start < end) {
                    addStyle(
                        style = SpanStyle(color = highlightColor, fontWeight = FontWeight.SemiBold),
                        start = start,
                        end = end,
                    )
                }
            }
        }
    }
}

private fun subtitle(row: ScanRow): String {
    if (row.isLost) return "信号消失 ${row.lostSeconds}s"
    val addressType = if (row.isLocallyAdministered) "随机地址" else "公共地址"
    val source = if (row.source == Source.CLASSIC) "经典" else "BLE"
    return "${row.address} · $addressType · $source"
}

private fun tierLabel(tier: SignalTier): String = when (tier) {
    SignalTier.NEAR -> "近"
    SignalTier.MEDIUM -> "中"
    SignalTier.FAR -> "远"
    SignalTier.UNKNOWN -> "未知"
}

// ------------------------------------------------------------------ 空态 / 错误

@Composable
private fun EmptyContent(
    ui: ScanUiState,
    onToggle: () -> Unit,
    onClearSearch: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (ui.hiddenByFilterCount > 0) {
            Text(
                text = if (ui.searchMode) "匹配结果被筛选条件隐藏" else "当前筛选下没有设备",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (ui.searchMode) {
                    "有 ${ui.hiddenByFilterCount} 个匹配结果被隐藏，选择「全部」查看"
                } else {
                    "已隐藏 ${ui.hiddenByFilterCount} 台，选择「全部」查看"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else if (ui.searchMode) {
            Text(
                text = "没有名称匹配「${ui.query}」的设备",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (ui.scanning) {
                    "扫描仍在进行，新设备会自动出现在这里"
                } else {
                    "开始扫描后可继续搜索"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            if (ui.scanning) {
                Button(onClick = onClearSearch) { Text("清除搜索") }
            } else {
                Button(onClick = onToggle) { Text("开始扫描") }
            }
        } else {
            Text(
                text = if (ui.scanning) "正在扫描，等待附近设备…" else "暂无设备，点击「开始扫描」",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            if (!ui.scanning) {
                Spacer(Modifier.height(16.dp))
                Button(onClick = onToggle) { Text("开始扫描") }
            }
        }
    }
}

@Composable
private fun ErrorContent(onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("扫描失败", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "请确认蓝牙已开启、权限未被撤销后重试",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("重试") }
    }
}

@Composable
private fun PermissionPrompt(onRequest: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("需要蓝牙扫描权限", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "用于扫描附近的蓝牙设备，数据仅本地展示。",
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRequest) { Text("授权") }
    }
}

// ---------------------------------------------------------------------- 排序

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortSheet(
    current: ScanSortMode,
    locked: Boolean,
    onSelect: (ScanSortMode) -> Unit,
    onToggleLock: () -> Unit,
    onForceReorder: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Text("排序方式", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            for (mode in ScanSortMode.entries) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(mode) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = current == mode,
                        onClick = { onSelect(mode) },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = mode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (current == ScanSortMode.SIGNAL_STABLE || current == ScanSortMode.SIGNAL_LIVE) {
                HorizontalDivider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "锁定排序（本轮不再自动重排）",
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = locked, onCheckedChange = { onToggleLock() })
                }
                TextButton(onClick = onForceReorder) { Text("立即重新排序") }
            }
        }
    }
}
