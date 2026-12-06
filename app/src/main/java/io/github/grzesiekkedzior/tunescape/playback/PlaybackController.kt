package io.github.grzesiekkedzior.tunescape.playback

import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlinx.coroutines.flow.StateFlow

/** Commands target the playback owner and state contains its latest snapshot. */
interface PlaybackController {
    val state: StateFlow<PlaybackState>

    fun play(station: RadioStation)
    fun pause()
    fun resume()
    fun stop()
}
