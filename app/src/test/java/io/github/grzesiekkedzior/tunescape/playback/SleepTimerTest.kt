package io.github.grzesiekkedzior.tunescape.playback

import org.junit.Assert.*
import org.junit.Test

class SleepTimerTest {
    private var elapsed = 123L
    private var deadline: SleepDeadline? = null
    private var stops = 0
    private var pending = 0
    private lateinit var fire: () -> Unit
    private val timer = SleepTimer({ elapsed }, { delay, action ->
        assertTrue(delay >= 0)
        pending++
        fire = action
        ScheduledPlaybackTask { pending-- }
    }, { deadline = it }, { stops++ })

    @Test
    fun inactiveUntilStartedAndOnlySupportedIntervalsAreAccepted() {
        assertNull(deadline)
        for (minutes in listOf(5, 15, 30, 45, 60, 90)) {
            timer.start(minutes)
            assertEquals(elapsed + minutes * 60_000L, deadline?.elapsedMillis)
            assertEquals(1, pending)
        }
        val original = deadline
        for (minutes in listOf(Int.MIN_VALUE, -1, 0, 1, 6, 91, Int.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { timer.start(minutes) }
            assertSame(original, deadline)
        }
    }

    @Test
    fun remainingRoundsUpAndLateWakeStopsOnce() {
        timer.start(5)
        val end = requireNotNull(deadline)
        assertEquals(300L, end.remainingSeconds(elapsed))
        elapsed = end.elapsedMillis - 1
        fire()
        assertEquals(1L, end.remainingSeconds(elapsed))
        assertEquals(0, stops)
        elapsed += 10_000
        fire()
        fire()
        assertEquals(0L, end.remainingSeconds(elapsed))
        assertEquals(1, stops)
        assertNull(deadline)
        assertEquals(0, pending)
    }

    @Test
    fun cancellationAndServiceTeardownInvalidateQueuedDelivery() {
        timer.start(15)
        elapsed += 900_000
        timer.cancel()
        fire()
        assertNull(deadline)
        assertEquals(0, pending)
        assertEquals(0, stops)
    }

    @Test
    fun sameTickReplacementRejectsObsoleteCallbackAtDeadline() {
        timer.start(5)
        val old = fire
        timer.start(5)
        elapsed += 300_000
        old()
        assertEquals(0, stops)
        fire()
        timer.cancel()
        assertEquals(1, stops)
    }

    @Test
    fun replacementAtExpiryGetsFullNewDuration() {
        timer.start(5)
        val old = fire
        elapsed += 300_000
        timer.start(30)
        old()
        assertEquals(1800L, deadline?.remainingSeconds(elapsed))
        assertEquals(0, stops)
    }
}
