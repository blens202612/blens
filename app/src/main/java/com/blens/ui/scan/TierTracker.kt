package com.blens.ui.scan

import com.blens.core.model.SignalTier

/**
 * 档位跟踪：迟滞 + 冷却，防止设备在档位边界上来回跳。
 *
 * - 迟滞 [hysteresis]：升档要越过边界 +h，降档要低于边界 −h，形成 2h 的死区。
 * - 冷却 [cooldownMs]：一次**跨档变化**后，这段时间内不再接受第二次跨档；
 *   首帧定档不计冷却（否则新设备 30 秒内无法降档，复审缺陷 #17）。
 */
class TierTracker(
    private val hysteresis: Int = 5,
    private val cooldownMs: Long = 30_000L,
) {
    private class Entry(
        var tier: SignalTier,
        var changedAt: Long,
        var hasChanged: Boolean,
    )

    private val entries = HashMap<String, Entry>()

    fun reset() = entries.clear()

    fun evaluate(key: String, rssi: Int?, nowMs: Long): SignalTier {
        val ideal = SignalTier.idealFromRssi(rssi)
        val entry = entries[key]
        if (entry == null) {
            entries[key] = Entry(ideal, nowMs, hasChanged = false)
            return ideal
        }

        if (ideal == entry.tier) return entry.tier

        // 无法测量 RSSI 时立即降级为"未知"（无测量不是"信号变化"）
        if (ideal == SignalTier.UNKNOWN) {
            entry.tier = SignalTier.UNKNOWN
            return entry.tier
        }

        if (entry.tier == SignalTier.UNKNOWN) {
            entry.tier = ideal
            entry.changedAt = nowMs
            entry.hasChanged = true
            return entry.tier
        }

        if (entry.hasChanged && nowMs - entry.changedAt < cooldownMs) return entry.tier

        val allowed = when {
            ideal.rank < entry.tier.rank -> canUpgrade(ideal, rssi)
            else -> canDowngrade(entry.tier, rssi)
        }
        if (!allowed) return entry.tier

        entry.tier = ideal
        entry.changedAt = nowMs
        entry.hasChanged = true
        return entry.tier
    }

    private fun canUpgrade(target: SignalTier, rssi: Int?): Boolean {
        if (rssi == null) return false
        return when (target) {
            SignalTier.NEAR -> rssi >= SignalTier.BOUNDARY_NEAR + hysteresis
            SignalTier.MEDIUM -> rssi >= SignalTier.BOUNDARY_MEDIUM + hysteresis
            else -> false
        }
    }

    private fun canDowngrade(current: SignalTier, rssi: Int?): Boolean {
        if (rssi == null) return false
        return when (current) {
            SignalTier.NEAR -> rssi <= SignalTier.BOUNDARY_NEAR - hysteresis
            SignalTier.MEDIUM -> rssi <= SignalTier.BOUNDARY_MEDIUM - hysteresis
            else -> false
        }
    }
}
