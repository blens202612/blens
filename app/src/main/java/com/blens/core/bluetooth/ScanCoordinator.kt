package com.blens.core.bluetooth

import com.blens.core.model.DeviceObservation
import com.blens.core.model.ScanState
import com.blens.core.model.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn

/**
 * 扫描协调器：合并观测流，并聚合各数据源的状态。
 *
 * [overallState] 用于界面状态条与错误上报；[sourceStates] 供上层判断某台设备当前
 * 所处的扫描阶段（经典蓝牙 PAUSED 时不得判定设备消失，见复审 B2）。
 */
class ScanCoordinator(
    private val sources: Set<BluetoothSource>,
    scope: CoroutineScope,
) {
    val observations: Flow<DeviceObservation> = sources.map { it.observations }.merge()

    val sourceStates: StateFlow<Map<Source, ScanState>> = combine(
        sources.map { source -> source.state.map { state -> source.kind to state } },
    ) { states -> states.toList().associate { it } }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = sources.associate { it.kind to ScanState.IDLE },
        )

    val overallState: StateFlow<ScanState> = sourceStates
        .map { states ->
            when {
                states.values.any { it == ScanState.ERROR } -> ScanState.ERROR
                states.values.any { it == ScanState.SCANNING } -> ScanState.SCANNING
                states.values.any { it == ScanState.STARTING } -> ScanState.STARTING
                // 经典蓝牙的发现窗口间歇期整体仍视为"扫描中"
                states.values.any { it == ScanState.PAUSED } -> ScanState.SCANNING
                states.values.all { it == ScanState.IDLE } -> ScanState.IDLE
                else -> ScanState.STOPPED
            }
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = ScanState.IDLE,
        )
}
