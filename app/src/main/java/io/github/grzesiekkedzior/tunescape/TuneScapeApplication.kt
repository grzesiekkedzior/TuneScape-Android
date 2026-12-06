package io.github.grzesiekkedzior.tunescape

import android.app.Application
import io.github.grzesiekkedzior.tunescape.playback.ExoPlayerPlaybackEngine

/** Creates playback resources on demand for the service that owns them. */
internal open class TuneScapeApplication : Application() {
    open fun createPlaybackEngine(): ExoPlayerPlaybackEngine = ExoPlayerPlaybackEngine(this)
}
