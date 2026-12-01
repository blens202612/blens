package com.blens.core.parser

import android.bluetooth.le.ScanRecord
import android.util.SparseArray
import java.nio.ByteBuffer
import java.util.UUID

enum class BeaconType { IBEACON, NONE }

data class BeaconInfo(
    val type: BeaconType = BeaconType.NONE,
    val uuid: UUID? = null,
    val major: Int? = null,
    val minor: Int? = null,
    val txPower: Int? = null,
)

/**
 * iBeacon 解析（Eddystone 后续扩展）。
 * iBeacon 结构：type(1) + length(1) + UUID(16) + major(2) + minor(2) + txPower(1)。
 */
object BeaconParser {

    private const val APPLE_COMPANY_ID = 0x004C

    fun parse(record: ScanRecord?): BeaconInfo {
        record ?: return BeaconInfo()
        val data: SparseArray<ByteArray> = record.manufacturerSpecificData
        for (i in 0 until data.size()) {
            if (data.keyAt(i) == APPLE_COMPANY_ID) {
                val bytes = data.valueAt(i)
                if (bytes.size >= 23 && bytes[0] == 0x02.toByte() && bytes[1] == 0x15.toByte()) {
                    return parseIBeacon(bytes)
                }
            }
        }
        return BeaconInfo()
    }

    private fun parseIBeacon(b: ByteArray): BeaconInfo {
        val bb = ByteBuffer.wrap(b, 2, 16)
        val uuid = UUID(bb.long, bb.long)
        val major = ((b[18].toInt() and 0xFF) shl 8) or (b[19].toInt() and 0xFF)
        val minor = ((b[20].toInt() and 0xFF) shl 8) or (b[21].toInt() and 0xFF)
        val txPower = b[22].toInt()
        return BeaconInfo(BeaconType.IBEACON, uuid, major, minor, txPower)
    }
}
