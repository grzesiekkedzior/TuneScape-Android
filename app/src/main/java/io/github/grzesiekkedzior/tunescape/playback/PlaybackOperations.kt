package io.github.grzesiekkedzior.tunescape.playback

import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamException
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamUrlPolicy
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl

internal fun interface ScheduledPlaybackTask {
    fun cancel()
}

internal interface PlaybackOutput {
    fun start(generation: Long, url: HttpUrl)
    fun stop()
    fun watchNetworkChanges(enabled: Boolean)
    fun release()
}

/** Command and event transitions run on the same thread as the output. */
internal class PlaybackOperations(
    private val output: PlaybackOutput,
    private val schedule: (Long, () -> Unit) -> ScheduledPlaybackTask,
    private val policy: StreamNetworkPolicy,
) : PlaybackController {
    private val snapshot = MutableStateFlow(PlaybackState())
    override val state = snapshot.asStateFlow()

    var onPlaybackStarted: (RadioStation) -> Unit = {}
    private var recordedRevision: Long? = null
    private var selected: RadioStation? = null
    private var active: Attempt? = null
    private var retry: ScheduledPlaybackTask? = null
    private var retries = 0
    private var sequence = 0L
    private var released = false

    override fun play(station: RadioStation) {
        if (released) return
        if (selected?.id == station.id && selected?.streamUrl == station.streamUrl &&
            snapshot.value.playRequested
        ) return
        startSelection(station, selectionRevisions.incrementAndGet())
    }

    /** A browser may prepare a selection without requesting audio. Preserve play intent on a switch. */
    fun selectFromLibrary(station: RadioStation) {
        if (released) return
        if (snapshot.value.playRequested) {
            play(station)
            return
        }
        if (selected == station && snapshot.value.phase == PlaybackPhase.Paused) return
        discardAttempt()
        output.watchNetworkChanges(false)
        selected = station
        retries = 0
        snapshot.value = PlaybackState(
            station = station.playbackIdentity(),
            phase = PlaybackPhase.Paused,
            selectionRevision = selectionRevisions.incrementAndGet(),
        )
    }

    private fun startSelection(station: RadioStation, revision: Long) {
        discardAttempt()
        selected = station
        retries = 0
        snapshot.value = PlaybackState(
            station = station.playbackIdentity(),
            phase = PlaybackPhase.Connecting,
            playRequested = true,
            selectionRevision = revision,
        )
        startAttempt(station)
    }

    override fun pause() {
        if (released || !snapshot.value.playRequested) return
        discardAttempt()
        output.watchNetworkChanges(false)
        snapshot.value = snapshot.value.copy(
            phase = PlaybackPhase.Paused, playRequested = false, suppression = null, metadata = null,
            streamInfo = null,
        )
    }

    override fun resume() {
        if (snapshot.value.phase == PlaybackPhase.Paused && !snapshot.value.playRequested) {
            val revision = snapshot.value.selectionRevision ?: return
            selected?.let { startSelection(it, revision) }
        }
    }

    fun stationForFavorite(selection: FavoriteSelection): RadioStation? =
        selected?.takeIf { it.id == selection.stationId && snapshot.value.selectionRevision == selection.revision }

    fun expirePause(paused: PlaybackState) {
        if (snapshot.value === paused && paused.phase == PlaybackPhase.Paused && !paused.playRequested) stop()
    }

    override fun stop() {
        if (released || snapshot.value.phase == PlaybackPhase.Idle) return
        snapshot.value = PlaybackState(station = snapshot.value.station, phase = PlaybackPhase.Stopping)
        discardAttempt()
        output.watchNetworkChanges(false)
        selected = null
        snapshot.value = PlaybackState()
    }

    fun release() {
        if (released) return
        released = true
        discardAttempt()
        output.watchNetworkChanges(false)
        selected = null
        output.release()
        snapshot.value = PlaybackState(phase = PlaybackPhase.Error, failure = PlaybackFailure(Kind.Released))
    }

    fun opened(generation: Long, transport: StreamTransport) {
        val attempt = attempt(generation) ?: return
        attempt.opened = true
        snapshot.value = snapshot.value.copy(transport = transport)
        if (!attempt.advancing && snapshot.value.suppression == null) phase(PlaybackPhase.Buffering)
    }

    fun buffering(generation: Long) {
        val attempt = attempt(generation) ?: return
        endStableRun(attempt)
        if (snapshot.value.suppression == null) {
            phase(if (attempt.opened || attempt.advancing) PlaybackPhase.Buffering else PlaybackPhase.Connecting)
        }
    }

    fun playingChanged(generation: Long, playing: Boolean) {
        val attempt = attempt(generation) ?: return
        attempt.isPlaying = playing
        if (playing) publishPlaying(attempt) else buffering(generation)
    }

    fun advancing(generation: Long) {
        val attempt = attempt(generation) ?: return
        attempt.advancing = true
        publishPlaying(attempt)
    }

    fun metadata(generation: Long, metadata: PlaybackMetadata?) {
        if (attempt(generation) == null) return
        val display = metadata?.takeUnless { selected?.containsSourceAddress(it.title) == true }
        if (snapshot.value.metadata != display) snapshot.value = snapshot.value.copy(metadata = display)
    }

    fun audioFormat(generation: Long, codec: DecoderCodec?, bitrate: Int?) {
        updateStreamInfo(generation) { it.copy(decoderCodec = codec, decoderBitrateKbps = bitrate) }
    }

    fun icyHeaders(generation: Long, name: String?, genre: String?, bitrate: Int?) {
        updateStreamInfo(generation) {
            it.copy(
                icyName = name?.takeUnless { value -> selected?.containsSourceAddress(value) == true },
                icyGenre = genre?.takeUnless { value -> selected?.containsSourceAddress(value) == true },
                icyBitrateKbps = bitrate,
            )
        }
    }

    private inline fun updateStreamInfo(generation: Long, update: (PlaybackStreamInfo) -> PlaybackStreamInfo) {
        if (attempt(generation) == null) return
        val empty = PlaybackStreamInfo()
        val info = update(snapshot.value.streamInfo ?: empty).takeUnless { it == empty }
        if (snapshot.value.streamInfo != info) snapshot.value = snapshot.value.copy(streamInfo = info)
    }

    fun suppressed(generation: Long, reason: PlaybackSuppression?) {
        val attempt = attempt(generation) ?: return
        snapshot.value = snapshot.value.copy(suppression = reason)
        if (reason == null) {
            attempt.focusTimeout?.cancel()
            attempt.focusTimeout = null
            buffering(generation)
            publishPlaying(attempt)
        } else {
            endStableRun(attempt)
            phase(PlaybackPhase.Paused)
            if (attempt.focusTimeout == null) {
                attempt.focusTimeout = schedule(policy.transientFocusMillis) {
                    if (attempt(generation) === attempt && snapshot.value.suppression != null) pause()
                }
            }
        }
    }

    fun interrupted(generation: Long) {
        if (attempt(generation) != null) pause()
    }

    fun networkChanged() {
        // An existing reconnect will use the new default network and a new connection pool.
        val attempt = active ?: return
        if (snapshot.value.suppression != null) pause()
        else failed(attempt.generation, PlaybackFailure(Kind.ConnectionFailure))
    }

    fun failed(generation: Long, failure: PlaybackFailure) {
        if (attempt(generation) == null) return
        discardAttempt()
        val retryDelay = retryDelay(failure)
        if (retryDelay == null) {
            terminal(failure)
        } else if (retries == retryDelays.size) {
            terminal(failure.copy(kind = Kind.RetryExhausted, lastFailure = failure.kind))
        } else {
            val delay = maxOf(retryDelays[retries++], retryDelay)
            val formerGeneration = sequence
            snapshot.value = snapshot.value.copy(
                phase = PlaybackPhase.Connecting, metadata = null, suppression = null, failure = failure,
                streamInfo = null,
            )
            retry = schedule(delay) {
                if (!released && sequence == formerGeneration && retry != null && snapshot.value.playRequested) {
                    retry = null
                    selected?.let(::startAttempt)
                }
            }
        }
    }

    private fun startAttempt(station: RadioStation) {
        val url = try {
            StreamUrlPolicy.parse(station.streamUrl)
        } catch (failure: StreamException) {
            terminal(failure.failure)
            return
        }
        val attempt = Attempt(++sequence)
        active = attempt
        snapshot.value = snapshot.value.copy(
            transport = if (url.isHttps) StreamTransport.Https else StreamTransport.Http,
            failure = null,
        )
        attempt.watchdog = schedule(policy.preparationMillis) {
            failed(attempt.generation, PlaybackFailure(Kind.PreparationTimeout))
        }
        output.watchNetworkChanges(true)
        output.start(attempt.generation, url)
    }

    private fun publishPlaying(attempt: Attempt) {
        if (!attempt.advancing || !attempt.isPlaying || snapshot.value.suppression != null) return
        attempt.watchdog?.cancel()
        attempt.watchdog = null
        val revision = snapshot.value.selectionRevision
        if (revision != null && revision != recordedRevision) {
            recordedRevision = revision
            selected?.let(onPlaybackStarted)
        }
        phase(PlaybackPhase.Playing)
        if (attempt.stable == null) {
            attempt.stable = schedule(policy.stableMillis) {
                if (active === attempt && snapshot.value.phase == PlaybackPhase.Playing) retries = 0
            }
        }
    }

    private fun endStableRun(attempt: Attempt) {
        attempt.stable?.cancel()
        attempt.stable = null
    }

    private fun terminal(failure: PlaybackFailure) {
        output.watchNetworkChanges(false)
        snapshot.value = snapshot.value.copy(
            phase = PlaybackPhase.Error, playRequested = false, suppression = null, metadata = null, failure = failure,
            streamInfo = null, selectionRevision = null,
        )
    }

    private fun discardAttempt() {
        retry?.cancel()
        retry = null
        val old = active
        active = null
        // Advance the epoch even when only a retry is pending. A canceled callback can be queued.
        sequence++
        old?.watchdog?.cancel()
        old?.focusTimeout?.cancel()
        old?.stable?.cancel()
        if (old != null) output.stop()
    }

    private fun attempt(generation: Long): Attempt? = active?.takeIf { it.generation == generation }

    private fun phase(value: PlaybackPhase) {
        snapshot.value = snapshot.value.copy(phase = value)
    }

    private fun retryDelay(failure: PlaybackFailure): Long? = when (failure.kind) {
        Kind.DnsFailure, Kind.ConnectionFailure, Kind.ConnectionTimeout, Kind.ReadInactivity,
        Kind.StreamEnded, Kind.PreparationTimeout -> 0
        Kind.HttpFailure -> when (failure.httpStatus) {
            500, 502, 504 -> 0
            503 -> (failure.retryAfterMillis ?: 0).takeIf { it <= retryDelays.last() }
            else -> null
        }
        else -> null
    }

    private class Attempt(val generation: Long) {
        var opened = false
        var advancing = false
        var isPlaying = false
        var watchdog: ScheduledPlaybackTask? = null
        var stable: ScheduledPlaybackTask? = null
        var focusTimeout: ScheduledPlaybackTask? = null
    }

    private companion object {
        val selectionRevisions = AtomicLong()
        val retryDelays = listOf(1_000L, 2_000L, 4_000L)
    }
}
