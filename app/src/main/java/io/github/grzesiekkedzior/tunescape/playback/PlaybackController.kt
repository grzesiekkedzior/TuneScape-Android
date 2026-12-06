package io.github.grzesiekkedzior.tunescape.playback

import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlinx.coroutines.flow.StateFlow

/** The foreground owner serializes commands on its application thread. */
interface PlaybackController {
    val state: StateFlow<PlaybackState>

    fun play(station: RadioStation)
    fun pause()
    fun resume()
    fun stop()
}
