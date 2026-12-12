package com.blens.ui.scan

import com.blens.core.model.SignalTier
import org.junit.Assert.assertEquals
import org.junit.Test

class TierTrackerTest {

    @Test
    fun `first observation assigns ideal tier`() {
        val tracker = TierTracker()
        assertEquals(SignalTier.NEAR, tracker.evaluate("k", -50, 1_000L))
        assertEquals(SignalTier.MEDIUM, tracker.evaluate("m", -70, 1_000L))
        assertEquals(SignalTier.FAR, tracker.evaluate("f", -90, 1_000L))
        assertEquals(SignalTier.UNKNOWN, tracker.evaluate("u", -127, 1_000L))
    }

    @Test
    fun `hysteresis blocks downgrade until beyond boundary minus hysteresis`() {
        val tracker = TierTracker()
        assertEquals(SignalTier.NEAR, tracker.evaluate("k", -60, 1_000L))

        // -64 / -66 已低于边界 -62，但没有跌破 -67 → 迟滞生效，仍为 NEAR
        assertEquals(SignalTier.NEAR, tracker.evaluate("k", -64, 6_000L))
        assertEquals(SignalTier.NEAR, tracker.evaluate("k", -66, 12_000L))
    }

    @Test
    fun `first downgrade is not delayed by cooldown`() {
        val tracker = TierTracker()
        assertEquals(SignalTier.NEAR, tracker.evaluate("k", -60, 1_000L))
        // 首帧定档不计冷却：2 秒后跌破 -67 就应降档
        assertEquals(SignalTier.MEDIUM, tracker.evaluate("k", -70, 3_000L))
    }

    @Test
    fun `cooldown blocks the next change`() {
        val tracker = TierTracker()
        tracker.evaluate("k", -60, 1_000L)
        assertEquals(SignalTier.MEDIUM, tracker.evaluate("k", -70, 3_000L))

        // 变化 1 秒后即使信号满足升档条件（≥ -57），冷却未到 → 仍为 MEDIUM
        assertEquals(SignalTier.MEDIUM, tracker.evaluate("k", -50, 4_000L))

        // 冷却 30 秒已过 → 升为 NEAR
        assertEquals(SignalTier.NEAR, tracker.evaluate("k", -50, 40_000L))
    }

    @Test
    fun `upgrade requires boundary plus hysteresis`() {
        val tracker = TierTracker()
        assertEquals(SignalTier.FAR, tracker.evaluate("k", -90, 1_000L))

        // -74 仍低于 -73（-78 + 5）→ 不升档
        assertEquals(SignalTier.FAR, tracker.evaluate("k", -74, 40_000L))

        // -72 ≥ -73 → 升为中
        assertEquals(SignalTier.MEDIUM, tracker.evaluate("k", -72, 40_000L))
    }

    @Test
    fun `unknown transitions immediately without cooldown`() {
        val tracker = TierTracker()
        tracker.evaluate("k", -50, 1_000L)
        assertEquals(SignalTier.UNKNOWN, tracker.evaluate("k", null, 2_000L))
        assertEquals(SignalTier.NEAR, tracker.evaluate("k", -50, 3_000L))
    }

    @Test
    fun `reset forgets state`() {
        val tracker = TierTracker()
        tracker.evaluate("k", -50, 1_000L)
        tracker.reset()
        assertEquals(SignalTier.FAR, tracker.evaluate("k", -90, 2_000L))
    }
}
