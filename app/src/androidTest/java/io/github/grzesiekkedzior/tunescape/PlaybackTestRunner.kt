package io.github.grzesiekkedzior.tunescape

import android.app.Activity
import io.github.grzesiekkedzior.tunescape.data.updates.UpdateCoordinator
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.StrictMode
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnitRunner
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesAvailability
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesState
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsRepository
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsStorage
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.ExoPlayerPlaybackEngine
import io.github.grzesiekkedzior.tunescape.playback.generateSyntheticAacFixtures
import io.github.grzesiekkedzior.tunescape.playback.runHlsBackgroundProbe
import io.github.grzesiekkedzior.tunescape.playback.runHlsPublicCatalogProbe
import io.github.grzesiekkedzior.tunescape.playback.runHlsStressProbe
import io.github.grzesiekkedzior.tunescape.playback.runPlaybackLifecycleProbe
import io.github.grzesiekkedzior.tunescape.playback.runPlaybackStressProbe
import io.github.grzesiekkedzior.tunescape.playback.runProgressivePublicProbe
import io.github.grzesiekkedzior.tunescape.playback.runProgressiveStressProbe
import io.github.grzesiekkedzior.tunescape.ui.runStationScrollProbe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

class PlaybackTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader, className: String, context: Context): Application =
        super.newApplication(cl, PlaybackTestApplication::class.java.name, context)

    override fun onStart() {
        val mode = InstrumentationRegistry.getArguments().getString("playbackLifecycleProbe")
        if (mode == null) {
            super.onStart()
            return
        }
        // The host runs opt-in lifecycle probes separately from the JUnit regression count.
        val result = Bundle()
        try {
            when (mode) {
                "Stress" -> runPlaybackStressProbe(this)
                "ColdInitialization" -> observeColdInitialization()
                "SyntheticAac" -> generateSyntheticAacFixtures(targetContext)
                "ProgressivePublic" -> runProgressivePublicProbe(this)
                "ProgressiveStress" -> runProgressiveStressProbe()
                "HlsPublicCatalog" -> runHlsPublicCatalogProbe(this)
                "HlsStress" -> runHlsStressProbe()
                "HlsBackground" -> runHlsBackgroundProbe(this)
                "StationScroll" -> runStationScrollProbe(this)
                else -> runPlaybackLifecycleProbe(this, mode)
            }
            result.putString("playbackLifecycleProbe", "PASS")
            finish(Activity.RESULT_OK, result)
        } catch (failure: Exception) {
            result.putString("playbackLifecycleProbe", "FAIL: ${failure.javaClass.simpleName}: ${failure.message}")
            finish(Activity.RESULT_CANCELED, result)
        }
    }

    private fun observeColdInitialization() {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        val app = targetContext.applicationContext as PlaybackTestApplication
        val violations = mutableListOf<String>()
        lateinit var saved: StrictMode.ThreadPolicy
        try {
            runOnMainSync {
                saved = StrictMode.getThreadPolicy()
                StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads().detectDiskWrites().detectNetwork()
                    .penaltyListener({ it.run() }) { violation ->
                        if (violation.stackTrace.any {
                                it.className == TuneScapeApplication::class.java.name ||
                                    it.className.startsWith("${TuneScapeApplication::class.java.name}$")
                            }
                        ) {
                            val frames = violation.stackTrace.filter {
                                it.className.startsWith(app.packageName) ||
                                    it.className.startsWith("okhttp3.") ||
                                    it.className.startsWith("android.app.ContextImpl")
                            }.take(8).joinToString(",") { "${it.className}.${it.methodName}" }
                            violations += violation.javaClass.simpleName
                            Log.i("TuneScapeColdInit", "violation=${violation.javaClass.simpleName} frames=$frames")
                        }
                    }.build())
                app.productionCatalog()
                app.productionArtwork()
            }
            // StrictMode delivers the batched violations after the main-looper callback returns.
            waitForIdleSync()
        } finally {
            runOnMainSync { StrictMode.setThreadPolicy(saved) }
        }
        check(violations.isEmpty()) { "Cold app composition performed main-looper I/O: $violations" }
    }
}

internal class PlaybackTestApplication : TuneScapeApplication() {
    @Volatile var testUpdates: UpdateCoordinator? = null
    override val updates get() = testUpdates ?: super.updates
    var timerElapsed: Long? = null
    override fun elapsedMillis() = timerElapsed ?: super.elapsedMillis()

    var engineForTest: (() -> ExoPlayerPlaybackEngine)? = null
    @Volatile var stationRepositoryForTest: StationRepository? = null
    @Volatile var stationArtworkForTest: StationArtworkStore? = null
    @Volatile var favoritesRepositoryForTest: FavoritesRepository? = null
    @Volatile var settingsRepositoryForTest: SettingsRepository? = null
    private val fixtureSettings by lazy { memorySettings(CoroutineScope(SupervisorJob())) }
    override val settingsRepository: SettingsRepository
        get() = settingsRepositoryForTest ?: fixtureSettings
    override val stationArtwork: StationArtworkStore? get() = stationArtworkForTest
    override val stationRepository: StationRepository
        get() = stationRepositoryForTest ?: EmptyPopularCatalog
    override val favoritesRepository: FavoritesRepository
        get() = favoritesRepositoryForTest ?: EmptyFavorites

    fun productionCatalog(): StationRepository = super.stationRepository
    fun productionArtwork(): StationArtworkStore? = super.stationArtwork

    override fun createPlaybackEngine(): ExoPlayerPlaybackEngine =
        engineForTest?.invoke() ?: super.createPlaybackEngine()
}

internal fun memorySettings(scope: CoroutineScope) = SettingsRepository(object : SettingsStorage {
    override fun readThemeValue() = null
    override fun commitTheme(id: String) = true
    override fun readInteractionValue() = null
    override fun commitInteraction(id: String) = true
    override fun readArtworkValue() = null
    override fun commitArtwork(enabled: Boolean) = true
}, scope)

private object EmptyFavorites : FavoritesRepository {
    override val state = MutableStateFlow(FavoritesState(availability = FavoritesAvailability.Ready))
    override suspend fun load() = Unit
    override suspend fun add(station: RadioStation) = FavoriteResult.Unavailable
    override suspend fun remove(stationId: String) = FavoriteResult.Unavailable
    override suspend fun stationForPlayback(stationId: String): RadioStation? = null
}

/** Activity-based regressions have no dependency on the public catalog. */
private object EmptyPopularCatalog : FixtureStationRepository {
    override suspend fun getPopularStations(limit: Int, offset: Int) = emptyList<RadioStation>()
    override suspend fun searchStations(query: String, limit: Int, offset: Int) = error("Unexpected catalog search")
    override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = error("Unexpected country lookup")
    override suspend fun getCountries() = error("Unexpected country catalog lookup")
    override suspend fun getTags() = error("Unexpected tag catalog lookup")
    override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = error("Unexpected tag stations lookup")
}
