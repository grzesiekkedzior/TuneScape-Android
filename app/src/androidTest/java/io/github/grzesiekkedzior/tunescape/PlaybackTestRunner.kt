package io.github.grzesiekkedzior.tunescape

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnitRunner
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.ExoPlayerPlaybackEngine
import io.github.grzesiekkedzior.tunescape.playback.runPlaybackLifecycleProbe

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
            runPlaybackLifecycleProbe(this, mode)
            result.putString("playbackLifecycleProbe", "PASS")
            finish(Activity.RESULT_OK, result)
        } catch (failure: Exception) {
            result.putString("playbackLifecycleProbe", "FAIL: ${failure.javaClass.simpleName}: ${failure.message}")
            finish(Activity.RESULT_CANCELED, result)
        }
    }
}

internal class PlaybackTestApplication : TuneScapeApplication() {
    var engineForTest: (() -> ExoPlayerPlaybackEngine)? = null
    @Volatile var stationRepositoryForTest: StationRepository? = null
    @Volatile var stationArtworkForTest: StationArtworkStore? = null
    override val stationArtwork: StationArtworkStore? get() = stationArtworkForTest
    override val stationRepository: StationRepository
        get() = stationRepositoryForTest ?: EmptyPopularCatalog

    fun productionCatalog(): StationRepository = super.stationRepository

    override fun createPlaybackEngine(): ExoPlayerPlaybackEngine =
        engineForTest?.invoke() ?: super.createPlaybackEngine()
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
