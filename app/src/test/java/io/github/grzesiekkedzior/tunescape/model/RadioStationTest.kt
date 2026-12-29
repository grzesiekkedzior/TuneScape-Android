package io.github.grzesiekkedzior.tunescape.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RadioStationTest {
    private val station = RadioStation(
        id = "catalog-station-42",
        name = "Example Radio",
        streamUrl = "https://example.test/stream",
    )

    @Test
    fun `station rejects a blank identifier`() {
        assertThrows(IllegalArgumentException::class.java) {
            station.copy(id = " \t")
        }
    }

    @Test
    fun `station rejects a blank name`() {
        assertThrows(IllegalArgumentException::class.java) {
            station.copy(name = " \t")
        }
    }

    @Test
    fun `station rejects a blank stream address`() {
        assertThrows(IllegalArgumentException::class.java) {
            station.copy(streamUrl = " \t")
        }
    }

    @Test
    fun `station defaults to unknown bitrate and can clear a previously known bitrate`() {
        val stationWithBitrate = station.copy(bitrate = 128)

        assertNull(station.bitrate)
        assertEquals(128, stationWithBitrate.bitrate)
        assertNull(stationWithBitrate.copy(bitrate = null).bitrate)
    }

    @Test
    fun `station rejects zero and negative bitrates`() {
        listOf(0, -1).forEach { invalidBitrate ->
            val error = assertThrows(IllegalArgumentException::class.java) {
                station.copy(bitrate = invalidBitrate)
            }
            assertEquals("Station bitrate must be positive in kbps when known.", error.message)
        }
    }
}
