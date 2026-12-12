package io.github.grzesiekkedzior.tunescape.playback

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures.immediateVoidFuture
import com.google.common.util.concurrent.ListenableFuture

/** Exposes the owner's transport commands and a display-only item to Media3. */
@OptIn(markerClass = [UnstableApi::class])
internal class SessionPlayer(private val owner: PlaybackController, looper: Looper) : SimpleBasePlayer(looper) {
    override fun getState(): State {
        val snapshot = owner.state.value
        val station = snapshot.station?.takeIf {
            snapshot.phase in setOf(PlaybackPhase.Connecting, PlaybackPhase.Buffering, PlaybackPhase.Playing, PlaybackPhase.Paused)
        }
        val builder = State.Builder().setAvailableCommands(
            if (station == null) READ_COMMANDS else SESSION_COMMANDS,
        )
        if (station == null) return builder.build()

        val liveTitle = snapshot.metadata?.title.takeIf { snapshot.phase == PlaybackPhase.Playing }
        val description = MediaMetadata.Builder()
            .setTitle(liveTitle ?: station.name)
            .setArtist(station.name.takeIf { liveTitle != null })
            .build()
        val item = MediaItem.Builder().setMediaId(station.id).setMediaMetadata(description).build()
        val buffering = snapshot.phase == PlaybackPhase.Connecting || snapshot.phase == PlaybackPhase.Buffering
        return builder
            .setPlaylist(listOf(MediaItemData.Builder(station.id).setMediaItem(item).build()))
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

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) owner.resume() else owner.pause()
        return immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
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
    }
}
