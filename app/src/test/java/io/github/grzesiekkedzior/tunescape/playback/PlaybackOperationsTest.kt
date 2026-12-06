package io.github.grzesiekkedzior.tunescape.playback

import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import okhttp3.HttpUrl
import org.junit.Assert.*
import org.junit.Test

class PlaybackOperationsTest {
    private val a = RadioStation("a", "Station A", "http://radio.audit.test:8000/a")
    private val b = RadioStation("b", "Station B", "https://radio.audit.test:8443/b")

    @Test
    fun preparesBuffersAndPlaysOnlyAfterAudioAdvances() = withMachine { engine, output, _ ->
        assertEquals(PlaybackState(), engine.state.value)
        engine.play(a)
        val generation = output.current
        engine.play(a)
        assertEquals(1, output.started.size)
        engine.buffering(generation)
        assertEquals(PlaybackPhase.Connecting, engine.state.value.phase)
        engine.opened(generation, StreamTransport.Http)
        assertEquals(PlaybackPhase.Buffering, engine.state.value.phase)
        engine.playingChanged(generation, true)
        assertEquals(PlaybackPhase.Buffering, engine.state.value.phase)
        engine.advancing(generation)
        assertEquals(PlaybackPhase.Playing, engine.state.value.phase)
        engine.buffering(generation)
        assertEquals(PlaybackPhase.Buffering, engine.state.value.phase)
        engine.playingChanged(generation, true)
        engine.stop()
        engine.stop()
        assertEquals(PlaybackState(), engine.state.value)
        assertEquals(listOf(generation), output.stopped)
    }

    @Test
    fun pauseDuringConnectionAndPlaybackDisconnectsAndResumeCreatesFreshGeneration() = withMachine { engine, output, _ ->
        engine.play(a)
        val preparing = output.current
        engine.pause()
        assertEquals(PlaybackPhase.Paused, engine.state.value.phase)
        assertEquals(a.id, engine.state.value.station?.id)
        assertFalse(engine.state.value.playRequested)
        assertFalse(output.watching)
        engine.resume()
        val playing = output.current
        assertNotEquals(preparing, playing)
        advance(engine, playing)
        engine.metadata(playing, "Previously playing")
        engine.pause()
        assertNull(engine.state.value.metadata)
        engine.resume()
        assertNotEquals(playing, output.current)
        assertEquals(listOf(preparing, playing), output.stopped)
        engine.pause()
        engine.play(b)
        assertEquals(b.id, engine.state.value.station?.id)
        assertEquals(StreamTransport.Https, engine.state.value.transport)
    }

    @Test
    fun aToBToAIgnoresOldPreparationErrorsAndMetadata() = withMachine { engine, output, _ ->
        engine.play(a)
        val oldA = output.current
        engine.play(b)
        val oldB = output.current
        engine.play(a)
        val active = output.current
        assertEquals(3, output.started.toSet().size)
        engine.opened(oldA, StreamTransport.Https)
        engine.advancing(oldA)
        engine.playingChanged(oldA, true)
        engine.metadata(oldB, "obsolete")
        engine.failed(oldA, PlaybackFailure(Kind.TlsHostname))
        assertEquals(PlaybackPhase.Connecting, engine.state.value.phase)
        assertEquals(StreamTransport.Http, engine.state.value.transport)
        assertNull(engine.state.value.failure)
        assertNull(engine.state.value.metadata)
        advance(engine, active)
        engine.metadata(active, "\u202EEmisja – Ä\u0000")
        assertEquals("Emisja – Ä", engine.state.value.metadata?.title)
        engine.metadata(oldA, "obsolete")
        assertEquals("Emisja – Ä", engine.state.value.metadata?.title)
        engine.metadata(active, "🎶".repeat(300))
        assertEquals("🎶".repeat(256), engine.state.value.metadata?.title)
    }

    @Test
    fun watchdogAndRetriesAreBoundedAndStopCancelsDelayedCallbacks() = withMachine { engine, output, clock ->
        engine.play(a)
        clock.advance(11_999)
        assertTrue(output.stopped.isEmpty())
        clock.advance(1)
        assertEquals(Kind.PreparationTimeout, engine.state.value.failure?.kind)
        for (delay in listOf(1_000L, 2_000L, 4_000L)) {
            val previous = output.current
            clock.advance(delay - 1)
            assertEquals(previous, output.current)
            clock.advance(1)
            assertNotEquals(previous, output.current)
            engine.failed(output.current, PlaybackFailure(Kind.ReadInactivity))
        }
        assertEquals(PlaybackFailure(Kind.RetryExhausted, lastFailure = Kind.ReadInactivity), engine.state.value.failure)
        engine.play(a)
        engine.failed(output.current, PlaybackFailure(Kind.ConnectionFailure))
        val queued = clock.lastAction
        engine.stop()
        engine.play(b)
        val new = output.current
        queued()
        clock.advance(1_000)
        assertEquals(new, output.current)
        assertEquals(b.id, engine.state.value.station?.id)
    }

    @Test
    fun stableAdvancingPlaybackRefreshesAllowanceAndRateLimitsNeverRetry() = withMachine { engine, output, clock ->
        engine.play(a)
        engine.failed(output.current, PlaybackFailure(Kind.ConnectionFailure))
        clock.advance(1_000)
        advance(engine, output.current)
        clock.advance(60_000)
        engine.failed(output.current, PlaybackFailure(Kind.HttpFailure, 503, 3_000))
        val previous = output.current
        clock.advance(2_999)
        assertEquals(previous, output.current)
        clock.advance(1)
        val after503 = output.current
        engine.failed(after503, PlaybackFailure(Kind.ConnectionFailure))
        clock.advance(1_999)
        assertEquals(after503, output.current)
        clock.advance(1)
        assertNotEquals(after503, output.current)
        engine.failed(output.current, PlaybackFailure(Kind.RateLimited, 429, 1_000))
        clock.advance(10_000)
        assertEquals(Kind.RateLimited, engine.state.value.failure?.kind)
        assertEquals(4, output.started.size)
    }

    @Test
    fun focusSuppressionAndPermanentLossNeverBecomeUserPlay() = withMachine { engine, output, clock ->
        engine.play(a)
        advance(engine, output.current)
        engine.suppressed(output.current, PlaybackSuppression.AudioFocus)
        assertTrue(engine.state.value.playRequested)
        assertEquals(PlaybackPhase.Paused, engine.state.value.phase)
        engine.suppressed(output.current, null)
        assertEquals(PlaybackPhase.Playing, engine.state.value.phase)
        clock.advance(5_000)
        assertEquals(PlaybackPhase.Playing, engine.state.value.phase)
        engine.interrupted(output.current)
        assertFalse(engine.state.value.playRequested)
        engine.resume()
        engine.suppressed(output.current, PlaybackSuppression.AudioFocus)
        clock.advance(5_000)
        assertFalse(engine.state.value.playRequested)
        engine.networkChanged()
        assertEquals(2, output.started.size)
    }

    @Test
    fun terminalSecurityFailuresAndReleasePreventFurtherWork() = withMachine { engine, output, clock ->
        engine.play(a)
        engine.failed(output.current, PlaybackFailure(Kind.TlsTrust))
        assertFalse(engine.state.value.playRequested)
        assertEquals(Kind.TlsTrust, engine.state.value.failure?.kind)
        clock.advance(15_000)
        assertEquals(1, output.started.size)
        engine.play(b)
        val preparing = output.current
        engine.release()
        engine.release()
        engine.play(a)
        engine.failed(preparing, PlaybackFailure(Kind.ConnectionFailure))
        clock.advance(15_000)
        assertEquals(2, output.started.size)
        assertEquals(Kind.Released, engine.state.value.failure?.kind)
        assertEquals(listOf(preparing), output.stopped.takeLast(1))
        assertEquals(1, output.releases)
    }

    @Test
    fun stopClearsBufferingAndAnActiveNetworkChangeRetiresTheAttempt() = withMachine { engine, output, clock ->
        engine.play(a)
        engine.opened(output.current, StreamTransport.Http)
        engine.stop()
        assertEquals(PlaybackState(), engine.state.value)
        engine.play(b)
        advance(engine, output.current)
        val previous = output.current
        engine.networkChanged()
        engine.networkChanged()
        assertEquals(previous, output.stopped.last())
        clock.advance(1_000)
        assertNotEquals(previous, output.current)
        advance(engine, output.current)
        engine.release()
        assertEquals(3, output.stopped.size)
    }

    private fun advance(engine: PlaybackOperations, generation: Long) {
        engine.playingChanged(generation, true)
        engine.advancing(generation)
    }

    private fun withMachine(test: (PlaybackOperations, Output, Clock) -> Unit) {
        val clock = Clock()
        val output = Output()
        test(PlaybackOperations(output, clock::schedule, StreamNetworkPolicy()), output, clock)
    }

    private class Output : PlaybackOutput {
        val started = mutableListOf<Long>()
        val stopped = mutableListOf<Long>()
        val current get() = started.last()
        var watching = false
        var releases = 0

        override fun start(generation: Long, url: HttpUrl) { started.add(generation) }
        override fun stop() { stopped.add(current) }
        override fun watchNetworkChanges(enabled: Boolean) { watching = enabled }
        override fun release() { releases++ }
    }

    private class Clock {
        private var elapsed = 0L
        private val timers = mutableListOf<Timer>()
        val lastAction: () -> Unit get() = timers.last().run

        fun schedule(delay: Long, task: () -> Unit): ScheduledPlaybackTask {
            val timer = Timer(elapsed + delay, task)
            timers.add(timer)
            return ScheduledPlaybackTask { timer.canceled = true }
        }

        fun advance(delta: Long) {
            val deadline = elapsed + delta
            while (true) {
                val next = timers.filter { !it.canceled && it.at <= deadline }.minByOrNull { it.at } ?: break
                timers.remove(next)
                elapsed = next.at
                next.run()
            }
            elapsed = deadline
        }

        private class Timer(val at: Long, val run: () -> Unit, var canceled: Boolean = false)
    }
}
