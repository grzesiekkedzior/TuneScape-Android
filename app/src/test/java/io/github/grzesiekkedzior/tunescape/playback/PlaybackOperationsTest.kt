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
    fun browserPreparationDoesNotStartAudioAndSwitchRetainsExistingPlayIntent() = withMachine { engine, output, _ ->
        engine.selectFromLibrary(a)
        assertEquals(PlaybackPhase.Paused, engine.state.value.phase)
        assertEquals(a.id, engine.state.value.station?.id)
        assertTrue(output.started.isEmpty())
        val revision = engine.state.value.selectionRevision
        engine.selectFromLibrary(a)
        assertEquals(revision, engine.state.value.selectionRevision)
        engine.resume()
        val first = output.current
        assertEquals(1, output.started.size)
        engine.selectFromLibrary(b)
        assertEquals(b.id, engine.state.value.station?.id)
        assertTrue(engine.state.value.playRequested)
        assertEquals(listOf(first), output.stopped)
        assertEquals(2, output.started.size)
        engine.stop()
        assertEquals(PlaybackState(), engine.state.value)
    }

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
        engine.receiveTitle(playing, "Previously playing")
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
        engine.receiveTitle(oldB, "obsolete")
        engine.failed(oldA, PlaybackFailure(Kind.TlsHostname))
        assertEquals(PlaybackPhase.Connecting, engine.state.value.phase)
        assertEquals(StreamTransport.Http, engine.state.value.transport)
        assertNull(engine.state.value.failure)
        assertNull(engine.state.value.metadata)
        advance(engine, active)
        engine.receiveTitle(active, "\u202EEmisja – Ä\u0000")
        assertEquals("Emisja – Ä", engine.state.value.metadata?.title)
        engine.receiveTitle(oldA, "obsolete")
        assertEquals("Emisja – Ä", engine.state.value.metadata?.title)
        engine.receiveTitle(active, "🎶".repeat(300))
        assertEquals("🎶".repeat(256), engine.state.value.metadata?.title)
    }

    @Test
    fun favoriteSelectionRejectsAnOlderRevisionEvenWhenTheSameIdReturns() = withMachine { engine, output, clock ->
        engine.play(a)
        val first = FavoriteSelection(a.id, requireNotNull(engine.state.value.selectionRevision))
        assertEquals(a, engine.stationForFavorite(first))
        engine.pause()
        engine.resume()
        assertEquals(a, engine.stationForFavorite(first))
        engine.failed(output.current, PlaybackFailure(Kind.ConnectionFailure))
        clock.advance(1_000)
        assertEquals(a, engine.stationForFavorite(first))
        engine.play(b)
        val replacement = a.copy(streamUrl = "https://radio.audit.test:8443/new")
        engine.play(replacement)
        val latest = FavoriteSelection(a.id, requireNotNull(engine.state.value.selectionRevision))
        assertNull(engine.stationForFavorite(first))
        assertEquals(replacement, engine.stationForFavorite(latest))
        engine.stop()
        assertNull(engine.stationForFavorite(latest))
    }

    @Test
    fun snapshotOmitsSourceAddressReusedAsDisplayMetadata() = withMachine { engine, output, _ ->
        engine.play(a.copy(name = "Play ${a.streamUrl}", faviconUrl = a.streamUrl, tags = listOf(a.streamUrl, "rock")))
        val generation = output.current
        advance(engine, generation)
        engine.receiveTitle(generation, a.streamUrl)
        engine.icyHeaders(generation, a.streamUrl, "Rock", 128)
        val snapshot = engine.state.value
        assertEquals(PlaybackStation(a.id, a.id, tags = listOf("rock")), snapshot.station)
        assertNull(snapshot.metadata)
        assertEquals(PlaybackStreamInfo(icyGenre = "Rock", icyBitrateKbps = 128), snapshot.streamInfo)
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

    @Test
    fun changingSuppressionReasonsDoesNotExtendTheInterruptionDeadline() = withMachine { engine, output, clock ->
        engine.play(a)
        val generation = output.current
        advance(engine, generation)
        engine.suppressed(generation, PlaybackSuppression.AudioFocus)
        clock.advance(4_999)
        engine.suppressed(generation, PlaybackSuppression.OutputRoute)
        assertTrue(engine.state.value.playRequested)
        clock.advance(1)
        assertFalse(engine.state.value.playRequested)
        assertNull(engine.state.value.suppression)
        assertEquals(listOf(generation), output.stopped)
    }

    @Test
    fun replacingAStationDuringRetryCannotReopenThePreviousSelection() = withMachine { engine, output, clock ->
        engine.play(a)
        engine.failed(output.current, PlaybackFailure(Kind.DnsFailure))
        val canceledRetry = clock.lastAction
        engine.play(b)
        val replacement = output.current
        canceledRetry()
        clock.advance(1_000)
        assertEquals(replacement, output.current)
        assertEquals(b.id, engine.state.value.station?.id)
        assertEquals(2, output.started.size)
        assertEquals(1, clock.pending)
    }

    @Test
    fun stoppingWhileRetryWaitsRejectsTheTimerAndLateTitle() = withMachine { engine, output, clock ->
        engine.play(a)
        val generation = output.current
        engine.failed(generation, PlaybackFailure(Kind.StreamEnded))
        val canceledRetry = clock.lastAction
        engine.stop()
        engine.stop()
        canceledRetry()
        engine.receiveTitle(generation, "Late title")
        clock.advance(60_000)
        assertEquals(PlaybackState(), engine.state.value)
        assertEquals(listOf(generation), output.started)
        assertEquals(listOf(generation), output.stopped)
        assertEquals(0, clock.pending)
        assertFalse(output.watching)
    }

    @Test
    fun anUnsupportedRetryAfterDoesNotStartAnotherOperation() = withMachine { engine, output, clock ->
        engine.play(a)
        val generation = output.current
        val failure = PlaybackFailure(Kind.HttpFailure, 503, 4_001)
        engine.failed(generation, failure)
        clock.advance(60_000)
        assertEquals(PlaybackPhase.Error, engine.state.value.phase)
        assertEquals(failure, engine.state.value.failure)
        assertEquals(1, output.started.size)
        assertEquals(0, clock.pending)
    }

    @Test
    fun rebufferingRestartsTheSixtySecondStableRetryWindow() = withMachine { engine, output, clock ->
        engine.play(a)
        engine.failed(output.current, PlaybackFailure(Kind.ConnectionFailure))
        clock.advance(1_000)
        val generation = output.current
        advance(engine, generation)
        clock.advance(59_000)
        engine.playingChanged(generation, false)
        engine.playingChanged(generation, true)
        clock.advance(59_999)
        engine.failed(generation, PlaybackFailure(Kind.ReadInactivity))
        clock.advance(1_999)
        assertEquals(2, output.started.size)
        clock.advance(1)
        assertEquals(3, output.started.size)
    }

    @Test
    fun rapidRepeatedPlayDoesNotMultiplyActiveAttemptsOrWatchdogs() = withMachine { engine, output, clock ->
        repeat(100) { engine.play(a) }
        assertEquals(1, output.started.size)
        assertEquals(1, output.peakActive)
        assertEquals(1, clock.pending)
        engine.release()
        assertNull(output.active)
        assertEquals(0, clock.pending)
    }

    @Test
    fun aHundredLifecycleCyclesCloseEveryAttemptAndClearTimers() = withMachine { engine, output, clock ->
        repeat(100) {
            engine.play(a)
            val initial = output.current
            advance(engine, initial)
            engine.pause()
            assertNull(output.active)
            assertEquals(0, clock.pending)
            engine.resume()
            assertNotEquals(initial, output.current)
            engine.stop()
            assertEquals(PlaybackState(), engine.state.value)
            assertNull(output.active)
            assertEquals(0, clock.pending)
        }
        engine.release()
        assertEquals(200, output.started.toSet().size)
        assertEquals(output.started, output.stopped)
        assertEquals(1, output.peakActive)
        assertEquals(1, output.releases)
        assertFalse(output.watching)
    }

    @Test
    fun aHundredStationReplacementsKeepOneOwnerAndRejectOldCallbacks() = withMachine { engine, output, clock ->
        engine.play(a)
        repeat(100) { index ->
            val retired = output.current
            val selected = if (index % 2 == 0) b else a
            engine.play(selected)
            engine.receiveTitle(retired, "Retired station")
            engine.failed(retired, PlaybackFailure(Kind.ConnectionFailure))
            assertEquals(selected.id, engine.state.value.station?.id)
            assertNull(engine.state.value.metadata)
            assertNull(engine.state.value.failure)
            assertEquals(1, clock.pending)
        }
        engine.release()
        assertEquals(101, output.started.toSet().size)
        assertEquals(output.started, output.stopped)
        assertEquals(1, output.peakActive)
        assertEquals(0, clock.pending)
    }

    @Test
    fun anExpiredPauseCannotInterruptAResumeAlreadyOnTheCommandQueue() = withMachine { engine, output, _ ->
        engine.play(a)
        engine.pause()
        val firstPause = engine.state.value
        engine.resume()
        val resumed = output.current
        engine.expirePause(firstPause)
        assertEquals(PlaybackPhase.Connecting, engine.state.value.phase)
        assertEquals(resumed, output.active)
    }

    @Test
    fun anExpiredPauseCannotClearALaterPauseOfTheSameStation() = withMachine { engine, output, _ ->
        engine.play(a)
        engine.pause()
        val firstPause = engine.state.value
        engine.resume()
        engine.pause()
        val secondPause = engine.state.value
        assertEquals(firstPause, secondPause)
        assertNotSame(firstPause, secondPause)
        engine.expirePause(firstPause)
        assertSame(secondPause, engine.state.value)
        engine.expirePause(secondPause)
        engine.resume()
        assertEquals(PlaybackState(), engine.state.value)
        assertEquals(2, output.started.size)
    }

    @Test
    fun updatesAreDeduplicatedAndExplicitEmptyTitleClearsTheCurrentConnection() = withMachine { engine, output, _ ->
        engine.play(a)
        val generation = output.current
        advance(engine, generation)
        assertNull(engine.state.value.metadata)
        engine.receiveTitle(generation, "Host – programme")
        val first = engine.state.value
        engine.receiveTitle(generation, "  Host – programme\u0000 ")
        assertSame(first, engine.state.value)
        engine.receiveTitle(generation, "Headlines only")
        assertEquals("Headlines only", engine.state.value.metadata?.title)
        engine.receiveTitle(generation, "\r\n\u202e ")
        assertNull(engine.state.value.metadata)
        assertEquals(PlaybackPhase.Playing, engine.state.value.phase)
    }

    @Test
    fun reconnectDoesNotInheritTitleOrFormatAndOnlyAcceptsEventsFromItsOwnGeneration() =
        withMachine { engine, output, clock ->
            engine.play(a)
            val initial = output.current
            val info = PlaybackStreamInfo(decoderCodec = DecoderCodec.Mp3, icyBitrateKbps = 128)
            engine.audioFormat(initial, DecoderCodec.Mp3, null)
            engine.icyHeaders(initial, null, null, 128)
            engine.receiveTitle(initial, "Retired title")
            engine.failed(initial, PlaybackFailure(Kind.ConnectionFailure))
            assertNull(engine.state.value.metadata)
            assertNull(engine.state.value.streamInfo)
            clock.advance(1000)
            engine.audioFormat(initial, DecoderCodec.Mp3, null)
            engine.icyHeaders(initial, null, null, 128)
            engine.receiveTitle(initial, "Late title")
            assertNull(engine.state.value.metadata)
            assertNull(engine.state.value.streamInfo)
            engine.audioFormat(output.current, DecoderCodec.Mp3, null)
            engine.icyHeaders(output.current, null, null, 128)
            assertEquals(info, engine.state.value.streamInfo)
            engine.receiveTitle(output.current, "Current title")
            engine.stop()
            assertEquals(PlaybackState(), engine.state.value)
        }

    @Test
    fun titleKeepsUnicodeAndWordBoundariesWithinTheIcyInputLimit() {
        assertEquals("مرحبا 日本 🎸 On air", sanitizeIcyTitle("\u2067مرحبا\u2069 日本 🎸\nOn\tair\uD800\u0001"))
        assertNull(sanitizeIcyTitle("\u0000".repeat(4_080) + "beyond the ICY block"))
        assertNull(sanitizeIcyTitle(" "))
    }

    private fun PlaybackOperations.receiveTitle(generation: Long, raw: String) {
        metadata(generation, sanitizeIcyTitle(raw)?.let(::PlaybackMetadata))
    }

    @Test
    fun onlyFirstAdvancingOutputPerSelectionRecordsAcrossPhoneAndLibrary() = withMachine { engine, output, clock ->
        val history = mutableListOf<String>()
        engine.onPlaybackStarted = { history.add(it.id) }
        engine.play(a)
        val failed = output.current
        engine.playingChanged(failed, true)
        engine.failed(failed, PlaybackFailure(Kind.TlsHostname))
        engine.advancing(failed)
        assertTrue(history.isEmpty())

        engine.selectFromLibrary(b)
        engine.resume()
        advance(engine, output.current)
        assertEquals(listOf(b.id), history)
        history.clear()
        engine.buffering(output.current)
        advance(engine, output.current)
        engine.pause()
        engine.resume()
        advance(engine, output.current)
        engine.networkChanged()
        clock.advance(1_000)
        advance(engine, output.current)
        assertTrue(history.isEmpty())

        engine.play(a)
        advance(engine, output.current)
        engine.stop()
        engine.play(a)
        advance(engine, output.current)
        assertEquals(listOf(a.id, a.id), history)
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
        var active: Long? = null
            private set
        var peakActive = 0
            private set

        override fun start(generation: Long, url: HttpUrl) {
            check(active == null) { "Previous output remains open" }
            active = generation
            peakActive = 1
            started.add(generation)
        }
        override fun stop() {
            stopped.add(checkNotNull(active))
            active = null
        }
        override fun watchNetworkChanges(enabled: Boolean) { watching = enabled }
        override fun release() { releases++ }
    }

    @Test
    fun sleepExpiryStopsCurrentStationAfterPauseAndCancelsRetry() = withMachine { engine, output, clock ->
        val timer = SleepTimer({ clock.elapsed }, clock::schedule, {}, engine::stop)
        timer.start(5)
        assertEquals(PlaybackState(), engine.state.value)
        clock.advance(299_000)
        engine.play(a)
        engine.pause()
        engine.resume()
        engine.play(b)
        engine.failed(output.current, PlaybackFailure(Kind.ConnectionFailure))
        clock.advance(1_000)
        assertEquals(PlaybackState(), engine.state.value)
        clock.advance(60_000)
        assertEquals(0, clock.pending)
        assertEquals(PlaybackState(), engine.state.value)
    }

    @Test
    fun sleepExpiryDuringBufferingRejectsLateAudio() = withMachine { engine, output, clock ->
        val timer = SleepTimer({ clock.elapsed }, clock::schedule, {}, engine::stop)
        timer.start(5)
        clock.advance(299_999)
        engine.play(a)
        val generation = output.current
        engine.opened(generation, StreamTransport.Http)
        clock.advance(1)
        advance(engine, generation)
        assertEquals(PlaybackState(), engine.state.value)
        assertEquals(0, clock.pending)
    }

    private class Clock {
        var elapsed = 0L
            private set
        private val timers = mutableListOf<Timer>()
        val lastAction: () -> Unit get() = timers.last().run
        val pending: Int get() = timers.count { !it.canceled }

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
