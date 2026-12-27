package io.github.grzesiekkedzior.tunescape.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.metadata.icy.IcyHeaders
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.AudioHlsExtractors
import io.github.grzesiekkedzior.tunescape.playback.stream.GuardedHlsDataSources
import io.github.grzesiekkedzior.tunescape.playback.stream.GuardedHlsPlaylists
import io.github.grzesiekkedzior.tunescape.playback.stream.HlsAdmission
import io.github.grzesiekkedzior.tunescape.playback.stream.PlaybackSourceResolver
import io.github.grzesiekkedzior.tunescape.playback.stream.ResolvedStream
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamCalls
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamHttpClient
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import java.io.IOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.FutureTask
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import okhttp3.HttpUrl

/** The playback owner constructs, commands and releases this engine on the main looper. */
@OptIn(markerClass = [UnstableApi::class])
internal class ExoPlayerPlaybackEngine(
    context: Context,
    policy: StreamNetworkPolicy = StreamNetworkPolicy(),
    private val network: StreamHttpClient = StreamHttpClient(policy),
) : PlaybackController {
    private val handler = Handler(requireMainThread())
    private var calls: StreamCalls? = null
    private val sourceWorker = ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, ArrayBlockingQueue(1)) { work ->
        Thread(work, "TuneScape source resolver").apply { isDaemon = true }
    }
    private var opening: FutureTask<Unit>? = null
    private data class TitleUpdate(val generation: Long, val metadata: PlaybackMetadata?)
    private val pendingTitle = AtomicReference<TitleUpdate?>()

    private val operations: PlaybackOperations = PlaybackOperations(object : PlaybackOutput {
        override fun start(generation: Long, url: HttpUrl) = startMedia(generation, url)
        override fun stop() = stopMedia()
        override fun watchNetworkChanges(enabled: Boolean) = networkMonitor.watch(enabled)
        override fun release() = releaseMedia()
    }, { delay, task ->
        val runnable = Runnable(task)
        handler.postDelayed(runnable, delay)
        ScheduledPlaybackTask { handler.removeCallbacks(runnable) }
    }, policy)

    fun observeStarts(listener: (RadioStation) -> Unit) {
        operations.onPlaybackStarted = listener
    }

    override val state = operations.state

    private val networkMonitor: PlaybackNetworkMonitor =
        PlaybackNetworkMonitor(context.applicationContext, handler) { operations.networkChanged() }
    private val events = PlaybackAnalytics()

    private val player = ExoPlayer.Builder(
        context.applicationContext,
        IcyRenderersFactory(context.applicationContext, ::postTitle),
    ).setLooper(handler.looper)
        .setMediaSourceFactory(MediaSource.Factory.UNSUPPORTED)
        .setLoadControl(DefaultLoadControl.Builder()
            // Media3 requires the minimum to cover the rebuffer start threshold.
            .setBufferDurationsMsForStreaming(1_500, 8_000, 750, 1_500)
            .setTargetBufferBytes(2 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholdsForStreaming(false)
            .build())
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .setUsePlatformDiagnostics(false)
        .setWakeMode(C.WAKE_MODE_NONE)
        .build().apply { addAnalyticsListener(events) }

    override fun play(station: RadioStation) = command { operations.play(station) }
    fun selectFromLibrary(station: RadioStation, applied: () -> Unit) = command {
        operations.selectFromLibrary(station)
        applied()
    }
    override fun pause() = command(operations::pause)
    override fun resume() = command(operations::resume)
    override fun stop() = command(operations::stop)
    fun stopAndConfirm(applied: () -> Unit) = command {
        operations.stop()
        applied()
    }
    fun captureFavorite(selection: FavoriteSelection, captured: (RadioStation?) -> Unit) = command {
        captured(operations.stationForFavorite(selection))
    }
    fun expirePause(paused: PlaybackState) = command { operations.expirePause(paused) }
    fun release() = command(operations::release)

    fun releaseImmediately() {
        requireMainThread()
        operations.release()
    }

    private fun command(action: () -> Unit) {
        requireMainThread()
        handler.post(action)
    }

    private fun postTitle(generation: Long, metadata: PlaybackMetadata?) {
        // Keep only the latest title if the application looper has not drained the previous one.
        if (pendingTitle.getAndSet(TitleUpdate(generation, metadata)) == null) {
            handler.post {
                pendingTitle.getAndSet(null)?.let { operations.metadata(it.generation, it.metadata) }
            }
        }
    }

    // In-process callers on the application looper can register standard Media3 diagnostics.
    internal fun addDiagnostics(listener: AnalyticsListener, muted: Boolean = false) {
        requireMainThread()
        if (muted) player.volume = 0f
        player.addAnalyticsListener(listener)
    }

    private fun startMedia(generation: Long, url: HttpUrl) {
        val owned = network.openAttempt { transport -> handler.post { operations.opened(generation, transport) } }
        calls = owned
        val task = FutureTask<Unit> {
            try {
                val resolved = PlaybackSourceResolver(owned).resolve(url)
                handler.post {
                    if (calls === owned) prepareMedia(generation, owned, resolved)
                }
            } catch (failure: IOException) {
                val typed = classifyPlaybackFailure(failure)
                handler.post { operations.failed(generation, typed) }
            }
        }
        opening = task
        try {
            sourceWorker.execute(task)
        } catch (_: RejectedExecutionException) {
            handler.post { operations.failed(generation, PlaybackFailure(Kind.ConnectionFailure)) }
        }
    }

    private fun prepareMedia(generation: Long, owned: StreamCalls, resolved: ResolvedStream) {
        opening = null
        val errors = object : DefaultLoadErrorHandlingPolicy(0) {
            override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val failure = classifyPlaybackFailure(info.exception)
                handler.post { operations.failed(generation, failure) }
                return C.TIME_UNSET
            }
            override fun getFallbackSelectionFor(
                fallbackOptions: LoadErrorHandlingPolicy.FallbackOptions,
                loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo,
            ): LoadErrorHandlingPolicy.FallbackSelection? = null
        }
        val factory = when (resolved) {
            is ResolvedStream.Progressive -> ProgressiveMediaSource.Factory(resolved.factory, ProgressiveStreamExtractors)
            is ResolvedStream.Hls -> {
                val admission = HlsAdmission(resolved.url)
                HlsMediaSource.Factory(GuardedHlsDataSources(owned, admission, resolved.url, resolved.manifest))
                    .setPlaylistParserFactory(GuardedHlsPlaylists(admission))
                    .setExtractorFactory(AudioHlsExtractors())
                    .setAllowChunklessPreparation(false)
                    .setDrmSessionManagerProvider { DrmSessionManager.DRM_UNSUPPORTED }
            }
        }
        val item = MediaItem.Builder().setMediaId(generation.toString()).setUri(resolved.url.toString()).build()
        val source = factory.setLoadErrorHandlingPolicy(errors).createMediaSource(item)
        player.setMediaSource(source)
        player.prepare()
        player.play()
    }

    private fun stopMedia() {
        calls?.close()
        calls = null
        opening?.let { task ->
            task.cancel(false)
            sourceWorker.remove(task)
        }
        opening = null
        player.stop()
        player.clearMediaItems()
    }

    private fun releaseMedia() {
        player.removeAnalyticsListener(events)
        player.release()
        pendingTitle.set(null)
        sourceWorker.shutdownNow()
        network.close()
        handler.removeCallbacksAndMessages(null)
    }

    private inner class PlaybackAnalytics : AnalyticsListener {
        override fun onAudioInputFormatChanged(
            time: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            if (time.mediaPeriodId == null) return
            val generation = time.generation() ?: return
            val codec = when (format.sampleMimeType) {
                MimeTypes.AUDIO_MPEG -> DecoderCodec.Mp3
                MimeTypes.AUDIO_AAC -> DecoderCodec.Aac
                MimeTypes.AUDIO_VORBIS -> DecoderCodec.Vorbis
                MimeTypes.AUDIO_OPUS -> DecoderCodec.Opus
                MimeTypes.AUDIO_FLAC -> DecoderCodec.Flac
                else -> null
            }
            val bitrate = format.averageBitrate.takeUnless { it == format.icyHeaders()?.bitrate }
            operations.audioFormat(generation, codec, bitrate?.toKbps())
        }

        override fun onTracksChanged(time: AnalyticsListener.EventTime, tracks: Tracks) {
            if (time.mediaPeriodId == null) return
            val generation = time.generation() ?: return
            val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
            if (audioGroups.isNotEmpty() && audioGroups.none { it.isSupported }) {
                handler.post { operations.failed(generation, PlaybackFailure(Kind.DecoderFailure)) }
                return
            }
            // ProgressiveMediaPeriod enriches the track description with ICY response headers.
            val icy = audioGroups.firstNotNullOfOrNull { group ->
                if (!group.isSelected) null else {
                    (0 until group.length).firstNotNullOfOrNull { index ->
                        if (group.isTrackSelected(index)) group.getTrackFormat(index).icyHeaders() else null
                    }
                }
            }
            operations.icyHeaders(generation, icy?.name?.let(::sanitizeIcyTitle), icy?.genre?.let(::sanitizeIcyTitle),
                icy?.bitrate?.toKbps())
        }

        private fun Format.icyHeaders(): IcyHeaders? {
            val entries = metadata ?: return null
            return (0 until entries.length()).firstNotNullOfOrNull { entries.get(it) as? IcyHeaders }
        }

        private fun Int.toKbps(): Int? = (this / 1000).takeIf { it > 0 }

        override fun onPlaybackStateChanged(time: AnalyticsListener.EventTime, playbackState: Int) {
            val generation = time.generation() ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> handler.post { operations.buffering(generation) }
                Player.STATE_ENDED -> handler.post { operations.failed(generation, PlaybackFailure(Kind.StreamEnded)) }
            }
        }

        override fun onIsPlayingChanged(time: AnalyticsListener.EventTime, isPlaying: Boolean) {
            val generation = time.generation() ?: return
            handler.post { operations.playingChanged(generation, isPlaying) }
        }

        override fun onAudioPositionAdvancing(time: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
            if (time.mediaPeriodId == null) return
            val generation = time.generation() ?: return
            handler.post { operations.advancing(generation) }
        }

        override fun onPlaybackSuppressionReasonChanged(time: AnalyticsListener.EventTime, reason: Int) {
            val generation = time.generation() ?: return
            val suppression = when (reason) {
                Player.PLAYBACK_SUPPRESSION_REASON_NONE -> null
                Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS -> PlaybackSuppression.AudioFocus
                else -> PlaybackSuppression.OutputRoute
            }
            handler.post { operations.suppressed(generation, suppression) }
        }

        override fun onPlayWhenReadyChanged(time: AnalyticsListener.EventTime, ready: Boolean, reason: Int) {
            if (ready || reason != Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS &&
                reason != Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
            ) return
            val generation = time.generation() ?: return
            handler.post { operations.interrupted(generation) }
        }

        override fun onPlayerError(time: AnalyticsListener.EventTime, error: PlaybackException) {
            // Period-less source errors are also delivered through the attempt-owned load policy.
            if (time.mediaPeriodId == null) return
            val generation = time.generation() ?: return
            handler.post { operations.failed(generation, classifyPlaybackFailure(error)) }
        }

        private fun AnalyticsListener.EventTime.generation(): Long? {
            val period = mediaPeriodId
            val index = if (period == null) windowIndex else {
                val periodIndex = timeline.getIndexOfPeriod(period.periodUid)
                if (periodIndex < 0) return null
                timeline.getPeriod(periodIndex, Timeline.Period()).windowIndex
            }
            if (index !in 0 until timeline.windowCount) return null
            return timeline.getWindow(index, Timeline.Window()).mediaItem.mediaId.toLongOrNull()
        }
    }

    private fun requireMainThread(): Looper = Looper.getMainLooper().also {
        check(Looper.myLooper() == it) { "Playback commands require the main looper." }
    }
}
