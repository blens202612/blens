package com.blens.core.model

import java.util.UUID

/**
 * 稳定设备身份指纹：用“名称 + 广播服务 + 公司 ID + 地址类型”合并
 * 同一物理设备的多次观测，规避 BLE 随机地址轮换带来的“分身/重复”。
 */
data class DeviceIdentity(
    val name: String?,
    val serviceUuids: Set<UUID>,
    val companyId: Int?,
    val addressType: Boolean, // U/L 位：true = 本地管理（随机）地址
) {
    fun fingerprint(): String = listOf(
        name ?: "",
        serviceUuids.sortedBy { it.toString() }.joinToString(","),
        companyId?.toString() ?: "",
        addressType.toString(),
    ).joinToString("|")
}
