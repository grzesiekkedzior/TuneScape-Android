package io.github.grzesiekkedzior.tunescape

import android.app.Application
import io.github.grzesiekkedzior.tunescape.data.repository.RadioBrowserStationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.playback.ExoPlayerPlaybackEngine

/** Composition root for the shared catalog and service-owned playback. */
internal open class TuneScapeApplication : Application() {
    open val stationRepository: StationRepository by lazy {
        RadioBrowserStationRepository(BuildConfig.VERSION_NAME)
    }

    open fun createPlaybackEngine(): ExoPlayerPlaybackEngine = ExoPlayerPlaybackEngine(this)
}
