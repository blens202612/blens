package com.blens.core.parser

import android.bluetooth.le.ScanRecord
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/** 解析后的广播数据摘要（详情页展示用）。 */
data class ParsedAdvert(
    val localName: String?,
    val serviceUuids: Set<UUID>,
    val companyId: Int?,
    val txPower: Int?,
    val manufacturerData: Map<Int, String>,
)

object AdRecordParser {

    fun parse(record: ScanRecord?): ParsedAdvert {
        if (record == null) return ParsedAdvert(null, emptySet(), null, null, emptyMap())
        return ParsedAdvert(
            localName = record.deviceName,
            serviceUuids = (record.serviceUuids ?: emptyList()).map { it.uuid }.toSet(),
            companyId = firstCompanyId(record),
            txPower = record.txPowerLevel,
            manufacturerData = manufacturerDataMap(record),
        )
    }

    /**
     * Manufacturer Specific Data 前两字节（little-endian）为 Bluetooth SIG 公司 ID。
     * 这是 BLE 场景下比 MAC OUI 更可靠的厂商信号（MAC 常为随机地址）。
     */
    private fun firstCompanyId(record: ScanRecord): Int? {
        val sa = record.manufacturerSpecificData ?: return null
        if (sa.size() == 0) return null
        val data = sa.valueAt(0) ?: return null
        if (data.size < 2) return null
        val raw = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
        return raw and 0xFFFF
    }

    private fun manufacturerDataMap(record: ScanRecord): Map<Int, String> {
        val sa = record.manufacturerSpecificData ?: return emptyMap()
        return buildMap {
            for (i in 0 until sa.size()) {
                put(sa.keyAt(i), bytesToHex(sa.valueAt(i)))
            }
        }
    }

    fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
}
