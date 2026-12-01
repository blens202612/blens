package com.blens.core.model

import com.blens.core.parser.BeaconInfo
import java.util.UUID

/** 设备明细（详情页展示的聚合数据）。 */
data class DeviceDetail(
    val fingerprint: String,
    val name: String?,
    val address: String,
    val isLocallyAdministered: Boolean,
    val source: Source,
    val rssi: Int,
    val rssiMin: Int,
    val rssiMax: Int,
    val firstSeen: Long,
    val lastSeen: Long,
    val companyId: Int?,
    val serviceUuids: Set<UUID>,
    val txPower: Int?,
    val manufacturerData: Map<Int, String>,
    val beacon: BeaconInfo?,
    val rawAdvertHex: String?,
    val deviceClass: String?,
    val bondState: Int?,
)
