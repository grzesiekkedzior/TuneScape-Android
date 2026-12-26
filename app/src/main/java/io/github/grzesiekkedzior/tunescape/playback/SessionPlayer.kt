package io.github.grzesiekkedzior.tunescape.playback

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures.immediateFailedFuture
import com.google.common.util.concurrent.Futures.immediateVoidFuture
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.model.RadioStation

/** Exposes the owner's transport commands and a display-only item to Media3. */
@OptIn(markerClass = [UnstableApi::class])
internal class SessionPlayer(
    private val context: Context,
    private val owner: ExoPlayerPlaybackEngine,
    looper: Looper,
    private val stopRequested: () -> Unit,
    private val transportRequested: () -> Unit,
) : SimpleBasePlayer(looper) {
    private var resolvedSelection: Pair<MediaItem, RadioStation>? = null
    private var artwork: Pair<String, ByteArray>? = null

    fun stageSelection(station: RadioStation): MediaItem = carMediaItem(context, station.playbackIdentity()).also {
        resolvedSelection = it to station
    }

    fun discardSelection() { resolvedSelection = null }

    fun publishArtwork(stationId: String?, bytes: ByteArray?) {
        artwork = if (stationId != null && bytes != null) stationId to bytes else null
        invalidateState()
    }

    override fun getState(): State {
        val snapshot = owner.state.value
        val station = snapshot.station?.takeIf {
            snapshot.phase in setOf(PlaybackPhase.Connecting, PlaybackPhase.Buffering, PlaybackPhase.Playing, PlaybackPhase.Paused)
        }
        val builder = State.Builder().setAvailableCommands(HOST_COMMANDS)
        if (station == null) {
            if (snapshot.phase == PlaybackPhase.Error && snapshot.failure?.kind != PlaybackFailure.Kind.Released) {
                builder.setPlayerError(PlaybackException(context.getString(R.string.car_playback_error), null,
                    PlaybackException.ERROR_CODE_UNSPECIFIED))
            }
            return builder.build()
        }

        val liveTitle = snapshot.metadata?.title.takeIf { snapshot.phase == PlaybackPhase.Playing }
        val item = carMediaItem(context, station, liveTitle, artwork?.takeIf { it.first == station.id }?.second)
        val buffering = snapshot.phase == PlaybackPhase.Connecting || snapshot.phase == PlaybackPhase.Buffering
        return builder
            .setPlaylist(listOf(MediaItemData.Builder(item.mediaId).setMediaItem(item)
                .setIsSeekable(false).setIsDynamic(true).setDurationUs(C.TIME_UNSET).build()))
            .setPlaybackState(if (buffering) Player.STATE_BUFFERING else Player.STATE_READY)
            .setPlayWhenReady(snapshot.playRequested, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackSuppressionReason(when (snapshot.suppression) {
                null -> Player.PLAYBACK_SUPPRESSION_REASON_NONE
                PlaybackSuppression.AudioFocus -> Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS
                PlaybackSuppression.OutputRoute -> Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_OUTPUT
            })
            .build()
    }

    fun publishState() = invalidateState()

    override fun handleSetMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long): ListenableFuture<*> {
        val selection = resolvedSelection
        resolvedSelection = null
        // Only the callback's resolved, in-process item can advance to the owner.
        if (selection == null || mediaItems.singleOrNull() !== selection.first) {
            return immediateFailedFuture<Unit>(IllegalArgumentException("Unresolved station"))
        }
        transportRequested()
        val applied = SettableFuture.create<Unit>()
        owner.selectFromLibrary(selection.second) { applied.set(Unit) }
        return applied
    }

    override fun handlePrepare(): ListenableFuture<*> = immediateVoidFuture()

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        transportRequested()
        if (playWhenReady) owner.resume() else owner.pause()
        return immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        transportRequested()
        stopRequested()
        owner.stop()
        return immediateVoidFuture()
    }

    companion object {
        private val READ_COMMANDS = Player.Commands.Builder().addAll(
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
            Player.COMMAND_GET_METADATA,
        ).build()

        val SESSION_COMMANDS: Player.Commands = READ_COMMANDS.buildUpon()
            .addAll(Player.COMMAND_PLAY_PAUSE, Player.COMMAND_STOP).build()

        val HOST_COMMANDS: Player.Commands = SESSION_COMMANDS.buildUpon()
            .addAll(Player.COMMAND_GET_TIMELINE, Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_PREPARE).build()
    }
}
