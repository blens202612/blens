package com.blens.core.model

import com.blens.core.parser.ParsedAdvert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.UUID

class DeviceKeyResolverTest {

    private val emptyAdvert = ParsedAdvert(
        localName = null,
        serviceUuids = emptySet(),
        companyId = null,
        txPower = null,
        manufacturerData = emptyMap(),
    )

    private fun observation(name: String?, address: String) = DeviceObservation(
        address = address,
        name = name,
        rssi = -60,
        record = null,
        source = Source.BLE,
        timestamp = 1_000L,
        isLocallyAdministered = true,
    )

    @Test
    fun `late appearing name does not change the session key`() {
        val resolver = DeviceKeyResolver()
        val firstKey = resolver.resolve(observation(null, "AA:BB:CC:DD:EE:01"), emptyAdvert)
        val secondKey = resolver.resolve(observation("Mi Band 8", "AA:BB:CC:DD:EE:01"), emptyAdvert)

        assertEquals(firstKey, secondKey)
        assertEquals("addr:AA:BB:CC:DD:EE:01", firstKey)
    }

    @Test
    fun `same identity on different random addresses still merges`() {
        val advert = ParsedAdvert(
            localName = null,
            serviceUuids = setOf(UUID.fromString("0000fee0-0000-1000-8000-00805f9b34fb")),
            companyId = 0x0157,
            txPower = null,
            manufacturerData = emptyMap(),
        )
        val resolver = DeviceKeyResolver()

        val first = resolver.resolve(observation("Mi Band 8", "AA:00:00:00:00:01"), advert)
        val second = resolver.resolve(observation("Mi Band 8", "AA:00:00:00:00:02"), advert)

        assertEquals(first, second)
    }

    @Test
    fun `anonymous devices still get distinct keys`() {
        val resolver = DeviceKeyResolver()
        val first = resolver.resolve(observation(null, "AA:00:00:00:00:01"), emptyAdvert)
        val second = resolver.resolve(observation(null, "AA:00:00:00:00:02"), emptyAdvert)

        assertNotEquals(first, second)
    }

    @Test
    fun `reset allows recomputing the key`() {
        val resolver = DeviceKeyResolver()
        val first = resolver.resolve(observation(null, "AA:00:00:00:00:01"), emptyAdvert)
        resolver.reset()
        val named = resolver.resolve(observation("Mi Band 8", "AA:00:00:00:00:01"), emptyAdvert)

        assertNotEquals(first, named)
    }
}
