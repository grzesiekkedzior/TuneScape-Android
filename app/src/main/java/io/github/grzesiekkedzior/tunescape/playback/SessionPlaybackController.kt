package io.github.grzesiekkedzior.tunescape.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** An on-demand main-thread connection for a UI owner. The service survives UI recreation. */
@MainThread
class SessionPlaybackController(context: Context, private val lifecycle: Lifecycle) : PlaybackController, AutoCloseable {
    enum class Connection { Connecting, Connected, Failed, Disconnected, Closed }

    private val appContext = context.applicationContext
    private val snapshot = MutableStateFlow(PlaybackState())
    private val connectionStatus = MutableStateFlow(Connection.Connecting)
    /** The last observed service snapshot. Its initial value and disconnected values are non-authoritative. */
    override val state = snapshot.asStateFlow()
    val connection = connectionStatus.asStateFlow()
    private var controller: MediaController? = null
    private val observer = object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = close()
    }

    init {
        requireMainThread()
        require(lifecycle.currentState != Lifecycle.State.DESTROYED)
    }

    private val future = MediaController.Builder(
        appContext, SessionToken(appContext, ComponentName(appContext, PlaybackSessionService::class.java)),
    ).setListener(object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            if (this@SessionPlaybackController.controller === controller) {
                PlaybackSessionProtocol.decodeState(extras)?.let { snapshot.value = it }
            }
        }

        override fun onDisconnected(controller: MediaController) {
            if (this@SessionPlaybackController.controller === controller) {
                this@SessionPlaybackController.controller = null
                connectionStatus.value = Connection.Disconnected
            }
        }
    }).buildAsync()

    init {
        lifecycle.addObserver(observer)
        Futures.addCallback(future, object : FutureCallback<MediaController> {
            override fun onSuccess(connected: MediaController) {
                if (connectionStatus.value == Connection.Closed) return
                if (!connected.isConnected) {
                    connectionStatus.value = Connection.Failed
                    return
                }
                controller = connected
                PlaybackSessionProtocol.decodeState(connected.sessionExtras)?.let { snapshot.value = it }
                connectionStatus.value = Connection.Connected
            }

            override fun onFailure(cause: Throwable) {
                if (connectionStatus.value != Connection.Closed) connectionStatus.value = Connection.Failed
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    override fun play(station: RadioStation) {
        requireMainThread()
        controller?.sendCustomCommand(PlaybackSessionProtocol.selectStation, PlaybackSessionProtocol.encodeSelection(station))
    }

    override fun pause() {
        requireMainThread()
        controller?.pause()
    }

    override fun resume() {
        requireMainThread()
        controller?.play()
    }

    override fun stop() {
        requireMainThread()
        controller?.stop()
    }

    override fun close() {
        requireMainThread()
        if (connectionStatus.value == Connection.Closed) return
        connectionStatus.value = Connection.Closed
        controller = null
        lifecycle.removeObserver(observer)
        MediaController.releaseFuture(future)
    }

    private fun requireMainThread() = check(Looper.myLooper() == Looper.getMainLooper()) {
        "The session controller must be used on the main looper."
    }
}
