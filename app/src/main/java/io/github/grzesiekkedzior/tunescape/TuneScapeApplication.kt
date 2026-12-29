package io.github.grzesiekkedzior.tunescape

import android.app.Application
import io.github.grzesiekkedzior.tunescape.data.updates.GitHubReleases
import io.github.grzesiekkedzior.tunescape.data.updates.UpdateCoordinator
import io.github.grzesiekkedzior.tunescape.data.updates.UpdateStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.SystemClock
import android.provider.Settings
import io.github.grzesiekkedzior.tunescape.playback.SleepDeadline
import io.github.grzesiekkedzior.tunescape.playback.SleepTimer
import kotlinx.coroutines.flow.MutableStateFlow
import android.content.ComponentCallbacks2
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.favorites.RecentlyPlayedRepository
import io.github.grzesiekkedzior.tunescape.data.favorites.SqliteFavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.repository.RadioBrowserStationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsRepository
import io.github.grzesiekkedzior.tunescape.data.settings.SharedPreferencesSettingsStorage
import io.github.grzesiekkedzior.tunescape.playback.ExoPlayerPlaybackEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/** Composition root for shared settings, catalog, favorites, artwork and service-owned playback. */
internal open class TuneScapeApplication : Application() {
    // Both the playback service and the Activity run on this process's main looper.
    // Invalidate phone selections still awaiting a database lookup or controller binding.
    var playbackStopRevision = 0L
    var serviceTimer: SleepTimer? = null
    val sleepDeadline = MutableStateFlow<SleepDeadline?>(null)
    open fun elapsedMillis(): Long = SystemClock.elapsedRealtime()

    var hasRetainedPlaybackSession = false

    private val artwork = lazy { StationArtworkStore(cache = { cacheDir }, initiallyEnabled = false) }
    open val stationArtwork: StationArtworkStore? get() = artwork.value

    open val stationRepository: StationRepository by lazy {
        RadioBrowserStationRepository(BuildConfig.VERSION_NAME)
    }

    open val updates by lazy {
        val storage = UpdateStorage(this)
        val releases by lazy { GitHubReleases() }
        UpdateCoordinator(
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            storage::read, storage::commit,
            { withContext(Dispatchers.IO) { releases.latest() } },
            elapsed = SystemClock::elapsedRealtime,
            bootCount = {
                Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)
            },
        )
    }

    val history by lazy { RecentlyPlayedRepository(this) }
    open val favoritesRepository: FavoritesRepository by lazy { SqliteFavoritesRepository(this) }

    open val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(SharedPreferencesSettingsStorage(this), CoroutineScope(SupervisorJob())) {
            artwork.value.setEnabled(it)
        }
    }

    open fun createPlaybackEngine(): ExoPlayerPlaybackEngine = ExoPlayerPlaybackEngine(this)

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL && artwork.isInitialized()) {
            artwork.value.trimMemory()
        }
    }
}
