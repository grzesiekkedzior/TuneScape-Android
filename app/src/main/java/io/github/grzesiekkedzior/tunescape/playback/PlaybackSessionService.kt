package io.github.grzesiekkedzior.tunescape.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.session.MediaSessionManager
import android.os.BadParcelableException
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.Process
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures.immediateFuture
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.TuneScapeApplication
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

@OptIn(markerClass = [UnstableApi::class])
internal class PlaybackSessionService : MediaSessionService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var engine: ExoPlayerPlaybackEngine
    private lateinit var adapter: SessionPlayer
    private lateinit var session: MediaSession
    private var pausedTimeout: Job? = null
    private var retainedPause: PlaybackState? = null
    private var closing = false
    private val app get() = application as TuneScapeApplication

    override fun onCreate() {
        super.onCreate()
        engine = app.createPlaybackEngine()
        adapter = SessionPlayer(engine, Looper.getMainLooper())
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, adapter)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()
        setShowNotificationForIdlePlayer(SHOW_NOTIFICATION_FOR_IDLE_PLAYER_NEVER)
        setForegroundServiceTimeoutMs(0)
        setListener(object : Listener {
            override fun onForegroundServiceStartNotAllowedException() = engine.stop()
        })
        scope.launch {
            engine.state.collect { snapshot ->
                app.hasRetainedPlaybackSession = snapshot.station != null &&
                    (snapshot.playRequested || snapshot.phase == PlaybackPhase.Paused)
                adapter.publishState()
                val extras = PlaybackSessionProtocol.encodeState(snapshot)
                for (controller in session.connectedControllers) {
                    if (isAppController(controller) && !session.isMediaNotificationController(controller)) {
                        session.setSessionExtras(controller, extras)
                    }
                }
                updateLifetime(snapshot)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        session.takeIf { isAppController(controllerInfo) || canControlTransport(controllerInfo) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) stopSelf(startId) else super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!engine.state.value.playRequested) {
            engine.stop()
            stopSelf()
        }
    }

    override fun onDestroy() {
        closing = true
        app.hasRetainedPlaybackSession = false
        scope.cancel()
        // Media3 unregisters released sessions, including bindings canceled before registration.
        session.release()
        adapter.release()
        engine.releaseImmediately()
        super.onDestroy()
    }

    private fun updateLifetime(snapshot: PlaybackState) {
        if (snapshot.phase == PlaybackPhase.Paused && !snapshot.playRequested) {
            if (retainedPause !== snapshot) {
                pausedTimeout?.cancel()
                retainedPause = snapshot
                pausedTimeout = scope.launch {
                    delay(PAUSED_SESSION_TIMEOUT_MS)
                    engine.expirePause(snapshot)
                }
            }
        } else {
            pausedTimeout?.cancel()
            pausedTimeout = null
            retainedPause = null
            if (snapshot.phase == PlaybackPhase.Idle || snapshot.phase == PlaybackPhase.Error) stopSelf()
        }
    }

    private fun isAppController(controller: MediaSession.ControllerInfo): Boolean =
        controller.uid == Process.myUid() && controller.isPackageNameVerified && controller.packageName == packageName

    private fun canControlTransport(controller: MediaSession.ControllerInfo): Boolean =
        controller.uid == Process.SYSTEM_UID || controller.isTrusted ||
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasPlatformMediaTrust(controller)

    @RequiresApi(Build.VERSION_CODES.P)
    private fun hasPlatformMediaTrust(controller: MediaSession.ControllerInfo): Boolean {
        val uid = controller.uid
        if (uid < 0 || packageManager.getPackagesForUid(uid)?.contains(controller.packageName) != true) return false
        val caller = MediaSessionManager.RemoteUserInfo(controller.packageName, -1, uid)
        return getSystemService(MediaSessionManager::class.java).isTrustedForMediaControl(caller)
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnectAsync(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.ConnectionResult> {
            if (closing || !isAppController(controller) && !canControlTransport(controller)) {
                return immediateFuture(MediaSession.ConnectionResult.reject())
            }
            val appCommands = isAppController(controller) && !session.isMediaNotificationController(controller)
            val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                .setAvailablePlayerCommands(SessionPlayer.SESSION_COMMANDS)
                .setAvailableSessionCommands(if (appCommands) APP_COMMANDS else SessionCommands.EMPTY)
            if (appCommands) result.setSessionExtras(PlaybackSessionProtocol.encodeState(engine.state.value))
            return immediateFuture(result.build())
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (closing || !isAppController(controller) || session.isMediaNotificationController(controller)
            ) return immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))

            if (customCommand == PlaybackSessionProtocol.stopSelection) {
                if (!args.isEmpty) return immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
                val applied = SettableFuture.create<SessionResult>()
                // Idle controllers may lack COMMAND_STOP while an authorized selection is queued.
                engine.stopAndConfirm { applied.set(SessionResult(SessionResult.RESULT_SUCCESS)) }
                return applied
            }
            if (customCommand == PlaybackSessionProtocol.saveFavorite) {
                val selection = try {
                    PlaybackSessionProtocol.decodeFavoriteSelection(args)
                } catch (_: BadParcelableException) {
                    null
                } ?: return immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
                val saved = SettableFuture.create<SessionResult>()
                val save = scope.launch {
                    val station = suspendCancellableCoroutine<RadioStation?> { continuation ->
                        engine.captureFavorite(selection) {
                            continuation.resume(it.takeIf { !closing && controller in session.connectedControllers })
                        }
                    }
                    val result = station?.let { app.favoritesRepository.add(it) } ?: FavoriteResult.StaleSelection
                    saved.set(PlaybackSessionProtocol.encodeFavoriteResult(result))
                }
                save.invokeOnCompletion { failure ->
                    if (failure != null) saved.set(PlaybackSessionProtocol.encodeFavoriteResult(FavoriteResult.Unavailable))
                }
                return saved
            }
            if (customCommand != PlaybackSessionProtocol.selectStation) {
                return immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
            }
            val station = try {
                PlaybackSessionProtocol.decodeSelection(args)
            } catch (_: BadParcelableException) {
                null
            }
            if (station == null) return immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
            engine.play(station)
            return immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            // Media3's legacy key path reaches this callback without going through onConnectAsync.
            return closing || !isAppController(controllerInfo) && !canControlTransport(controllerInfo)
        }
    }

    private companion object {
        const val PAUSED_SESSION_TIMEOUT_MS = 60_000L
        val APP_COMMANDS: SessionCommands = SessionCommands.Builder()
            .add(PlaybackSessionProtocol.selectStation)
            .add(PlaybackSessionProtocol.stopSelection)
            .add(PlaybackSessionProtocol.saveFavorite)
            .build()
    }
}
