package com.blens.core.model

import android.bluetooth.le.ScanRecord

/** 数据来源类型 */
enum class Source { CLASSIC, BLE }

/**
 * 一次扫描观测（瞬时数据，不可作为“设备唯一键”）。
 * 蓝牙随机地址（RPA）会轮换，同一物理设备的 [address] 会变化，
 * 稳定身份请使用 [DeviceIdentity] 的指纹合并。
 */
data class DeviceObservation(
    val address: String,
    val name: String?,
    val rssi: Int,
    val record: ScanRecord?,
    val source: Source,
    val timestamp: Long,
    val isLocallyAdministered: Boolean,
    val deviceClass: String? = null,
    val bondState: Int? = null,
)
