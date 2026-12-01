package com.blens.data.repository

import com.blens.core.bluetooth.ScanCoordinator
import com.blens.core.model.DeviceDetail
import com.blens.core.model.DeviceIdentity
import com.blens.core.model.DeviceObservation
import com.blens.core.parser.AdRecordParser
import com.blens.core.parser.BeaconParser
import com.blens.core.parser.BeaconType
import com.blens.data.db.DeviceDao
import com.blens.data.db.DeviceEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceRepository @Inject constructor(
    private val coordinator: ScanCoordinator,
    private val dao: DeviceDao,
) {
    /** 实时观测流（经典 + BLE 已合并） */
    val observations: Flow<DeviceObservation> = coordinator.observations

    /** 实时设备快照（按身份指纹去重），单一数据源供列表与详情共用 */
    private val _liveDevices = MutableStateFlow<Map<String, DeviceDetail>>(emptyMap())
    val liveDevices: StateFlow<Map<String, DeviceDetail>> = _liveDevices

    val history: Flow<List<DeviceEntity>> = dao.observeAll()
    val favorites: Flow<List<DeviceEntity>> = dao.observeFavorites()

    /** 聚合一次观测到实时设备快照（含 RSSI min/max、厂商、UUID、原始报文等明细）。 */
    fun ingest(obs: DeviceObservation) {
        val parsed = AdRecordParser.parse(obs.record)
        val identity = DeviceIdentity(
            name = obs.name ?: parsed.localName,
            serviceUuids = parsed.serviceUuids,
            companyId = parsed.companyId,
            addressType = obs.isLocallyAdministered,
        )
        val key = identity.fingerprint()
        val beacon = BeaconParser.parse(obs.record).takeIf { it.type != BeaconType.NONE }
        val rawHex = obs.record?.bytes?.let { AdRecordParser.bytesToHex(it) }

        _liveDevices.update { map ->
            val prev = map[key]
            map + (key to DeviceDetail(
                fingerprint = key,
                name = identity.name,
                address = obs.address,
                isLocallyAdministered = obs.isLocallyAdministered,
                source = obs.source,
                rssi = obs.rssi,
                rssiMin = minOf(prev?.rssiMin ?: obs.rssi, obs.rssi),
                rssiMax = maxOf(prev?.rssiMax ?: obs.rssi, obs.rssi),
                firstSeen = prev?.firstSeen ?: obs.timestamp,
                lastSeen = obs.timestamp,
                companyId = parsed.companyId,
                serviceUuids = parsed.serviceUuids,
                txPower = parsed.txPower,
                manufacturerData = parsed.manufacturerData,
                beacon = beacon,
                rawAdvertHex = rawHex,
                deviceClass = obs.deviceClass,
                bondState = obs.bondState,
            ))
        }
    }

    suspend fun upsert(entity: DeviceEntity) = dao.upsert(entity)

    suspend fun clearHistory() = dao.clearAll()
}
