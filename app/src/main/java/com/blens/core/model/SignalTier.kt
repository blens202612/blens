package com.blens.core.model

/**
 * 信号档位：用"近 / 中 / 远"表达距离，替代"按 dBm 精确排序"。
 * 注意：RSSI 受设备发射功率与天线影响，档位只是**相对估算**，不可跨设备精确比较。
 */
enum class SignalTier {
    NEAR,
    MEDIUM,
    FAR,
    UNKNOWN;

    /** 档内展示顺序（越小越靠前）。 */
    val rank: Int get() = ordinal

    companion object {
        /** ≥ 该值视为近（约同房间）。 */
        const val BOUNDARY_NEAR = -62

        /** ≥ 该值视为中；低于该值视为远。 */
        const val BOUNDARY_MEDIUM = -78

        /** ≤ 该值视为"无法测量"（经典蓝牙可能不返回 EXTRA_RSSI）。 */
        const val RSSI_UNKNOWN = -120

        fun idealFromRssi(rssi: Int?): SignalTier = when {
            rssi == null || rssi <= RSSI_UNKNOWN -> UNKNOWN
            rssi >= BOUNDARY_NEAR -> NEAR
            rssi >= BOUNDARY_MEDIUM -> MEDIUM
            else -> FAR
        }

        fun bars(tier: SignalTier): Int = when (tier) {
            NEAR -> 3
            MEDIUM -> 2
            FAR -> 1
            UNKNOWN -> 0
        }
    }
}
