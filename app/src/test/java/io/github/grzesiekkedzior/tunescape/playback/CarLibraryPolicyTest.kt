package io.github.grzesiekkedzior.tunescape.playback

import org.junit.Assert.*
import org.junit.Test

class CarLibraryPolicyTest {
    @Test
    fun stationReferencesAreStableOpaqueAndStrictlyValidated() {
        val raw = "https://private.example/live?token=secret"
        val first = CarLibraryPolicy.stationId(raw)
        assertTrue(CarLibraryPolicy.isStationId(first))
        assertEquals(first, CarLibraryPolicy.stationId(raw))
        assertNotEquals(first, CarLibraryPolicy.stationId("A different station"))
        assertFalse(first.contains("private"))
        for (invalid in listOf(raw, "station:", "$first/", first.uppercase(), "station:" + "z".repeat(64))) {
            assertFalse(CarLibraryPolicy.isStationId(invalid))
        }
    }

    @Test
    fun directoryOffsetsAndRequestedWindowsRemainBounded() {
        assertEquals(0, CarLibraryPolicy.directoryOffset(CarLibraryPolicy.FAVORITES, CarLibraryPolicy.FAVORITES))
        assertEquals(49, CarLibraryPolicy.directoryOffset("radio:favorites:49", CarLibraryPolicy.FAVORITES))
        for (bad in listOf("radio:favorites:-49", "radio:favorites:049", "radio:favorites:50", "radio:favorites:9999999999999")) {
            assertNull(CarLibraryPolicy.directoryOffset(bad, CarLibraryPolicy.FAVORITES))
        }
        val list = (0..100).toList()
        assertEquals((0..49).toList(), CarLibraryPolicy.page(list, 0, Int.MAX_VALUE))
        assertEquals(listOf(6, 7, 8), CarLibraryPolicy.page(list, 2, 3))
        assertEquals(emptyList<Int>(), CarLibraryPolicy.page(list, Int.MAX_VALUE, Int.MAX_VALUE))
        assertNull(CarLibraryPolicy.page(list, -1, 50))
        assertNull(CarLibraryPolicy.page(list, 0, 0))
    }

    @Test
    fun requestAdmissionLimitsConcurrencyAndRollingRate() {
        var clock = 0L
        val gate = CarRequestGate { clock }
        repeat(4) { assertTrue(gate.acquire()) }
        assertFalse(gate.acquire())
        repeat(4) { gate.release() }
        repeat(28) { assertTrue(gate.acquire()); gate.release() }
        assertFalse(gate.acquire())
        clock = 9_999
        assertFalse(gate.acquire())
        clock = 10_000
        assertTrue(gate.acquire())
        gate.release()
    }

    @Test
    fun voiceSearchRejectsEmptyOversizedAndUriRequests() {
        assertEquals("Jazz FM", CarLibraryPolicy.searchQuery(" Jazz FM "))
        for (bad in listOf("", "A", "a".repeat(129), "Radio\u0000 FM", "https://evil.example/")) {
            assertNull(CarLibraryPolicy.searchQuery(bad))
        }
    }
}
