package com.blens.ui.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RssiSmootherTest {

    @Test
    fun `window mean averages high frequency noise`() {
        val smoother = RssiSmoother()
        smoother.add("k", 1_000L, -40)
        smoother.add("k", 1_200L, -80)
        smoother.add("k", 1_400L, -40)
        smoother.add("k", 1_600L, -80)

        val smoothed = requireNotNull(smoother.smoothed("k"))
        assertEquals(-60, smoothed)
    }

    @Test
    fun `ema lags behind a step change`() {
        val smoother = RssiSmoother()
        smoother.add("k", 1_000L, -60)
        smoother.add("k", 1_200L, -60)
        // 进入下一秒：结算上一桶，EMA 初值 = -60
        smoother.add("k", 2_000L, -80)
        assertEquals(-60, smoother.smoothed("k"))

        // 再进入下一秒：结算 -80 桶，EMA = -60 + 0.2 * (-20) = -64
        smoother.add("k", 3_000L, -80)
        assertEquals(-64, smoother.smoothed("k"))
    }

    @Test
    fun `unknown device has no smoothed value`() {
        assertEquals(null, RssiSmoother().smoothed("missing"))
    }

    @Test
    fun `snapshot exposes every tracked device`() {
        val smoother = RssiSmoother()
        smoother.add("a", 1_000L, -50)
        smoother.add("b", 1_000L, -70)
        val snapshot = smoother.all()
        assertTrue(snapshot.containsKey("a"))
        assertTrue(snapshot.containsKey("b"))
    }
}
