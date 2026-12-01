package com.blens.core.bluetooth

import com.blens.core.model.DeviceObservation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.merge

/**
 * 扫描协调器：合并多个 BluetoothSource 的观测流。
 * 后续可在此扩展：状态仲裁、模式切换（只扫经典/只扫 BLE）、双模式去重。
 */
class ScanCoordinator(
    private val sources: Set<BluetoothSource>,
) {
    val observations: Flow<DeviceObservation> = sources.map { it.observations }.merge()
}
