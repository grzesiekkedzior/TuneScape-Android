package io.github.grzesiekkedzior.tunescape.ui.playback

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.data.settings.withRestoredThemeSettings
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.playback.FavoriteSelection
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure
import io.github.grzesiekkedzior.tunescape.playback.PlaybackMetadata
import io.github.grzesiekkedzior.tunescape.playback.PlaybackPhase
import io.github.grzesiekkedzior.tunescape.playback.PlaybackSessionConnection
import io.github.grzesiekkedzior.tunescape.playback.PlaybackState
import io.github.grzesiekkedzior.tunescape.playback.PlaybackSuppression
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStreamInfo
import io.github.grzesiekkedzior.tunescape.playback.playbackIdentity
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.Detail
import io.github.grzesiekkedzior.tunescape.ui.navigation.Primary
import io.github.grzesiekkedzior.tunescape.playback.SessionPlaybackController.Connection
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerStatus
import io.github.grzesiekkedzior.tunescape.ui.nowplaying.waveformMayAnimate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class PlaybackViewModelTest {
    @Test
    fun waveformRequiresConfirmedPlaybackAndAnActiveInteractiveWindow() = controlled {
        val owned = playReady()
        val active = state(PlayerStatus.Playing)
        assertTrue(active.isActivelyPlaying)
        assertTrue(waveformMayAnimate(active.isActivelyPlaying, true, true, true))
        assertFalse(waveformMayAnimate(true, false, true, true))
        assertFalse(waveformMayAnimate(true, true, false, true))
        assertFalse(waveformMayAnimate(true, true, true, false))

        owned.publish("a", PlaybackPhase.Connecting)
        assertFalse(state(PlayerStatus.Connecting).isActivelyPlaying)
        owned.publish("a", PlaybackPhase.Buffering)
        assertFalse(state(PlayerStatus.Buffering).isActivelyPlaying)
        owned.publish("a", PlaybackPhase.Paused)
        assertFalse(state(PlayerStatus.Paused).isActivelyPlaying)
        owned.state.value = owned.state.value.copy(
            phase = PlaybackPhase.Playing, playRequested = true, suppression = PlaybackSuppression.AudioFocus,
        )
        assertFalse(state(PlayerStatus.Playing).isActivelyPlaying)
        owned.connection.value = Connection.Disconnected
        assertFalse(state(PlayerStatus.Disconnected).isActivelyPlaying)
    }

    @Test
    fun tappingActiveStationNeverMapsToPauseCancelOrAnotherConnection() = controlled {
        val owned = playReady()
        assertNull(model.state.value.rowTapControl("a"))
        assertEquals(StationControl.Pause, model.state.value.rowControl("a"))
        assertEquals(StationControl.Play, model.state.value.rowTapControl("b"))
        owned.publish("a", PlaybackPhase.Buffering)
        assertNull(state(PlayerStatus.Buffering).rowTapControl("a"))
        owned.publish("a", PlaybackPhase.Paused)
        assertEquals(StationControl.Resume, state(PlayerStatus.Paused).rowTapControl("a"))
        assertEquals(listOf("play:a"), owned.calls)
        owned.publish("a", PlaybackPhase.Error)
        assertEquals(StationControl.Play, state(PlayerStatus.StreamFailed).rowTapControl("a"))
        assertEquals(listOf("play:a", "close"), owned.calls)
        assertSame(owned, sessions.single())
    }

    @Test
    fun savingThemeLeavesTheActiveSessionAndIcyPresentationIntact() = controlled {
        val owned = playReady()
        owned.publish("a", PlaybackPhase.Playing, title = "Live broadcast")
        val playing = model.state.first { it.liveTitle == "Live broadcast" }
        withRestoredThemeSettings { settings ->
            settings.selectTheme(ThemeId.Nordic)
            settings.state.first { it.confirmed.theme == ThemeId.Nordic }
            assertEquals(playing, model.state.value)
            assertSame(owned, sessions.single())
            assertEquals(listOf("play:a"), owned.calls)

            model.controlPlayer(StationControl.Pause)
            owned.publish("a", PlaybackPhase.Paused)
            state(PlayerStatus.Paused)
            assertEquals(listOf("play:a", "pause"), owned.calls)
            assertEquals(ThemeId.Nordic, settings.state.value.confirmed.theme)
        }
    }

    @Test
    fun coldEntryDoesNotBindAndOnlyTheLatestPendingSelectionDispatches() = controlled {
        model.attachExisting()
        assertTrue(sessions.isEmpty())
        assertEquals(PlaybackPresentation(), model.state.value)
        model.play(station("a"))
        model.play(station("b"))
        model.play(station("b"))
        val owned = sessions.single()
        assertEquals(PlayerStatus.ControllerConnecting, model.state.value.status)
        assertEquals("b", model.state.value.station?.id)
        assertTrue(owned.calls.isEmpty())
        owned.connection.value = Connection.Connected
        state(PlayerStatus.Connecting)
        assertEquals(listOf("play:b"), owned.calls)
        owned.publish("b", PlaybackPhase.Playing, title = "Broadcast title")
        val playing = state(PlayerStatus.Playing)
        assertEquals("Broadcast title", playing.liveTitle)
        assertEquals(StationControl.Pause, playing.rowControl(station("b").copy(name = "Other list").id))
        assertEquals(StationControl.Play, playing.rowControl("a"))
        assertEquals("https://images.invalid/b.png", playing.station?.faviconUrl)
    }

    @Test
    fun stopWhileBindingClosesItAndACompletionCannotDispatchPlay() = controlled {
        model.play(station("a"))
        val retired = sessions.single()
        model.controlPlayer(StationControl.Cancel)
        assertEquals(PlaybackPresentation(), model.state.value)
        retired.connection.value = Connection.Connected
        retired.publish("a", PlaybackPhase.Playing)
        yield()
        assertEquals(listOf("close"), retired.calls)
        assertNull(model.state.value.station)
    }

    @Test
    fun activeSelectionPauseResumeAndConfirmedStopAreSerialized() = controlled {
        val owned = playReady()
        model.controlStation(station("a"), StationControl.Pause)
        model.controlStation(station("a"), StationControl.Pause)
        assertEquals(listOf("play:a", "pause"), owned.calls)
        owned.publish("a", PlaybackPhase.Paused)
        state(PlayerStatus.Paused)
        model.controlPlayer(StationControl.Resume)
        model.controlPlayer(StationControl.Resume)
        owned.publish("a", PlaybackPhase.Buffering)
        state(PlayerStatus.Buffering)
        assertEquals(listOf("play:a", "pause", "resume"), owned.calls)
        model.stop()
        model.stop()
        assertEquals(PlayerStatus.Stopping, model.state.value.status)
        owned.publish("a", PlaybackPhase.Playing)
        yield()
        assertEquals(PlayerStatus.Stopping, model.state.value.status)
        owned.stopOutcome?.invoke(true)
        assertEquals(PlaybackPresentation(), model.state.value)
        assertEquals(listOf("play:a", "pause", "resume", "stop", "close"), owned.calls)
    }

    @Test
    fun replacementAndReturningToSameIdentityIgnoreOldCommandRejections() = controlled {
        val owned = playReady()
        model.play(station("b"))
        val rejectB = owned.rejectLast
        model.play(station("a"))
        rejectB?.invoke()
        owned.publish("b", PlaybackPhase.Playing)
        yield()
        assertEquals("a", model.state.value.station?.id)
        assertEquals(PlayerStatus.Connecting, model.state.value.status)
        owned.publish("a", PlaybackPhase.Playing, title = "New attempt")
        assertEquals("New attempt", state(PlayerStatus.Playing).liveTitle)
        assertEquals(listOf("play:a", "play:b", "play:a"), owned.calls)
    }

    @Test
    fun disconnectKeepsDisplayIdentityWithoutPresentingHistoricalPlaying() = controlled {
        val owned = playReady()
        owned.connection.value = Connection.Disconnected
        val lost = state(PlayerStatus.Disconnected)
        assertEquals("a", lost.station?.id)
        assertNull(lost.liveTitle)
        assertEquals(StationControl.Play, lost.control)
        assertEquals(listOf("play:a", "close"), owned.calls)
        yield()
        assertEquals(1, sessions.size)
    }

    @Test
    fun reattachmentObservesServiceWithoutPlayingAndCleanupNeverStopsIt() = controlled {
        retained = true
        model.attachExisting()
        model.attachExisting()
        val owned = sessions.single()
        owned.publish("already-active", PlaybackPhase.Playing)
        owned.connection.value = Connection.Connected
        assertEquals("already-active", state(PlayerStatus.Playing).station?.id)
        assertTrue(owned.calls.isEmpty())
        store.clear()
        assertEquals(listOf("close"), owned.calls)
    }

    @Test
    fun connectionFailureAndRetiredStreamErrorsHaveDistinctPresentation() = controlled {
        model.play(station("a"))
        sessions.single().connection.value = Connection.Failed
        assertNull(state(PlayerStatus.ControllerFailed).failure)
        model.controlPlayer(StationControl.Play)
        val owned = sessions.last()
        owned.connection.value = Connection.Connected
        state(PlayerStatus.Connecting)
        owned.publish("a", PlaybackPhase.Connecting, PlaybackFailure(PlaybackFailure.Kind.ConnectionFailure))
        state(PlayerStatus.Reconnecting)
        owned.publish("a", PlaybackPhase.Error, PlaybackFailure(PlaybackFailure.Kind.RetryExhausted))
        val failure = state(PlayerStatus.StreamFailed)
        assertEquals(PlaybackFailure.Kind.RetryExhausted, failure.failure)
        assertTrue(failure.canRetryFromPlayer)
        assertEquals(listOf("play:a", "close"), owned.calls)
    }

    @Test
    fun newUiOwnerReceivesServiceArtworkAndSeparatesCatalogFromCurrentDecoderInformation() = controlled {
        retained = true
        model.attachExisting()
        val owned = sessions.single()
        val info = PlaybackStreamInfo(decoderBitrateKbps = 96, icyBitrateKbps = 128)
        owned.publish("on-air", PlaybackPhase.Playing, title = "Live text")
        owned.state.value = owned.state.value.copy(
            station = owned.state.value.station?.copy(bitrate = 192),
            streamInfo = info,
        )
        owned.connection.value = Connection.Connected
        val live = state(PlayerStatus.Playing)
        assertEquals("https://images.invalid/on-air.png", live.station?.faviconUrl)
        assertEquals(192, live.station?.bitrate)
        assertEquals(info, live.streamInfo)
        assertEquals("Live text", live.liveTitle)
        owned.connection.value = Connection.Disconnected
        val disconnected = state(PlayerStatus.Disconnected)
        assertNull(disconnected.streamInfo)
        assertNull(disconnected.liveTitle)
        assertEquals(live.station, disconnected.station)
    }

    @Test
    fun rejectingStopRetainsTheSelectionAndReportsTheFailure() = controlled {
        val owned = playReady()
        model.stop()
        assertEquals(PlayerStatus.Stopping, model.state.value.status)
        assertEquals("a", model.state.value.station?.id)
        owned.stopOutcome?.invoke(false)
        assertTrue(model.state.value.commandFailed)
        assertEquals("a", model.state.value.station?.id)
        assertEquals(PlayerStatus.Playing, model.state.value.status)
    }

    @Test
    fun nowPlayingRestoresSearchAndPrimaryDestinationsWithoutDuplicatingTheRoute() {
        val nav = AppViewModel()
        nav.open(Detail.Tags)
        nav.open(Detail.TagStations("jazz"))
        nav.query("station search")
        val origin = nav.state.value
        repeat(2) { nav.open(Detail.NowPlaying) }
        assertEquals(origin.details + Detail.NowPlaying, nav.state.value.details)
        assertEquals(origin, nav.state.value.catalogDestination)
        nav.back()
        assertEquals(origin, nav.state.value)
        nav.primary(Primary.Settings)
        val settings = nav.state.value
        nav.open(Detail.NowPlaying)
        nav.closeNowPlaying()
        assertEquals(settings, nav.state.value)
    }

    private fun controlled(block: suspend Fixture.() -> Unit) = runBlocking {
        val fixture = Fixture(this)
        try {
            withTimeout(5_000) { fixture.block() }
        } finally {
            fixture.store.clear()
        }
    }

    @Test
    fun expiryRetiresPendingFavoriteAndBindingBeforeEitherCanPlay() = controlled {
        val delayed = model.deferredPlay()
        model.play(station("a"))
        val owned = sessions.single()
        revision++
        delayed(station("b"))
        owned.connection.value = Connection.Connected
        model.state.first { it.station == null && owned.calls.isNotEmpty() }
        assertEquals(listOf("close"), owned.calls)
    }

    private class Fixture(caller: CoroutineScope) {
        var revision = 0L
        val store = ViewModelStore()
        val sessions = mutableListOf<ConnectionFixture>()
        var retained = false
        val model = ViewModelProvider.create(store, viewModelFactory {
            initializer {
                PlaybackViewModel(
                    { ConnectionFixture().also(sessions::add) },
                    { retained },
                    CoroutineScope(caller.coroutineContext + SupervisorJob(caller.coroutineContext[Job])),

                    stopRevision = { revision },
                )
            }
        })[PlaybackViewModel::class]

        suspend fun state(status: PlayerStatus) = model.state.first { it.status == status }

        suspend fun playReady(): ConnectionFixture {
            model.play(station("a"))
            return sessions.single().also {
                it.connection.value = Connection.Connected
                state(PlayerStatus.Connecting)
                it.publish("a", PlaybackPhase.Playing)
                state(PlayerStatus.Playing)
            }
        }
    }

    private class ConnectionFixture : PlaybackSessionConnection {
        override suspend fun saveFavorite(selection: FavoriteSelection) = FavoriteResult.Unavailable
        override val connection = MutableStateFlow(Connection.Connecting)
        override val state = MutableStateFlow(PlaybackState())
        val calls = mutableListOf<String>()
        var stopOutcome: ((Boolean) -> Unit)? = null
        var rejectLast: (() -> Unit)? = null

        override fun play(station: RadioStation) = select(station) {}
        override fun select(station: RadioStation, rejected: () -> Unit) {
            calls += "play:${station.id}"
            rejectLast = rejected
        }
        override fun pause() { calls += "pause" }
        override fun resume() { calls += "resume" }
        override fun stop() { calls += "platform-stop" }
        override fun stopSelection(completed: (Boolean) -> Unit) {
            calls += "stop"
            stopOutcome = completed
        }
        override fun close() { calls += "close" }

        fun publish(id: String, phase: PlaybackPhase, failure: PlaybackFailure? = null, title: String? = null) {
            state.value = PlaybackState(
                station = station(id).playbackIdentity(),
                phase = phase,
                playRequested = phase in listOf(PlaybackPhase.Playing, PlaybackPhase.Connecting, PlaybackPhase.Buffering),
                failure = failure,
                metadata = title?.let(::PlaybackMetadata),
            )
        }
    }

    private companion object {
        fun station(id: String) = RadioStation(id, "Station $id", "https://radio.invalid/$id",
            faviconUrl = "https://images.invalid/$id.png")
    }
}
