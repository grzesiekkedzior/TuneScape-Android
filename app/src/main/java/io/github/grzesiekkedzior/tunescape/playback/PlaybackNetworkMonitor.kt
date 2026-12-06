package io.github.grzesiekkedzior.tunescape.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler

/** Observe the default network during a requested foreground playback session. */
internal class PlaybackNetworkMonitor(
    context: Context,
    private val handler: Handler,
    private val changed: () -> Unit,
) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var network: Network? = null

    fun watch(enabled: Boolean) {
        if (enabled == (callback != null) || manager == null) return
        if (!enabled) {
            val old = callback
            callback = null
            network = null
            old?.let(manager::unregisterNetworkCallback)
            return
        }

        network = manager.activeNetwork
        val observer = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(current: Network) {
                handler.post {
                    if (callback === this && current != network) {
                        network = current
                        changed()
                    }
                }
            }

            override fun onLost(lost: Network) {
                handler.post {
                    if (callback === this && lost == network) {
                        network = null
                        changed()
                    }
                }
            }
        }
        manager.registerDefaultNetworkCallback(observer)
        callback = observer
    }
}
