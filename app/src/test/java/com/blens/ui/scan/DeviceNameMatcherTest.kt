package com.blens.ui.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceNameMatcherTest {

    @Test
    fun `whole multi word name scores full marks`() {
        val match = requireNotNull(DeviceNameMatcher.match("AirPods Pro", "airpods pro"))
        assertEquals(100, match.score)
        assertEquals(0, match.ranges.first().first)
        assertEquals(10, match.ranges.first().last)
    }

    @Test
    fun `whole name with a number scores full marks`() {
        val match = requireNotNull(DeviceNameMatcher.match("Mi Band 8", "mi band 8"))
        assertEquals(100, match.score)
    }

    @Test
    fun `prefix match scores 85 for long names`() {
        val match = requireNotNull(DeviceNameMatcher.match("AirPods Pro", "airp"))
        assertEquals(85, match.score)
        assertEquals(0 until 4, match.ranges.first())
    }

    @Test
    fun `initials subsequence matches with regression score`() {
        val match = requireNotNull(DeviceNameMatcher.match("Mi Band 8", "mb8"))
        assertEquals(29, match.score)
        assertEquals(3, match.ranges.size)
    }

    @Test
    fun `word start beats unrelated subsequence`() {
        val wordStart = requireNotNull(DeviceNameMatcher.match("Xiaomi AirPods", "airp"))
        val fuzzy = requireNotNull(DeviceNameMatcher.match("Acer Iron Pad", "air"))
        assertTrue(wordStart.score > fuzzy.score)
        assertEquals(79, wordStart.score)
    }

    @Test
    fun `two word query matches with bonus`() {
        val match = requireNotNull(DeviceNameMatcher.match("AirPods Pro", "air pro"))
        assertTrue(match.score >= 90)
    }

    @Test
    fun `numeric token matches as standalone word`() {
        val match = requireNotNull(DeviceNameMatcher.match("Mi Band 8", "band 8"))
        assertTrue(match.score >= 85)
    }

    @Test
    fun `single character only matches prefix or standalone word`() {
        assertNull(DeviceNameMatcher.match("Xiaomi Air", "a"))

        val prefix = requireNotNull(DeviceNameMatcher.match("AirPods", "a"))
        assertEquals(85, prefix.score)
    }

    @Test
    fun `unrelated query does not match`() {
        assertNull(DeviceNameMatcher.match("AirPods Pro", "zzz"))
    }

    @Test
    fun `placeholder aliases match unnamed devices`() {
        val match = requireNotNull(
            DeviceNameMatcher.match(
                displayName = "未命名设备",
                query = "unnamed",
                aliases = listOf("未命名", "unnamed", "unknown"),
            ),
        )
        assertEquals(70, match.score)
        assertTrue(match.ranges.isEmpty())
    }

    @Test
    fun `full width characters are normalised`() {
        val match = requireNotNull(DeviceNameMatcher.match("ＡｉｒＰｏｄｓ", "airp"))
        assertEquals(85, match.score)
        assertEquals(0 until 4, match.ranges.first())
    }

    @Test
    fun `query separators are collapsed`() {
        val match = requireNotNull(DeviceNameMatcher.match("Mi Band 8", "mi - band"))
        assertTrue(match.score >= 85)
    }
}
