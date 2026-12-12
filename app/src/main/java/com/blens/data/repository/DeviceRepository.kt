package com.blens.data.repository

import com.blens.core.bluetooth.ScanCoordinator
import com.blens.core.di.ApplicationScope
import com.blens.core.model.DeviceDetail
import com.blens.core.model.DeviceKeyResolver
import com.blens.core.model.DeviceObservation
import com.blens.core.model.ScanState
import com.blens.core.model.Source
import com.blens.core.parser.AdRecordParser
import com.blens.core.parser.BeaconParser
import com.blens.core.parser.BeaconType
import com.blens.data.db.DeviceDao
import com.blens.data.db.DeviceEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class DeviceRepository @Inject constructor(
    private val coordinator: ScanCoordinator,
    private val dao: DeviceDao,
    @ApplicationScope private val applicationScope: CoroutineScope,
) {
    /** 实时观测流（经典 + BLE 已合并，冷流）。 */
    val observations: Flow<DeviceObservation> = coordinator.observations

    /** 整体扫描状态（含错误）。 */
    val overallState: StateFlow<ScanState> = coordinator.overallState

    /** 各数据源当前所处阶段（用于"经典蓝牙间歇期不判定设备消失"）。 */
    val scanPhases: StateFlow<Map<Source, ScanState>> = coordinator.sourceStates

    /**
     * 实时设备快照：键由 [DeviceKeyResolver] 在会话内锁定（同地址只分配一个键），
     * 单一数据源供列表与详情共用。
     */
    private val _liveDevices = MutableStateFlow<Map<String, DeviceDetail>>(emptyMap())
    val liveDevices: StateFlow<Map<String, DeviceDetail>> = _liveDevices

    val history: Flow<List<DeviceEntity>> = dao.observeAll()
    val favorites: Flow<List<DeviceEntity>> = dao.observeFavorites()

    private val keyResolver = DeviceKeyResolver()
    private val persistMutex = Mutex()

    /** 新一轮扫描前清空会话内状态（否则旧设备会被当成"实时设备"再次出现）。 */
    fun resetSession() {
        _liveDevices.value = emptyMap()
        keyResolver.reset()
    }

    /** 聚合一次观测到实时快照，返回该观测所属的设备键。 */
    fun ingest(observation: DeviceObservation): String {
        val parsed = AdRecordParser.parse(observation.record)
        val key = keyResolver.resolve(observation, parsed)
        val displayName = (observation.name ?: parsed.localName)?.takeIf { it.isNotBlank() }
        val beacon = BeaconParser.parse(observation.record)
            .takeIf { it.type != BeaconType.NONE }
        val rawHex = observation.record?.bytes?.let { AdRecordParser.bytesToHex(it) }

        _liveDevices.update { map ->
            val previous = map[key]
            map + (
                key to DeviceDetail(
                    fingerprint = key,
                    name = displayName,
                    address = observation.address,
                    isLocallyAdministered = observation.isLocallyAdministered,
                    source = observation.source,
                    rssi = observation.rssi,
                    rssiMin = minOf(previous?.rssiMin ?: observation.rssi, observation.rssi),
                    rssiMax = maxOf(previous?.rssiMax ?: observation.rssi, observation.rssi),
                    firstSeen = previous?.firstSeen ?: observation.timestamp,
                    lastSeen = observation.timestamp,
                    companyId = parsed.companyId,
                    serviceUuids = parsed.serviceUuids,
                    txPower = parsed.txPower,
                    manufacturerData = parsed.manufacturerData,
                    beacon = beacon,
                    rawAdvertHex = rawHex,
                    deviceClass = observation.deviceClass,
                    bondState = observation.bondState,
                )
                )
        }
        return key
    }

    /**
     * 批量落库（在应用级作用域执行，ViewModel 被销毁也不丢）。
     * 写入端串行化，避免后完成的旧批次覆盖新数据。
     * 键由调用方（扫描会话内已锁定）传入，避免在后台线程再次访问会话解析器。
     */
    fun persistBatch(entries: List<Pair<String, DeviceObservation>>) {
        if (entries.isEmpty()) return
        applicationScope.launch {
            for ((key, observation) in entries) {
                runCatching { persist(key, observation) }
            }
        }
    }

    /**
     * 写入历史：保留既有收藏/备注与首次发现时间，只更新最近观测。
     * （原实现用 REPLACE + 每次写 firstSeen=now，会清空收藏与首次时间。）
     */
    private suspend fun persist(key: String, observation: DeviceObservation) {
        val parsed = AdRecordParser.parse(observation.record)
        val displayName = (observation.name ?: parsed.localName)?.takeIf { it.isNotBlank() }
        persistMutex.withLock {
            val existing = dao.findByFingerprint(key)
            dao.upsert(
                DeviceEntity(
                    fingerprint = key,
                    name = displayName,
                    address = observation.address,
                    source = observation.source.name,
                    companyId = parsed.companyId,
                    firstSeen = existing?.firstSeen ?: observation.timestamp,
                    lastSeen = maxOf(
                        existing?.lastSeen ?: observation.timestamp,
                        observation.timestamp,
                    ),
                    rssi = observation.rssi,
                    isFavorite = existing?.isFavorite ?: false,
                    note = existing?.note,
                )
            )
        }
    }

    suspend fun upsert(entity: DeviceEntity) = dao.upsert(entity)

    suspend fun clearHistory() = dao.clearAll()
}
