package com.blens.core.model

import com.blens.core.parser.ParsedAdvert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.UUID

class DeviceKeyTest {

    private val emptyAdvert = ParsedAdvert(
        localName = null,
        serviceUuids = emptySet(),
        companyId = null,
        txPower = null,
        manufacturerData = emptyMap(),
    )

    private fun observation(
        name: String?,
        address: String,
        locallyAdministered: Boolean,
    ): DeviceObservation = DeviceObservation(
        address = address,
        name = name,
        rssi = -60,
        record = null,
        source = Source.BLE,
        timestamp = 1_000L,
        isLocallyAdministered = locallyAdministered,
    )

    @Test
    fun `anonymous devices never collapse into one row`() {
        val first = DeviceKey.of(observation(null, "AA:BB:CC:DD:EE:01", true), emptyAdvert)
        val second = DeviceKey.of(observation(null, "AA:BB:CC:DD:EE:02", true), emptyAdvert)

        assertNotEquals(first, second)
        assertEquals("addr:AA:BB:CC:DD:EE:01", first)
    }

    @Test
    fun `same anonymous device keeps a stable key`() {
        val first = DeviceKey.of(observation(null, "AA:BB:CC:DD:EE:01", true), emptyAdvert)
        val second = DeviceKey.of(observation(null, "AA:BB:CC:DD:EE:01", true), emptyAdvert)
        assertEquals(first, second)
    }

    @Test
    fun `public address is part of identity key`() {
        val first = DeviceKey.of(observation("SoundCore", "11:22:33:44:55:01", false), emptyAdvert)
        val second = DeviceKey.of(observation("SoundCore", "11:22:33:44:55:02", false), emptyAdvert)

        assertNotEquals(first, second)
    }

    @Test
    fun `random address devices with the same identity still merge`() {
        val advert = ParsedAdvert(
            localName = null,
            serviceUuids = setOf(UUID.fromString("0000fee0-0000-1000-8000-00805f9b34fb")),
            companyId = 0x0157,
            txPower = null,
            manufacturerData = emptyMap(),
        )

        val first = DeviceKey.of(observation("Mi Band 8", "AA:00:00:00:00:01", true), advert)
        val second = DeviceKey.of(observation("Mi Band 8", "AA:00:00:00:00:02", true), advert)

        assertEquals(first, second)
    }

    @Test
    fun `service uuid alone counts as identity evidence`() {
        val advert = ParsedAdvert(
            localName = null,
            serviceUuids = setOf(UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb")),
            companyId = null,
            txPower = null,
            manufacturerData = emptyMap(),
        )

        val key = DeviceKey.of(observation(null, "AA:00:00:00:00:03", true), advert)
        assertEquals(true, key.startsWith("id:"))
    }

    @Test
    fun `name normalisation keeps case variants together`() {
        val advert = ParsedAdvert(
            localName = null,
            serviceUuids = emptySet(),
            companyId = 0x004C,
            txPower = null,
            manufacturerData = emptyMap(),
        )

        val first = DeviceKey.of(observation("Mi Band", "AA:00:00:00:00:04", true), advert)
        val second = DeviceKey.of(observation("MI BAND", "AA:00:00:00:00:05", true), advert)

        assertEquals(first, second)
    }
}
