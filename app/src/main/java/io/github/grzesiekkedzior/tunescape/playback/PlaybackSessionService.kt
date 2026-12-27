package io.github.grzesiekkedzior.tunescape.playback

import android.app.AlarmManager
import android.os.Handler
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.media.session.MediaSessionManager
import android.os.BadParcelableException
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.Process
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures.immediateFuture
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.google.common.util.concurrent.Futures.immediateFailedFuture
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.TuneScapeApplication
import io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkVariant
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

@OptIn(markerClass = [UnstableApi::class])
internal class PlaybackSessionService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var engine: ExoPlayerPlaybackEngine
    private lateinit var adapter: SessionPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var libraryCallbacks: CarLibraryCallbacks
    private lateinit var trust: CarControllerTrust
    private lateinit var notificationActions: SessionNotificationActions
    private val browsing = MutableStateFlow<Set<MediaSession.ControllerInfo>>(emptySet())
    private var pausedTimeout: Job? = null
    private var retainedPause: PlaybackState? = null
    private lateinit var timer: SleepTimer
    private var closing = false
    private val app get() = application as TuneScapeApplication

    override fun onCreate() {
        super.onCreate()
        engine = app.createPlaybackEngine()
        engine.observeStarts(app.history::record)
        trust = CarControllerTrust(packageManager)
        timer = SleepTimer(app::elapsedMillis, ::scheduleSleep, { app.sleepDeadline.value = it }) {
            stopSelection()
            engine.stop()
        }
        app.serviceTimer = timer
        adapter = SessionPlayer(this, engine, Looper.getMainLooper(), ::stopSelection) { libraryCallbacks.cancelSelection() }
        notificationActions = SessionNotificationActions(this)
        setMediaNotificationProvider(notificationActions)
        libraryCallbacks = CarLibraryCallbacks(scope, CarStationLibrary(app), adapter,
            allowed = { !closing && isLibraryController(it) }, getString(R.string.car_selection_unavailable))
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaLibrarySession.Builder(this, adapter, SessionCallback())
            .setSessionActivity(openApp)
            .setLibraryErrorReplicationMode(MediaLibrarySession.LIBRARY_ERROR_REPLICATION_MODE_NONE)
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
                    if (isPrivateAppController(controller)) {
                        session.setSessionExtras(controller, extras)
                    }
                }
                updateLifetime(snapshot)
            }
        }
        scope.launch {
            app.favoritesRepository.state.map { it.collection.ids }.distinctUntilChanged().collect { ids ->
                libraryCallbacks.favoritesChanged(session, ids.size)
            }
        }
        scope.launch {
            browsing.map { it.isNotEmpty() }.distinctUntilChanged().collectLatest { hasBrowser ->
                adapter.publishArtwork(null, null)
                if (hasBrowser) observeLibraryArtwork()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        session.takeIf { !closing && (isAppController(controllerInfo) || trust.isVerifiedHost(controllerInfo) ||
            canControlTransport(controllerInfo) || isLegacyBrowserBinding(controllerInfo)) }

    // Media3 uses this synthetic identity while returning the legacy browser binder. Real callers
    // are independently authenticated in onConnectAsync and before every library operation.
    private fun isLegacyBrowserBinding(controller: MediaSession.ControllerInfo) =
        controller.uid == -1 && !controller.isPackageNameVerified &&
            controller.packageName == MediaSession.ControllerInfo.LEGACY_CONTROLLER_PACKAGE_NAME

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf(startId)
        } else if (notificationActions.accepts(intent)) {
            super.onStartCommand(intent, flags, startId)
        } else if (intent.action != Intent.ACTION_MEDIA_BUTTON &&
            intent.action != "androidx.media3.session.CUSTOM_NOTIFICATION_ACTION") {
            // Media3 also starts its service without a media command to retain active playback.
            super.onStartCommand(Intent(), flags, startId)
            if (!engine.state.value.playRequested) stopSelf(startId)
        } else if (!engine.state.value.playRequested) {
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    // Handler uses uptime. The non-waking alarm also checks elapsed time after suspend.
    private fun scheduleSleep(delayMillis: Long, checkDeadline: () -> Unit): ScheduledPlaybackTask {
        val handler = Handler(Looper.getMainLooper())
        val alarms = getSystemService(AlarmManager::class.java)
        val callback = Runnable(checkDeadline)
        val alarm = AlarmManager.OnAlarmListener { callback.run() }
        handler.postDelayed(callback, delayMillis)
        alarms.set(AlarmManager.ELAPSED_REALTIME, app.elapsedMillis() + delayMillis, "SleepTimer", alarm, handler)
        return ScheduledPlaybackTask {
            handler.removeCallbacks(callback)
            alarms.cancel(alarm)
        }
    }

    private fun stopSelection() {
        app.playbackStopRevision++
        timer.cancel()
        libraryCallbacks.cancelSelection()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!engine.state.value.playRequested) {
            engine.stop()
            stopSelf()
        }
    }

    override fun onDestroy() {
        closing = true
        app.serviceTimer = null
        timer.cancel()
        app.hasRetainedPlaybackSession = false
        scope.cancel()
        libraryCallbacks.cancelSelection()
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

    private fun isLibraryController(controller: MediaSession.ControllerInfo): Boolean =
        trust.isVerifiedHost(controller) || isAppController(controller) && !session.isMediaNotificationController(controller) &&
            (controller.controllerVersion == MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION ||
                controller.connectionHints.getBoolean(IN_APP_BROWSER_HINT, false))

    private fun isPrivateAppController(controller: MediaSession.ControllerInfo): Boolean =
        isAppController(controller) && !session.isMediaNotificationController(controller) && !isLibraryController(controller)

    private fun canControlTransport(controller: MediaSession.ControllerInfo): Boolean =
        controller.uid == Process.SYSTEM_UID || controller.isTrusted && controller.uid >= 0 &&
            packageManager.getPackagesForUid(controller.uid)?.contains(controller.packageName) == true ||
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasPlatformMediaTrust(controller)

    @RequiresApi(Build.VERSION_CODES.P)
    private fun hasPlatformMediaTrust(controller: MediaSession.ControllerInfo): Boolean {
        val uid = controller.uid
        if (uid < 0 || packageManager.getPackagesForUid(uid)?.contains(controller.packageName) != true) return false
        val caller = MediaSessionManager.RemoteUserInfo(controller.packageName, -1, uid)
        return getSystemService(MediaSessionManager::class.java).isTrustedForMediaControl(caller)
    }

    private suspend fun observeLibraryArtwork() {
        val store = app.stationArtwork ?: return
        // Settings restoration owns artwork admission, including cold connections from a car.
        app.settingsRepository
        combine(engine.state.map { it.station }.distinctUntilChanged(), store.state.map {
            Triple(it.enabled, it.generation, it.clearing)
        }.distinctUntilChanged()) { station, settings -> station to settings }.collectLatest { (station, settings) ->
            adapter.publishArtwork(null, null)
            if (station != null && settings.first && !settings.third) {
                val bitmap = store.load(station.faviconUrl, ArtworkVariant.Large, settings.second)
                val bytes = bitmap?.let { withContext(Dispatchers.Default) { encodeCarArtwork(it) } }
                if (engine.state.value.station?.id == station.id && store.state.value.generation == settings.second) {
                    adapter.publishArtwork(station.id, bytes)
                }
            }
        }
    }

    private fun encodeCarArtwork(bitmap: Bitmap): ByteArray? {
        val ratio = minOf(1f, 128f / maxOf(bitmap.width, bitmap.height))
        val scaled = Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1), true)
        return try {
            ByteArrayOutputStream().use { output ->
                if (scaled.compress(Bitmap.CompressFormat.PNG, 100, output) && output.size() <= 48 * 1024) output.toByteArray()
                else null
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private inner class SessionCallback : MediaLibrarySession.Callback {
        override fun onConnectAsync(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.ConnectionResult> {
            val host = isLibraryController(controller)
            if (closing || !isAppController(controller) && !canControlTransport(controller) && !host) {
                return immediateFuture(MediaSession.ConnectionResult.reject())
            }
            val appCommands = isPrivateAppController(controller)
            val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                // The platform has one published action mask. Advertise play-from-ID/search
                // there, and enforce the actual caller's privileges in the callbacks below.
                .setAvailablePlayerCommands(if (host || session.isMediaNotificationController(controller))
                    SessionPlayer.HOST_COMMANDS else SessionPlayer.SESSION_COMMANDS)
                .setAvailableSessionCommands(when {
                    host -> LIBRARY_COMMANDS
                    appCommands -> APP_COMMANDS
                    else -> SessionCommands.EMPTY
                })
            if (appCommands) result.setSessionExtras(PlaybackSessionProtocol.encodeState(engine.state.value))
            return immediateFuture(result.build())
        }

        override fun onPlayerCommandRequest(session: MediaSession, controller: MediaSession.ControllerInfo, playerCommand: Int): Int {
            if (closing) return SessionError.ERROR_PERMISSION_DENIED
            if (playerCommand in listOf(Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_PREPARE) &&
                !isLibraryController(controller)) return SessionError.ERROR_PERMISSION_DENIED
            return SessionResult.RESULT_SUCCESS
        }

        override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
            if (isLibraryController(controller)) browsing.value = browsing.value + controller
        }

        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
            libraryCallbacks.disconnected(controller)
            browsing.value = browsing.value - controller
        }

        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
                                      params: LibraryParams?) = libraryCallbacks.root(browser)

        override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
                                   parentId: String, page: Int, pageSize: Int, params: LibraryParams?) =
            libraryCallbacks.children(browser, parentId, page, pageSize)

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String) =
            libraryCallbacks.item(browser, mediaId)

        override fun onSubscribe(session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
                                 parentId: String, params: LibraryParams?) = libraryCallbacks.subscribe(browser, parentId)

        override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
                              query: String, params: LibraryParams?) = libraryCallbacks.search(session, browser, query)

        override fun onGetSearchResult(session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
                                      query: String, page: Int, pageSize: Int, params: LibraryParams?) =
            libraryCallbacks.searchResult(browser, query, page, pageSize)

        override fun onSetMediaItems(session: MediaSession, controller: MediaSession.ControllerInfo,
                                     mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) =
            libraryCallbacks.setItems(session, controller, mediaItems, startIndex, startPositionMs)

        override fun onAddMediaItems(session: MediaSession, controller: MediaSession.ControllerInfo,
                                     mediaItems: List<MediaItem>): ListenableFuture<List<MediaItem>> =
            immediateFailedFuture(SecurityException("The radio session has one selection"))

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (closing || !isPrivateAppController(controller)
            ) return immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))

            if (customCommand == PlaybackSessionProtocol.stopSelection) {
                if (!args.isEmpty) return immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
                stopSelection()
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
            libraryCallbacks.cancelSelection()
            engine.play(station)
            return immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            // Media3's legacy key path reaches this callback without going through onConnectAsync.
            return closing || !isAppController(controllerInfo) && !canControlTransport(controllerInfo) &&
                !trust.isVerifiedHost(controllerInfo)
        }
    }

    companion object {
        // Same-process library clients use explicit read-only browser capabilities instead of private phone commands.
        const val IN_APP_BROWSER_HINT = "io.github.grzesiekkedzior.tunescape.IN_APP_BROWSER"
        const val PAUSED_SESSION_TIMEOUT_MS = 60_000L
        val APP_COMMANDS: SessionCommands = SessionCommands.Builder()
            .add(PlaybackSessionProtocol.selectStation)
            .add(PlaybackSessionProtocol.stopSelection)
            .add(PlaybackSessionProtocol.saveFavorite)
            .build()
        private val LIBRARY_COMMANDS = SessionCommands.Builder()
            .add(SessionCommand.COMMAND_CODE_LIBRARY_GET_LIBRARY_ROOT)
            .add(SessionCommand.COMMAND_CODE_LIBRARY_GET_CHILDREN)
            .add(SessionCommand.COMMAND_CODE_LIBRARY_GET_ITEM)
            .add(SessionCommand.COMMAND_CODE_LIBRARY_SUBSCRIBE)
            .add(SessionCommand.COMMAND_CODE_LIBRARY_UNSUBSCRIBE)
            .add(SessionCommand.COMMAND_CODE_LIBRARY_SEARCH)
            .add(SessionCommand.COMMAND_CODE_LIBRARY_GET_SEARCH_RESULT)
            .build()
    }
}
