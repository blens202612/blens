package com.blens.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blens.core.model.DeviceIdentity
import com.blens.core.model.DeviceObservation
import com.blens.core.model.ScanState
import com.blens.core.model.Source
import com.blens.core.parser.AdRecordParser
import com.blens.data.db.DeviceEntity
import com.blens.data.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** UI 层聚合后的实时设备快照 */
data class LiveDevice(
    val fingerprint: String,
    val name: String?,
    val address: String,
    val rssi: Int,
    val source: Source,
    val lastSeen: Long,
)

data class ScanUiState(
    val devices: List<LiveDevice> = emptyList(),
    val scanState: ScanState = ScanState.IDLE,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class ScanViewModel @Inject constructor(
    private val repository: DeviceRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    // 冷流共享一次，避免“两个收集者各自启动一次扫描”
    private val scanFlow = repository.observations
        .shareIn(viewModelScope, SharingStarted.Lazily, replay = 0)

    private var started = false

    fun startScan() {
        if (started) return
        started = true

        viewModelScope.launch {
            scanFlow.collect { obs -> aggregate(obs) }
        }
        // 持久化独立一条流，去重 + 节流；生产可进一步改批量写入
        viewModelScope.launch {
            scanFlow.debounce(1_500).collect { obs -> persist(obs) }
        }
    }

    private fun aggregate(obs: DeviceObservation) {
        val parsed = AdRecordParser.parse(obs.record)
        val identity = DeviceIdentity(
            name = obs.name ?: parsed.localName,
            serviceUuids = parsed.serviceUuids,
            companyId = parsed.companyId,
            addressType = obs.isLocallyAdministered,
        )
        val key = identity.fingerprint()
        val live = LiveDevice(
            fingerprint = key,
            name = identity.name,
            address = obs.address,
            rssi = obs.rssi,
            source = obs.source,
            lastSeen = obs.timestamp,
        )
        _uiState.update { s ->
            val map = s.devices.associateBy { it.fingerprint } + (key to live)
            s.copy(
                devices = map.values.sortedByDescending { it.rssi },
                scanState = ScanState.SCANNING,
            )
        }
    }

    private suspend fun persist(obs: DeviceObservation) {
        val parsed = AdRecordParser.parse(obs.record)
        val identity = DeviceIdentity(
            name = obs.name ?: parsed.localName,
            serviceUuids = parsed.serviceUuids,
            companyId = parsed.companyId,
            addressType = obs.isLocallyAdministered,
        )
        repository.upsert(
            DeviceEntity(
                fingerprint = identity.fingerprint(),
                name = identity.name,
                address = obs.address,
                source = obs.source.name,
                companyId = parsed.companyId,
                firstSeen = System.currentTimeMillis(), // TODO: 用首次观测时间
                lastSeen = obs.timestamp,
                rssi = obs.rssi,
            )
        )
    }
}
