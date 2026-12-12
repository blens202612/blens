package com.blens.core.bluetooth

import com.blens.core.model.DeviceObservation
import com.blens.core.model.ScanState
import com.blens.core.model.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * 统一蓝牙接入抽象：经典（BR/EDR）与 BLE 两个适配器都归一化为同一数据流，
 * 上层（Repository/ViewModel）只依赖此接口，与具体 Android 蓝牙 API 解耦。
 *
 * 约定：收集 [observations] 即开始扫描，取消收集即停止（冷流语义）；
 * [state] 供 [ScanCoordinator] 聚合为整体扫描状态与错误上报。
 */
interface BluetoothSource {
    val kind: Source
    val observations: Flow<DeviceObservation>
    val state: StateFlow<ScanState>
}
