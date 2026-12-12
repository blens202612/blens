package com.blens.ui.scan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blens.core.model.DeviceObservation
import com.blens.core.model.ScanState
import com.blens.core.model.SignalTier
import com.blens.core.model.Source
import com.blens.data.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ScanUiState(
    val items: List<ScanListItem> = emptyList(),
    val scanState: ScanState = ScanState.IDLE,
    val classicPaused: Boolean = false,
    val totalCount: Int = 0,
    val nearCount: Int = 0,
    val mediumCount: Int = 0,
    val farCount: Int = 0,
    val searching: Boolean = false,
    val query: String = "",
    val hiddenByFilterCount: Int = 0,
    val sourceFilter: SourceFilter = SourceFilter.ALL,
    val sortMode: ScanSortMode = ScanSortMode.SIGNAL_STABLE,
    val locked: Boolean = false,
) {
    val scanning: Boolean
        get() = scanState == ScanState.STARTING || scanState == ScanState.SCANNING

    val searchMode: Boolean
        get() = searching && query.isNotBlank()

    val hasDevices: Boolean
        get() = totalCount > 0
}

/**
 * 扫描页 ViewModel。
 *
 * 关键规则（v2 + 复审回归）：
 * - **1 Hz** 只刷新数值（平滑 RSSI、失联秒数）；**5 s** 才提交位置变化（换档、插入新设备）。
 * - 冻结（滚动/点击 3 s，滚动期间持续延长）与锁定只约束"既有行的位置"；
 *   新设备仍要能看到：锁定时按档位插入，冻结时延迟到解冻。
 * - 失联用**活跃观测时钟**判定：经典蓝牙 PAUSED 时冻结，不会误判。
 * - 无 RSSI（哨兵 −120）不参与平滑，显示为"—"。
 * - 每次开始扫描都开启新会话：清空仓库快照与本页所有平滑/档位状态。
 */
@HiltViewModel
class ScanViewModel @Inject constructor(
    private val repository: DeviceRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val smoother = RssiSmoother()
    private val tierTracker = TierTracker()

    /** 每个数据源的"活跃观测毫秒数"（仅在该源处于 STARTING/SCANNING 时增长）。 */
    private val activeMs = mutableMapOf(Source.CLASSIC to 0L, Source.BLE to 0L)

    /** 设备键 → 最近一次观测时的活跃时钟值。 */
    private val lastActiveMs = HashMap<String, Long>()

    /** 设备键 → 已提交的档位（只在重排节拍更新）。 */
    private val currentTiers = HashMap<String, SignalTier>()

    /** 待落库的最新观测（每个设备保留最后一条），由定时任务批量写入。 */
    private val pendingPersist = LinkedHashMap<String, DeviceObservation>()

    private var freezeUntilMs = 0L
    private var lastFlushMs = 0L
    private var scanJob: Job? = null

    private val _uiState = MutableStateFlow(
        ScanUiState(
            sortMode = ScanSortMode.fromStorage(savedStateHandle.get<String>(KEY_SORT)),
            sourceFilter = SourceFilter.fromStorage(savedStateHandle.get<String>(KEY_FILTER)),
            searching = savedStateHandle.get<Boolean>(KEY_SEARCHING) ?: false,
            query = savedStateHandle.get<String>(KEY_QUERY) ?: "",
        ),
    )
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.scanPhases.collect { phases ->
                _uiState.update {
                    it.copy(classicPaused = phases[Source.CLASSIC] == ScanState.PAUSED)
                }
            }
        }
        viewModelScope.launch {
            repository.overallState.collect { state ->
                _uiState.update { it.copy(scanState = state) }
            }
        }
        // 1 Hz：推进活跃时钟 + 刷新数值
        viewModelScope.launch {
            while (isActive) {
                delay(TICK_MS)
                advanceActiveClock()
                refresh()
                flushPersist()
            }
        }
        // 5 s：位置提交（受冻结/锁定约束）
        viewModelScope.launch {
            while (isActive) {
                delay(REORDER_TICK_MS)
                refresh(reorder = true)
            }
        }
        refresh(reorder = true, force = true)
    }

    fun startScan() {
        scanJob?.cancel()
        scanJob = null
        resetSessionState()
        scanJob = viewModelScope.launch {
            try {
                repository.observations.collect { observation ->
                    val key = repository.ingest(observation)
                    if (observation.rssi > SignalTier.RSSI_UNKNOWN) {
                        smoother.add(key, observation.timestamp, observation.rssi)
                    }
                    lastActiveMs[key] = activeMs[observation.source] ?: 0L
                    pendingPersist[key] = observation
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _uiState.update { it.copy(scanState = ScanState.ERROR) }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        flushPersist(force = true)
        _uiState.update { it.copy(scanState = ScanState.STOPPED) }
    }

    fun toggleScan() {
        when {
            _uiState.value.scanState == ScanState.ERROR -> retry()
            _uiState.value.scanning -> stopScan()
            else -> startScan()
        }
    }

    fun retry() {
        stopScan()
        startScan()
    }

    /** 用户点击列表：3 秒内冻结位置变化。 */
    fun onListInteraction() {
        freezeUntilMs = System.currentTimeMillis() + FREEZE_MS
    }

    /** 滚动状态变化：滚动期间持续冻结，停止滚动后再延 3 秒。 */
    fun onScrollStateChanged(scrolling: Boolean) {
        val window = if (scrolling) SCROLL_FREEZE_MS else FREEZE_MS
        freezeUntilMs = System.currentTimeMillis() + window
    }

    fun toggleLock() {
        val locked = !_uiState.value.locked
        _uiState.update { it.copy(locked = locked) }
        if (!locked) {
            freezeUntilMs = 0L
            refresh(reorder = true, force = true)
        }
    }

    /** 显式动作：即使已锁定也允许一次性重排。 */
    fun forceReorder() {
        freezeUntilMs = 0L
        refresh(reorder = true, force = true)
    }

    fun onSortModeChange(mode: ScanSortMode) {
        savedStateHandle[KEY_SORT] = mode.name
        _uiState.update { it.copy(sortMode = mode) }
        // 显式动作：重置迟滞与冷却，立即按新规则重排
        currentTiers.clear()
        tierTracker.reset()
        freezeUntilMs = 0L
        refresh(reorder = true, force = true)
    }

    fun onFilterChange(filter: SourceFilter) {
        savedStateHandle[KEY_FILTER] = filter.name
        _uiState.update { it.copy(sourceFilter = filter) }
        refresh()
    }

    fun openSearch() {
        savedStateHandle[KEY_SEARCHING] = true
        _uiState.update { it.copy(searching = true) }
        freezeUntilMs = 0L
        refresh(force = true)
    }

    fun closeSearch() {
        savedStateHandle[KEY_SEARCHING] = false
        savedStateHandle[KEY_QUERY] = ""
        _uiState.update { it.copy(searching = false, query = "") }
        refresh(reorder = true, force = true)
    }

    fun onQueryChange(query: String) {
        savedStateHandle[KEY_QUERY] = query
        _uiState.update { it.copy(query = query) }
        refresh(reorder = true, force = true)
    }

    // ---------------------------------------------------------------- 内部实现

    private fun resetSessionState() {
        repository.resetSession()
        smoother.reset()
        tierTracker.reset()
        currentTiers.clear()
        lastActiveMs.clear()
        pendingPersist.clear()
        activeMs[Source.CLASSIC] = 0L
        activeMs[Source.BLE] = 0L
        freezeUntilMs = 0L
        lastFlushMs = 0L
        _uiState.update {
            it.copy(
                items = emptyList(),
                totalCount = 0,
                nearCount = 0,
                mediumCount = 0,
                farCount = 0,
                hiddenByFilterCount = 0,
            )
        }
    }

    private fun advanceActiveClock() {
        val phases = repository.scanPhases.value
        for (source in Source.entries) {
            val phase = phases[source]
            if (phase == ScanState.SCANNING || phase == ScanState.STARTING) {
                activeMs[source] = (activeMs[source] ?: 0L) + TICK_MS
            }
        }
    }

    /**
     * @param reorder 是否允许在本次刷新里评估档位并提交位置变化。
     * @param force   显式用户动作（换排序、立即重排、搜索输入）——忽略冻结与锁定。
     */
    private fun refresh(reorder: Boolean = false, force: Boolean = false) {
        val now = System.currentTimeMillis()
        val state = _uiState.value
        val searchMode = state.searchMode
        // 首次出现设备（还没有任何档位）时允许立即建立列表，避免首屏空等 5 秒
        val needsBootstrap = currentTiers.isEmpty() &&
            repository.liveDevices.value.isNotEmpty()
        val allowMotion = force || searchMode || (!state.locked && now >= freezeUntilMs)
        val evaluateTiers = needsBootstrap || (reorder && allowMotion)
        // 锁定时既要固定既有行，也要让新设备可见；冻结时不插入
        val insertNew = allowMotion || state.locked
        // 稳定序排序是幂等的（档位与 firstSeen 不变），可以一直排
        val allowSort = allowMotion || state.sortMode == ScanSortMode.SIGNAL_STABLE
        publish(
            now = now,
            searchMode = searchMode,
            evaluateTiers = evaluateTiers,
            insertNew = insertNew,
            allowSort = allowSort,
        )
    }

    private fun publish(
        now: Long,
        searchMode: Boolean,
        evaluateTiers: Boolean,
        insertNew: Boolean,
        allowSort: Boolean,
    ) {
        val details = repository.liveDevices.value
        val smoothed = smoother.all()
        val state = _uiState.value

        when {
            evaluateTiers -> {
                for ((key, detail) in details) {
                    currentTiers[key] =
                        tierTracker.evaluate(key, smoothed[key] ?: detail.rssi, now)
                }
                currentTiers.keys.retainAll(details.keys)
            }

            insertNew -> {
                // 锁定/冻结期间不重评既有设备，但新设备必须能定档并显示
                for ((key, detail) in details) {
                    if (currentTiers.containsKey(key)) continue
                    currentTiers[key] =
                        tierTracker.evaluate(key, smoothed[key] ?: detail.rssi, now)
                }
            }
        }

        val candidates = ArrayList<ScanRow>(details.size)
        var hiddenByFilter = 0

        for ((key, detail) in details) {
            val tier = currentTiers[key] ?: continue
            val match = if (searchMode) {
                DeviceNameMatcher.match(
                    displayName = detail.name ?: PLACEHOLDER_NAME,
                    query = state.query,
                    aliases = if (detail.name == null) PLACEHOLDER_ALIASES else emptyList(),
                )
            } else {
                null
            }
            if (searchMode && match == null) continue

            val passesFilter = state.sourceFilter.accepts(detail.source)
            if (!passesFilter) {
                hiddenByFilter++
                continue
            }

            val rawRssi = smoothed[key] ?: detail.rssi
            val rssi = rawRssi.takeIf { it > SignalTier.RSSI_UNKNOWN }
            val sinceLost = lostSince(key, detail.source)
            val lost = sinceLost > lostThreshold(detail.source)

            candidates += ScanRow(
                key = key,
                displayName = detail.name ?: PLACEHOLDER_NAME,
                unnamed = detail.name == null,
                address = detail.address,
                isLocallyAdministered = detail.isLocallyAdministered,
                source = detail.source,
                rssi = rssi,
                tier = tier,
                firstSeen = detail.firstSeen,
                lastSeen = detail.lastSeen,
                isLost = lost,
                lostSeconds = (sinceLost / 1_000L).toInt(),
                matchScore = match?.score ?: 0,
                matchRanges = match?.ranges ?: emptyList(),
            )
        }

        val baseComparator = comparatorFor(state.sortMode)
        val sorted: List<ScanRow> = when {
            searchMode -> candidates.sortedWith(
                compareByDescending<ScanRow> { it.matchScore }
                    .thenComparator { a, b -> baseComparator.compare(a, b) },
            )

            allowSort -> candidates.sortedWith(baseComparator)

            else -> {
                // 冻结/锁定：既有行保持原顺序，新设备追加到末尾
                val previousOrder = _uiState.value.items
                    .filterIsInstance<DeviceItem>()
                    .mapIndexed { index, item -> item.row.key to index }
                    .toMap()
                val existing = candidates
                    .filter { previousOrder.containsKey(it.key) }
                    .sortedBy { previousOrder.getValue(it.key) }
                val added = candidates
                    .filterNot { previousOrder.containsKey(it.key) }
                    .sortedWith(
                        compareBy<ScanRow> { it.tier.rank }.thenBy { it.firstSeen },
                    )
                existing + added
            }
        }

        val items: List<ScanListItem> = if (
            !searchMode && state.sortMode == ScanSortMode.SIGNAL_STABLE
        ) {
            buildList {
                for ((tier, group) in sorted.groupBy { it.tier }) {
                    add(TierSectionItem(tier, group.size))
                    group.forEach { add(DeviceItem(it)) }
                }
            }
        } else {
            sorted.map { DeviceItem(it) }
        }

        _uiState.update {
            it.copy(
                items = items,
                totalCount = sorted.size,
                nearCount = sorted.count { row -> row.tier == SignalTier.NEAR },
                mediumCount = sorted.count { row -> row.tier == SignalTier.MEDIUM },
                farCount = sorted.count { row -> row.tier == SignalTier.FAR },
                hiddenByFilterCount = hiddenByFilter,
            )
        }
    }

    private fun comparatorFor(mode: ScanSortMode): Comparator<ScanRow> = when (mode) {
        ScanSortMode.SIGNAL_STABLE ->
            compareBy<ScanRow> { it.tier.rank }.thenBy { it.firstSeen }

        ScanSortMode.SIGNAL_LIVE ->
            compareByDescending<ScanRow> { it.rssi ?: SignalTier.RSSI_UNKNOWN }

        ScanSortMode.LAST_SEEN ->
            compareByDescending<ScanRow> { it.lastSeen }

        ScanSortMode.NAME_ASC ->
            compareBy<ScanRow> { it.unnamed }
                .thenBy { it.nameSortKey() }
                .thenBy { it.firstSeen }
    }

    private fun lostSince(key: String, source: Source): Long {
        val clock = activeMs[source] ?: 0L
        val last = lastActiveMs[key] ?: clock
        return (clock - last).coerceAtLeast(0L)
    }

    private fun lostThreshold(source: Source): Long =
        if (source == Source.CLASSIC) CLASSIC_LOST_MS else BLE_LOST_MS

    private fun flushPersist(force: Boolean = false) {
        if (pendingPersist.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastFlushMs < PERSIST_INTERVAL_MS) return
        lastFlushMs = now
        val batch = pendingPersist.entries.map { it.key to it.value }
        pendingPersist.clear()
        repository.persistBatch(batch)
    }

    private companion object {
        const val TICK_MS = 1_000L
        const val REORDER_TICK_MS = 5_000L
        const val FREEZE_MS = 3_000L
        const val SCROLL_FREEZE_MS = 30_000L
        const val BLE_LOST_MS = 10_000L
        const val CLASSIC_LOST_MS = 30_000L
        const val PERSIST_INTERVAL_MS = 2_000L
        const val PLACEHOLDER_NAME = "未命名设备"
        val PLACEHOLDER_ALIASES = listOf("未命名", "unnamed", "unknown", "n/a", "未知")
        const val KEY_QUERY = "scan.query"
        const val KEY_SEARCHING = "scan.searching"
        const val KEY_SORT = "scan.sort"
        const val KEY_FILTER = "scan.filter"
    }
}
