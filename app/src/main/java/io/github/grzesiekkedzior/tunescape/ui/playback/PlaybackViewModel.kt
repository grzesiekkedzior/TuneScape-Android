package io.github.grzesiekkedzior.tunescape.ui.playback

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.grzesiekkedzior.tunescape.playback.SleepTimer
import io.github.grzesiekkedzior.tunescape.playback.SleepDeadline
import kotlinx.coroutines.flow.StateFlow
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.FavoriteSelection
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure
import io.github.grzesiekkedzior.tunescape.playback.PlaybackPhase
import io.github.grzesiekkedzior.tunescape.playback.PlaybackSessionConnection
import io.github.grzesiekkedzior.tunescape.playback.PlaybackState
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStreamInfo
import io.github.grzesiekkedzior.tunescape.playback.SessionPlaybackController.Connection
import io.github.grzesiekkedzior.tunescape.playback.playbackIdentity
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal enum class StationControl { Play, Pause, Resume, Cancel }

internal data class PlaybackPresentation(
    val station: PlaybackStation? = null,
    val status: PlayerStatus? = null,
    val control: StationControl? = null,
    val canStop: Boolean = false,
    val canRetryFromPlayer: Boolean = false,
    val liveTitle: String? = null,
    val streamInfo: PlaybackStreamInfo? = null,
    val failure: PlaybackFailure.Kind? = null,
    val lastFailure: PlaybackFailure.Kind? = null,
    val commandFailed: Boolean = false,
    val favoriteSelection: FavoriteSelection? = null,
    val isActivelyPlaying: Boolean = false,
) {
    fun rowControl(id: String): StationControl? = if (station?.id == id) control else StationControl.Play

    fun rowTapControl(id: String): StationControl? = when (val control = rowControl(id)) {
        StationControl.Play, StationControl.Resume -> control
        else -> null
    }
}

/** Owns one on-demand session binding. The session remains the source of playback facts. */
@MainThread
internal class PlaybackViewModel(
    private val openSession: () -> PlaybackSessionConnection,
    private val retainedSessionExists: () -> Boolean,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val serviceTimer: () -> SleepTimer? = { null },
    private val deadline: StateFlow<SleepDeadline?> = MutableStateFlow(null),
    private val stopRevision: () -> Long = { 0L },
) : ViewModel(scope) {
    private class Selection(val station: RadioStation, val revision: Long, var dispatched: Boolean = false)

    private val presentation = MutableStateFlow(PlaybackPresentation())
    val state = presentation.asStateFlow()
    private var session: PlaybackSessionConnection? = null
    private var observations: Job? = null
    private var connection: Connection? = null
    private var snapshot: PlaybackState? = null
    private var pending: Selection? = null
    private var recentStation: RadioStation? = null
    private var expectedPlayIntent: Boolean? = null
    private var stopping = false
    private var commandFailed = false

    private var requestedMinutes: Int? = null

    fun setSleepTimer(minutes: Int?) {
        requestedMinutes = minutes
        if (minutes == null) {
            serviceTimer()?.cancel()
        } else if (session == null) {
            bind()
        } else if (connection == Connection.Connected) {
            applyTimer()
        }
    }

    private fun applyTimer() {
        val minutes = requestedMinutes ?: return
        requestedMinutes = null
        serviceTimer()?.start(minutes)
    }

    fun attachExisting() {
        if (session == null && retainedSessionExists()) bind()
    }

    suspend fun saveFavorite(selection: FavoriteSelection): FavoriteResult {
        val owned = session ?: return FavoriteResult.StaleSelection
        if (state.value.favoriteSelection != selection || owned.connection.value != Connection.Connected) {
            return FavoriteResult.StaleSelection
        }
        return owned.saveFavorite(selection)
    }

    fun deferredPlay(): (RadioStation) -> Unit {
        val revision = stopRevision()
        return { station -> if (revision == stopRevision()) play(station) }
    }

    fun play(station: RadioStation) {
        if (stopping || pending?.station?.id == station.id) return
        if (pending == null && connection == Connection.Connected &&
            snapshot?.station?.id == station.id && snapshot?.playRequested == true) return
        pending = Selection(station, stopRevision())
        recentStation = station
        expectedPlayIntent = null
        commandFailed = false
        val owned = session ?: bind()
        if (owned != null && connection == Connection.Connected) dispatchSelection(owned)
        publish()
    }

    fun controlStation(station: RadioStation, control: StationControl) {
        if (state.value.rowControl(station.id) != control) return
        if (control == StationControl.Play) play(station) else controlPlayer(control)
    }

    fun controlPlayer(control: StationControl) {
        if (state.value.control != control) return
        when (control) {
            StationControl.Play -> recentStation?.takeIf { it.id == state.value.station?.id }?.let(::play)
            StationControl.Pause -> setPlayIntent(false)
            StationControl.Resume -> setPlayIntent(true)
            StationControl.Cancel -> stop()
        }
    }

    fun stop() {
        if (stopping || !state.value.canStop) return
        val owned = session
        pending = null
        expectedPlayIntent = null
        commandFailed = false
        if (owned == null || connection != Connection.Connected) {
            clearSelection()
            return
        }
        stopping = true
        publish()
        owned.stopSelection { applied ->
            if (session === owned && stopping) {
                if (applied) clearSelection() else {
                    stopping = false
                    commandFailed = true
                    publish()
                }
            }
        }
    }

    private fun setPlayIntent(play: Boolean) {
        val owned = session ?: return
        if (stopping || pending != null || expectedPlayIntent != null || connection != Connection.Connected) return
        expectedPlayIntent = play
        if (play) owned.resume() else owned.pause()
    }

    private fun bind(): PlaybackSessionConnection? {
        connection = Connection.Connecting
        publish()
        val owned = try {
            openSession()
        } catch (_: IllegalStateException) {
            markDisconnected(Connection.Failed)
            return null
        }
        session = owned
        observations = viewModelScope.launch {
            combine(owned.connection, owned.state, deadline) { _, _, _ -> Unit }.collect {
                if (session === owned) update(owned)
            }
        }
        return owned
    }

    private fun update(owned: PlaybackSessionConnection) {
        when (val actual = owned.connection.value) {
            Connection.Connecting -> connection = actual
            Connection.Failed, Connection.Disconnected, Connection.Closed -> {
                markDisconnected(if (actual == Connection.Failed) actual else Connection.Disconnected)
                return
            }
            Connection.Connected -> {
                connection = actual
                applyTimer()
                val latest = owned.state.value
                val changed = latest !== snapshot
                snapshot = latest
                if (stopping) return
                if (pending?.revision?.let { it != stopRevision() } == true) pending = null
                val selection = pending
                if (selection != null && !selection.dispatched) {
                    dispatchSelection(owned)
                } else if (changed && selection?.station?.id == latest.station?.id) {
                    pending = null
                }
                if (expectedPlayIntent == latest.playRequested ||
                    latest.phase == PlaybackPhase.Idle || latest.phase == PlaybackPhase.Error
                ) expectedPlayIntent = null
                if (pending == null && latest.phase == PlaybackPhase.Idle) {
                    clearSelection()
                    return
                }
                if (pending == null && latest.phase == PlaybackPhase.Error && deadline.value == null) {
                    detach()
                    connection = null
                }
            }
        }
        publish()
    }

    private fun dispatchSelection(owned: PlaybackSessionConnection) {
        val selection = pending?.takeUnless { it.dispatched } ?: return
        selection.dispatched = true
        owned.select(selection.station) {
            if (session === owned && pending === selection) {
                pending = null
                commandFailed = true
                if (snapshot?.station == null) {
                    detach()
                    connection = Connection.Failed
                }
                publish()
            }
        }
    }

    private fun markDisconnected(actual: Connection) {
        detach()
        pending = null
        expectedPlayIntent = null
        stopping = false
        commandFailed = false
        connection = actual
        publish()
    }

    private fun clearSelection() {
        // Keep the existing binding for a timer configured before playback.
        if (deadline.value == null) {
            detach()
            connection = null
            snapshot = null
        }
        pending = null
        recentStation = null
        expectedPlayIntent = null
        commandFailed = false
        stopping = false
        publish()
    }

    private fun detach() {
        requestedMinutes = null
        val owned = session
        session = null
        observations?.cancel()
        observations = null
        owned?.close()
    }

    private fun publish() {
        val selected = pending?.station?.playbackIdentity()
            ?: snapshot?.station
            ?: recentStation?.playbackIdentity()
        val status = when {
            selected == null -> null
            stopping -> PlayerStatus.Stopping
            connection == Connection.Failed -> PlayerStatus.ControllerFailed
            connection == Connection.Disconnected -> PlayerStatus.Disconnected
            connection == Connection.Connecting -> PlayerStatus.ControllerConnecting
            pending != null -> PlayerStatus.Connecting
            else -> snapshot?.playerStatus()
        }
        val control = when (status) {
            PlayerStatus.Playing, PlayerStatus.Interrupted -> StationControl.Pause
            PlayerStatus.Paused -> StationControl.Resume
            PlayerStatus.ControllerConnecting, PlayerStatus.Connecting, PlayerStatus.Buffering, PlayerStatus.Reconnecting ->
                StationControl.Cancel
            PlayerStatus.StreamFailed, PlayerStatus.ControllerFailed, PlayerStatus.Disconnected -> StationControl.Play
            else -> null
        }
        val remembered = recentStation?.takeIf { it.id == selected?.id }
        presentation.value = PlaybackPresentation(
            station = selected,
            status = status,
            control = control,
            canStop = selected != null && !stopping && status != PlayerStatus.Disconnected,
            canRetryFromPlayer = remembered != null,
            liveTitle = snapshot?.metadata?.title.takeIf { status == PlayerStatus.Playing && connection == Connection.Connected },
            streamInfo = snapshot?.streamInfo.takeIf {
                connection == Connection.Connected && pending == null &&
                    (status == PlayerStatus.Playing || status == PlayerStatus.Buffering || status == PlayerStatus.Interrupted)
            },
            failure = snapshot?.failure?.kind.takeIf { status == PlayerStatus.StreamFailed },
            lastFailure = snapshot?.failure?.lastFailure.takeIf { status == PlayerStatus.StreamFailed },
            commandFailed = commandFailed && status != PlayerStatus.ControllerFailed,
            favoriteSelection = selected?.id?.let { id ->
                snapshot?.selectionRevision?.takeIf { connection == Connection.Connected && pending == null && !stopping }
                    ?.let { FavoriteSelection(id, it) }
            },
            isActivelyPlaying = status == PlayerStatus.Playing && connection == Connection.Connected &&
                snapshot?.let { it.playRequested && it.suppression == null } == true,
        )
    }

    private fun PlaybackState.playerStatus(): PlayerStatus? = when (phase) {
        PlaybackPhase.Idle -> null
        PlaybackPhase.Connecting -> if (failure == null) PlayerStatus.Connecting else PlayerStatus.Reconnecting
        PlaybackPhase.Buffering -> PlayerStatus.Buffering
        PlaybackPhase.Playing -> PlayerStatus.Playing
        PlaybackPhase.Paused -> if (playRequested) PlayerStatus.Interrupted else PlayerStatus.Paused
        PlaybackPhase.Stopping -> PlayerStatus.Stopping
        PlaybackPhase.Error -> PlayerStatus.StreamFailed
    }

    override fun onCleared() = detach()
}
