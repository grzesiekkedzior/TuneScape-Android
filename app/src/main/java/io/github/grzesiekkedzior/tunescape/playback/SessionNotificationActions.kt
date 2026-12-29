package io.github.grzesiekkedzior.tunescape.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.PlaybackPendingIntentBuilder
import com.google.common.collect.ImmutableList
import java.util.UUID

/** Preserve Media3's notification presentation while authenticating service-start actions. */
@OptIn(markerClass = [UnstableApi::class])
internal class SessionNotificationActions(private val context: Context) : MediaNotification.Provider {
    private val delegate = DefaultMediaNotificationProvider(context)
    private val capability = UUID.randomUUID().toString()

    fun accepts(intent: Intent): Boolean = intent.action == Intent.ACTION_MEDIA_BUTTON && try {
        intent.getStringExtra(CAPABILITY) == capability
    } catch (_: RuntimeException) {
        false
    }

    override fun createNotification(session: MediaSession, buttons: ImmutableList<CommandButton>,
                                    actionFactory: MediaNotification.ActionFactory,
                                    onNotificationChangedCallback: MediaNotification.Provider.Callback): MediaNotification =
        delegate.createNotification(session, buttons, object : MediaNotification.ActionFactory by actionFactory {
            override fun createMediaAction(mediaSession: MediaSession, icon: IconCompat, title: CharSequence, command: Int):
                NotificationCompat.Action = NotificationCompat.Action(icon, title, createMediaActionPendingIntent(mediaSession, command))

            override fun createMediaActionPendingIntent(mediaSession: MediaSession, command: Int): PendingIntent =
                pending(mediaSession, command, false)

            override fun createNotificationDismissalIntent(mediaSession: MediaSession): PendingIntent =
                pending(mediaSession, Player.COMMAND_STOP, true)
        }, onNotificationChangedCallback)

    private fun pending(session: MediaSession, command: Int, dismissal: Boolean): PendingIntent =
        PlaybackPendingIntentBuilder(context, command, PlaybackSessionService::class.java)
            .setSessionId(session.id)
            .setStartAsForegroundService(!dismissal && !session.player.playWhenReady)
            .setExtras(Bundle().apply {
                putString(CAPABILITY, capability)
                if (dismissal) putBoolean("androidx.media3.session.NOTIFICATION_DISMISSED_EVENT_KEY", true)
            }).build()

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle) = false

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        delegate.notificationChannelInfo

    private companion object {
        const val CAPABILITY = "io.github.grzesiekkedzior.tunescape.NOTIFICATION_ACTION_CAPABILITY"
    }
}
