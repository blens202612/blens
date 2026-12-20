package com.blens.ui.scan

import kotlin.math.roundToInt

/**
 * RSSI 平滑：先按 1 秒窗口取**均值**，再对窗口均值做 EMA（α = 0.2）。
 *
 * 为什么不是"对原始 10Hz 采样直接做 EMA"：
 * 子采样本身不降低方差；把一秒内的多个采样先取均值，噪声才会真正被平均掉，
 * 再叠加 EMA 可以让"秒级趋势"保留、百毫秒级抖动消失。
 */
class RssiSmoother(
    private val alpha: Double = 0.2,
    private val bucketMs: Long = 1_000L,
) {
    private class Entry {
        var bucket: Long = Long.MIN_VALUE
        var sum: Double = 0.0
        var count: Int = 0
        var ema: Double? = null
    }

    private val entries = HashMap<String, Entry>()

    fun add(key: String, timestampMs: Long, rssi: Int) {
        val entry = entries.getOrPut(key) { Entry() }
        val bucket = timestampMs / bucketMs
        if (bucket != entry.bucket) {
            flush(entry)
            entry.bucket = bucket
        }
        entry.sum += rssi
        entry.count++
    }

    fun smoothed(key: String): Int? {
        val entry = entries[key] ?: return null
        val value = entry.ema ?: if (entry.count > 0) entry.sum / entry.count else null
        return value?.roundToInt()
    }

    /**
     * 不能用 `buildMap { }`：它的 receiver 自带 `entries` 属性，会把本类的同名
     * 字段遮蔽掉，导致 `entry.ema/count/sum` 全部变成 Unresolved reference（CI 曾报此错）。
     */
    fun all(): Map<String, Int> {
        val result = HashMap<String, Int>(entries.size)
        for ((key, entry) in entries) {
            val value = entry.ema ?: if (entry.count > 0) entry.sum / entry.count else null
            if (value != null) result[key] = value.roundToInt()
        }
        return result
    }

    fun reset() = entries.clear()

    private fun flush(entry: Entry) {
        if (entry.count == 0) return
        val mean = entry.sum / entry.count
        val previous = entry.ema
        entry.ema = if (previous == null) mean else previous + alpha * (mean - previous)
        entry.sum = 0.0
        entry.count = 0
    }
}
