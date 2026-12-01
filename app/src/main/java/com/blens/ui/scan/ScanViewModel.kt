package com.blens.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blens.core.model.DeviceDetail
import com.blens.core.model.DeviceIdentity
import com.blens.core.model.DeviceObservation
import com.blens.core.model.ScanState
import com.blens.core.parser.AdRecordParser
import com.blens.data.db.DeviceEntity
import com.blens.data.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ScanUiState(
    val devices: List<DeviceDetail> = emptyList(),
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

    private var scanJob: Job? = null
    private var persistJob: Job? = null

    init {
        // 观察实时设备快照并排序为列表
        viewModelScope.launch {
            repository.liveDevices.collect { map ->
                _uiState.update { it.copy(devices = map.values.sortedByDescending { d -> d.rssi }) }
            }
        }
    }

    fun startScan() {
        if (scanJob?.isActive == true) return
        _uiState.update { it.copy(scanState = ScanState.STARTING) }
        scanJob = viewModelScope.launch {
            scanFlow.collect { obs ->
                repository.ingest(obs)
                _uiState.update { it.copy(scanState = ScanState.SCANNING) }
            }
        }
        // 持久化独立一条流，去重 + 节流；生产可进一步改批量写入
        persistJob = viewModelScope.launch {
            scanFlow.debounce(1_500).collect { obs -> persist(obs) }
        }
    }

    fun stopScan() {
        scanJob?.cancel(); scanJob = null
        persistJob?.cancel(); persistJob = null
        _uiState.update { it.copy(scanState = ScanState.STOPPED) }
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
