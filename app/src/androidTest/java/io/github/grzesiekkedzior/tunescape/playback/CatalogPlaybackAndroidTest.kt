package io.github.grzesiekkedzior.tunescape.playback

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.Color
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.favorites.FAVORITES_DATABASE_NAME
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.favorites.SqliteFavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.remote.CatalogSocketFixture
import io.github.grzesiekkedzior.tunescape.data.remote.MIRROR_A
import io.github.grzesiekkedzior.tunescape.data.remote.enqueueJson
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.stationJson
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsRepository
import io.github.grzesiekkedzior.tunescape.data.settings.SharedPreferencesSettingsStorage
import io.github.grzesiekkedzior.tunescape.model.StationInteraction
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import io.github.grzesiekkedzior.tunescape.ui.reveal
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackViewModel
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okio.Buffer
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

@OptIn(markerClass = [UnstableApi::class])
class CatalogPlaybackAndroidTest {
    @Test
    fun artworkMaintenanceKeepsLiveAudioMetadataSavedStationAndCatalogOwners() = withCache { directory ->
        runBlocking {
            val png = artworkFixture(64, 64, Color.MAGENTA)
            val store = StationArtworkStore(directory, initiallyEnabled = false, fetch = { _, request, _ ->
                request()
                EncodedArtwork(png, "image/png")
            })
            withStageSettings(store::setEnabled) { settings ->
                ControlledRadio().use { radio ->
                    val server = radio.server()
                    server.enqueue(toneResponse(false, title = "Artwork isolation title", copies = 128))
                    val station = RadioStation("art-live", "Artwork Live Radio", radio.url(server, "one"),
                        faviconUrl = "https://fixture.example/active-artwork")
                    val catalog = CatalogFixture(listOf(station), listOf(station))
                    val database = File(directory, FAVORITES_DATABASE_NAME)
                    val favorites = SqliteFavoritesRepository(app, databaseFile = { database })
                    try {
                        favorites.load()
                        favorites.add(station)
                        val saved = favorites.state.value.collection
                        withPlayback(radio, catalog, PlaybackOutputEvidence(), store, favorites) { _, engines ->
                            ui.text(station.name)
                            awaitCondition { store.stats().diskBytes > 0 }
                            clickRowControl(station.name, "Play")
                            awaitEngine(engines, station.id, PlaybackPhase.Playing)
                            ui.text("Now playing · LIVE · Artwork isolation title")
                            val owner = main { engines.single() }
                            val revision = main { owner.state.value.selectionRevision }
                            val catalogCalls = catalog.popularOffsets.toList()
                            val preferences = settings.state.value.confirmed
                            main { settings.selectArtwork(false) }
                            withTimeout(10_000) { settings.state.first { it.pendingArtwork == null && !it.confirmed.artworkEnabled } }
                            val artworkRequests = store.stats().requests
                            ui.click("Favorites")
                            ui.text(station.name)
                            captureArtworkEvidence("artwork-disabled-favorites-and-mini")
                            openNowPlaying(ui)
                            ui.text("Artwork isolation title")
                            assertFalse(hasArtworkColor(Color.MAGENTA))
                            captureArtworkEvidence("artwork-disabled-now-playing")
                            ui.click(app.getString(R.string.close_now_playing))
                            ui.click("Settings")
                            main { store.clearCache() }
                            withTimeout(10_000) { store.state.first {
                                it.clearResult == io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkClearResult.Cleared
                            } }
                            assertEquals(0L, store.stats().diskBytes)
                            assertEquals(artworkRequests, store.stats().requests)
                            assertEquals(1, server.requestCount)
                            assertEquals(1, main { engines.size })
                            assertSame(owner, main { engines.single() })
                            assertEquals(revision, main { owner.state.value.selectionRevision })
                            awaitEngine(engines, station.id, PlaybackPhase.Playing)
                            ui.text("Now playing · LIVE · Artwork isolation title")
                            assertEquals(saved, favorites.state.value.collection)
                            assertEquals(preferences.copy(artworkEnabled = false), settings.state.value.confirmed)
                            assertEquals(catalogCalls, catalog.popularOffsets.toList())
                            if (InstrumentationRegistry.getArguments().getString("stage1i3Evidence") == "true") {
                                repeat(20) {
                                    openNowPlaying(ui)
                                    ui.text("Artwork isolation title")
                                    refreshPlayerViewport()
                                    ui.click(app.getString(R.string.close_now_playing))
                                }
                                assertEquals(artworkRequests, store.stats().requests)
                                assertEquals(1, server.requestCount)
                                awaitEngine(engines, station.id, PlaybackPhase.Playing)
                                Log.i("TuneScapeArtworkSettings", "now_playing_cycles=20 playback_owners=${main { engines.size }}" +
                                    " audio_connections=${server.requestCount} catalog_calls=${catalog.popularOffsets.size}" +
                                    " artwork_requests=$artworkRequests ${resources()}")
                            }
                        }
                    } finally {
                        favorites.close()
                    }
                }
            }
        }
    }

    @Test
    fun rowAndArtworkPlayWhileNestedHeartAndButtonOnlyGesturesStayIndependent() = runBlocking {
        withStageSettings { settings ->
            ControlledRadio().use { radio ->
                val http = radio.server()
                repeat(4) { http.enqueue(toneResponse(false, copies = 64)) }
                val first = RadioStation("row-first", "Row Studio One", radio.url(http, "one"))
                val second = RadioStation("row-second", "Row Studio Two", radio.url(http, "two"))
                val directory = File(app.noBackupFilesDir, "row-fixture-${UUID.randomUUID()}").apply { check(mkdir()) }
                val favorites = SqliteFavoritesRepository(app, databaseFile = { File(directory, FAVORITES_DATABASE_NAME) })
                val catalog = CatalogFixture(listOf(first, second), listOf(first, second))
                try {
                    favorites.load()
                    withPlayback(radio, catalog, PlaybackOutputEvidence(), favorites = favorites) { scenario, engines ->
                        ui.text(first.name)
                        val initialCatalog = catalog.popularOffsets.toList()
                        val start = stationBounds(first.name)
                        shell("input swipe ${start.centerX()} ${start.centerY()} ${start.centerX() + 110} ${start.centerY()} 220")
                        shell("input swipe ${start.centerX()} ${start.centerY()} ${start.centerX()} ${start.centerY() + 125} 220")
                        touchAt(start.centerX(), start.centerY(), android.view.MotionEvent.ACTION_CANCEL)
                        instrumentation.waitForIdleSync()
                        assertTrue(main { engines.isEmpty() })
                        clickRowControl(first.name, "Add to favorites")
                        awaitCondition { first.id in favorites.state.value.collection.ids }
                        assertTrue(main { engines.isEmpty() })
                        tapStation(first.name, artwork = true)
                        awaitEngine(engines, first.id, PlaybackPhase.Playing)
                        val attempts = if (stageEvidence) 50 else 3
                        val label = stationBounds(first.name)
                        repeat(attempts) { tapAt(label.centerX(), label.centerY()) }
                        assertEquals(1, http.requestCount)
                        assertEquals(1, main { engines.size })

                        val hearts = if (stageEvidence) 30 else 2
                        repeat(hearts) { index ->
                            val remove = index % 2 == 0
                            clickRowControl(first.name, if (remove) "Remove from favorites" else "Add to favorites")
                            awaitCondition { (first.id !in favorites.state.value.collection.ids) == remove }
                        }
                        awaitEngine(engines, first.id, PlaybackPhase.Playing)
                        assertEquals(1, http.requestCount)
                        tapStation(second.name)
                        awaitEngine(engines, second.id, PlaybackPhase.Playing)
                        assertEquals(2, http.requestCount)

                        ui.click("Settings")
                        ui.await {
                            refreshPlayerViewport()
                            ui.nodes().any { it.text?.toString() == "Appearance" && it.isHeading && !it.isClickable }
                        }
                        captureStage("settings-entire-row")
                        clickTag("station-interaction-selector")
                        clickTag("interaction-play_button_only")
                        withTimeout(10_000) {
                            settings.state.first { it.confirmed.stationInteraction == StationInteraction.PlayButtonOnly }
                        }
                        captureStage("settings-play-button")
                        scenario.recreate()
                        ui.click("Discover")
                        tapStation(first.name)
                        clickRowControl(first.name, "Remove from favorites")
                        awaitCondition { first.id !in favorites.state.value.collection.ids }
                        assertEquals(2, http.requestCount)
                        awaitEngine(engines, second.id, PlaybackPhase.Playing)
                        clickRowControl(first.name, "Play")
                        awaitEngine(engines, first.id, PlaybackPhase.Playing)
                        assertEquals(3, http.requestCount)
                        assertEquals(1, main { engines.size })
                        if (stageEvidence) {
                            repeat(30) { index ->
                                val mode = StationInteraction.entries[index % 2]
                                settings.selectStationInteraction(mode)
                                withTimeout(10_000) {
                                    settings.state.first { it.pendingInteraction == null && it.confirmed.stationInteraction == mode }
                                }
                            }
                            repeat(30) { index ->
                                val theme = ThemeId.entries[index % ThemeId.entries.size]
                                val mode = StationInteraction.entries[index % 2]
                                settings.selectTheme(theme)
                                settings.selectStationInteraction(mode)
                                withTimeout(10_000) {
                                    settings.state.first { it.pendingTheme == null && it.pendingInteraction == null &&
                                        it.confirmed.theme == theme && it.confirmed.stationInteraction == mode }
                                }
                            }
                            assertEquals(3, http.requestCount)
                            awaitEngine(engines, first.id, PlaybackPhase.Playing)
                            Log.i("TuneScapeUxProbe", "settled_interaction_changes=30 settled_dual_changes=30")
                        }
                        clickRowControl(second.name, "Add to favorites")
                        awaitCondition { second.id in favorites.state.value.collection.ids }
                        ui.click("Favorites")
                        tapStation(second.name)
                        instrumentation.waitForIdleSync()
                        awaitEngine(engines, first.id, PlaybackPhase.Playing)
                        assertEquals(3, http.requestCount)
                        ui.click("Settings")
                        clickTag("station-interaction-selector")
                        clickTag("interaction-entire_row")
                        withTimeout(10_000) {
                            settings.state.first { it.confirmed.stationInteraction == StationInteraction.EntireRow }
                        }
                        ui.click("Favorites")
                        tapStation(second.name)
                        awaitEngine(engines, second.id, PlaybackPhase.Playing)
                        assertEquals(4, http.requestCount)
                        assertEquals(1, main { engines.size })
                        assertEquals(initialCatalog, catalog.popularOffsets.toList())
                        Log.i("TuneScapeUxProbe", "row_taps=$attempts heart_taps=$hearts engine_owners=1" +
                            " stream_requests=${http.requestCount} catalog_calls=${catalog.popularOffsets.size} ${resources()}")
                    }
                } finally {
                    favorites.close()
                    withContext(Dispatchers.IO) { check(directory.deleteRecursively()) }
                }
            }
        }
    }

    @Test
    fun waveformsResumeAfterUnlockDuringContinuousPlayback() = checkWaveformsAfterUnlock(ThemeId.Dark)

    @Test
    fun lastSignalWaveformsResumeAfterUnlockDuringContinuousPlayback() = checkWaveformsAfterUnlock(ThemeId.LastSignal)

    @Test
    fun odysseyWaveformsResumeAfterUnlockDuringContinuousPlayback() = checkWaveformsAfterUnlock(ThemeId.Odyssey)

    @Test
    fun phosphorWaveformsResumeAfterUnlockDuringContinuousPlayback() = checkWaveformsAfterUnlock(ThemeId.Phosphor)

    @Test
    fun amberWaveformsResumeAfterUnlockDuringContinuousPlayback() = checkWaveformsAfterUnlock(ThemeId.Amber)

    private fun checkWaveformsAfterUnlock(theme: ThemeId) = runBlocking {
        val originalScale = shell("settings get global animator_duration_scale").trim()
        val power = app.getSystemService(android.os.PowerManager::class.java)
        val keyguard = app.getSystemService(android.app.KeyguardManager::class.java)
        val expectKeyguard = shell("locksettings get-disabled").trim() == "false"
        try {
            shell("settings put global animator_duration_scale 1")
            withStageSettings { settings ->
                settings.selectTheme(theme)
                withTimeout(10_000) { settings.state.first { it.confirmed.theme == theme && it.pendingTheme == null } }
                ControlledRadio().use { radio ->
                    val http = radio.server()
                    repeat(3) { http.enqueue(toneResponse(false, copies = 128)) }
                    val first = RadioStation("wave-lock", "Lock Studio", radio.url(http, "one"))
                    val second = RadioStation("wave-next", "Next Studio", radio.url(http, "two"))
                    val output = PlaybackOutputEvidence()
                    withPlayback(radio, CatalogFixture(listOf(first, second), emptyList()), output) { _, engines ->
                        fun miniBounds(): Rect {
                            val bounds = Rect()
                            ui.await {
                                refreshPlayerViewport()
                                ui.nodes().firstOrNull { node -> node.actionList.any { it.label == "Open Now Playing" } }
                                    ?.getBoundsInScreen(bounds)
                                !bounds.isEmpty
                            }
                            val density = app.resources.displayMetrics.density
                            val bottom = bounds.bottom - (Metrics.gap.value * density).toInt()
                            val inset = (12 * density).toInt()
                            bounds.set(bounds.left + inset, bottom - (14 * density).toInt(), bounds.right - inset, bottom)
                            return bounds
                        }
                        suspend fun moving(bounds: Rect) {
                            val sample = waveformSample(bounds)
                            try {
                                awaitCondition { waveformSample(bounds) != sample }
                            } catch (failure: kotlinx.coroutines.TimeoutCancellationException) {
                                throw AssertionError("Visible playback waveform did not resume drawing", failure)
                            }
                        }
                        suspend fun sleepAndUnlock(playing: Boolean) {
                            val before = output.currentRendered
                            shell("input keyevent KEYCODE_SLEEP")
                            awaitCondition { !power.isInteractive }
                            if (expectKeyguard) awaitCondition { keyguard.isKeyguardLocked }
                            delay(1_000)
                            if (playing) awaitCondition { output.currentRendered > before }
                            shell("input keyevent KEYCODE_WAKEUP")
                            awaitCondition { power.isInteractive }
                            if (expectKeyguard) awaitCondition { keyguard.isKeyguardLocked }
                            Log.i("TuneScapeUxProbe", "waveform_wake_keyguard_locked=${keyguard.isKeyguardLocked} playing=$playing")
                            shell("wm dismiss-keyguard")
                            awaitCondition { !keyguard.isKeyguardLocked && main {
                                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                                    .filterIsInstance<MainActivity>().any { it.hasWindowFocus() }
                            } }
                            Log.i("TuneScapeUxProbe", "waveform_unlocked_foreground=true playing=$playing")
                        }
                        clickRowControl(first.name, "Play")
                        awaitEngine(engines, first.id, PlaybackPhase.Playing)
                        moving(miniBounds())
                        repeat(3) {
                            sleepAndUnlock(true)
                            awaitEngine(engines, first.id, PlaybackPhase.Playing)
                            moving(miniBounds())
                        }
                        openNowPlaying(ui)
                        moving(waveformBounds())
                        sleepAndUnlock(true)
                        ui.awaitFullNowPlaying()
                        moving(waveformBounds())
                        clickPlayerControl("Pause")
                        awaitEngine(engines, first.id, PlaybackPhase.Paused)
                        sleepAndUnlock(false)
                        awaitStaticWaveform(waveformBounds())
                        clickPlayerControl("Resume")
                        awaitEngine(engines, first.id, PlaybackPhase.Playing)
                        moving(waveformBounds())
                        shell("input keyevent KEYCODE_BACK")
                        moving(miniBounds())
                        shell("input keyevent KEYCODE_HOME")
                        shell("am start -n ${app.packageName}/.MainActivity -f 0x10020000")
                        moving(miniBounds())
                        recreateWhilePlaying()
                        awaitEngine(engines, first.id, PlaybackPhase.Playing)
                        moving(miniBounds())
                        assertEquals(1, main { engines.size })
                        openNowPlaying(ui)
                        clickPlayerControl("Stop")
                        awaitCondition { notifications().isEmpty() }
                        clickRowControl(second.name, "Play")
                        awaitEngine(engines, second.id, PlaybackPhase.Playing)
                        moving(miniBounds())
                        assertEquals(1, main { engines.count { it.state.value.phase == PlaybackPhase.Playing } })
                        assertEquals(3, http.requestCount)
                    }
                }
            }
        } finally {
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
            if (originalScale == "null") shell("settings delete global animator_duration_scale")
            else shell("settings put global animator_duration_scale $originalScale")
        }
    }

    @Test
    fun waveformMovesDuringPlaybackAndSettlesWithReducedMotionAndPause() = runBlocking {
        val originalScale = shell("settings get global animator_duration_scale").trim()
        try {
            shell("settings put global animator_duration_scale 1")
            withStageSettings { settings ->
                ControlledRadio().use { radio ->
                    val http = radio.server()
                    http.enqueue(toneResponse(false, title = "Synthetic studio session", copies = 128))
                    // This fixture leaves spare height for motion. Long details are covered by the layout regression.
                    val station = RadioStation("wave-studio", "Wave Studio", radio.url(http, "one"))
                    withPlayback(radio, CatalogFixture(listOf(station), emptyList()), PlaybackOutputEvidence()) { scenario, engines ->
                        ui.text(station.name)
                        lateinit var activity: MainActivity
                        lateinit var presentation: PlaybackViewModel
                        scenario.onActivity {
                            activity = it
                            presentation = ViewModelProvider.create(it)[PlaybackViewModel::class]
                        }
                        clickRowControl(station.name, "Play")
                        awaitEngine(engines, station.id, PlaybackPhase.Playing)
                        openNowPlaying(ui)
                        ui.text("Synthetic studio session")
                        awaitCondition {
                            // ActivityScenario waits for main-queue idle, which a running waveform may defer.
                            main {
                                activity.hasWindowFocus() && activity.lifecycle.currentState == Lifecycle.State.RESUMED &&
                                    presentation.state.value.isActivelyPlaying
                            }
                        }
                        refreshPlayerViewport()
                        val region = waveformBounds()
                        if (stageEvidence) Log.i("TuneScapeUxProbe", "wave_test_region=$region")
                        val initial = waveformSample(region)
                        try {
                            awaitCondition { waveformSample(region) != initial }
                        } catch (failure: kotlinx.coroutines.TimeoutCancellationException) {
                            captureStage("now-playing-probe-timeout")
                            throw failure
                        }
                        captureStage("now-playing-dark")
                        if (stageEvidence) {
                            recordWaveformResources("visible")
                            for (choice in ThemeId.entries) {
                                settings.selectTheme(choice)
                                withTimeout(10_000) { settings.state.first { it.confirmed.theme == choice } }
                                if (choice == ThemeId.Ivory || choice == ThemeId.Cyberpunk) {
                                    captureStage("now-playing-${choice.id}")
                                }
                            }
                        }
                        shell("settings put global animator_duration_scale 0")
                        awaitStaticWaveform(waveformBounds())
                        captureStage("now-playing-reduced-motion")
                        shell("settings put global animator_duration_scale 1")
                        val previous = waveformSample(waveformBounds())
                        awaitCondition { waveformSample(waveformBounds()) != previous }
                        if (stageEvidence) {
                            scenario.moveToState(Lifecycle.State.CREATED)
                            recordWaveformResources("background")
                            scenario.moveToState(Lifecycle.State.RESUMED)
                            ui.awaitFullNowPlaying()
                            verifyWaveformViewportChanges(scenario)
                            repeat(20) {
                                refreshPlayerViewport()
                                ui.click(app.getString(R.string.close_now_playing))
                                openNowPlaying(ui)
                            }
                            Log.i("TuneScapeUxProbe", "now_playing_cycles=20 engine_owners=${main { engines.size }}")
                        }
                        clickPlayerControl("Pause")
                        awaitEngine(engines, station.id, PlaybackPhase.Paused)
                        awaitStaticWaveform(waveformBounds())
                        captureStage("now-playing-paused")
                        repeat(if (stageEvidence) 3 else 1) {
                            http.enqueue(toneResponse(false, title = "Synthetic studio session", copies = 64))
                            clickPlayerControl("Resume")
                            awaitEngine(engines, station.id, PlaybackPhase.Playing)
                            val resumedBounds = waveformBounds()
                            val resumedPattern = waveformSample(resumedBounds)
                            awaitCondition { waveformSample(resumedBounds) != resumedPattern }
                            clickPlayerControl("Pause")
                            awaitEngine(engines, station.id, PlaybackPhase.Paused)
                            awaitStaticWaveform(waveformBounds())
                        }
                        assertEquals(1, main { engines.size })
                        clickPlayerControl("Stop")
                        awaitCondition { notifications().isEmpty() }
                    }
                }
            }
        } finally {
            if (originalScale == "null") shell("settings delete global animator_duration_scale")
            else shell("settings put global animator_duration_scale $originalScale")
        }
    }

    private suspend fun withStageSettings(
        setArtwork: (Boolean) -> Unit = {}, action: suspend (SettingsRepository) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob())
        val name = "stage1i2a_${UUID.randomUUID()}"
        val settings = SettingsRepository(SharedPreferencesSettingsStorage(app, name), scope, setArtwork)
        app.settingsRepositoryForTest = settings
        try {
            withTimeout(10_000) { settings.state.first { it.isRestored } }
            action(settings)
        } finally {
            app.settingsRepositoryForTest = null
            scope.cancel()
            app.deleteSharedPreferences(name)
        }
    }

    private val stageEvidence get() = InstrumentationRegistry.getArguments().getString("stage1i2aEvidence") == "true"

    private fun captureStage(name: String) {
        if (!stageEvidence) return
        val directory = File(app.filesDir, "stage-1i2a").apply { check(isDirectory || mkdirs()) }
        openScreenCapture().use { source ->
            File(directory, "$name.png").outputStream().use { destination -> source.copyTo(destination) }
        }
    }

    private fun captureArtworkEvidence(name: String) {
        if (InstrumentationRegistry.getArguments().getString("stage1i3Evidence") != "true") return
        val directory = File(app.filesDir, "stage-1i3").apply { check(isDirectory || mkdirs()) }
        openScreenCapture().use { source ->
            File(directory, "$name.png").outputStream().use { destination -> source.copyTo(destination) }
        }
    }

    private fun clickTag(tag: String) = ui.await {
        refreshPlayerViewport()
        ui.nodes().firstOrNull { it.viewIdResourceName == tag }
            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun stationBounds(name: String): Rect {
        val bounds = Rect()
        ui.await {
            refreshPlayerViewport()
            ui.nodes().firstOrNull { it.text?.toString() == name }?.getBoundsInScreen(bounds)
            !bounds.isEmpty
        }
        return bounds
    }

    private fun tapStation(name: String, artwork: Boolean = false) {
        val bounds = stationBounds(name)
        val x = if (artwork) bounds.left - (62 * app.resources.displayMetrics.density).toInt() / 2 else bounds.centerX()
        tapAt(x, bounds.centerY())
    }

    private fun tapAt(x: Int, y: Int) = touchAt(x, y, android.view.MotionEvent.ACTION_UP)

    private fun touchAt(x: Int, y: Int, finish: Int) {
        val time = SystemClock.uptimeMillis()
        for (action in intArrayOf(android.view.MotionEvent.ACTION_DOWN, finish)) {
            val event = android.view.MotionEvent.obtain(time, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0)
            try {
                event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                assertTrue(automation.injectInputEvent(event, true))
            } finally {
                event.recycle()
            }
        }
    }

    private fun waveformBounds(): Rect {
        val bounds = Rect()
        ui.await {
            refreshPlayerViewport()
            ui.nodes().firstOrNull { it.contentDescription in setOf("Pause", "Resume") && it.isEnabled }
                ?.getBoundsInScreen(bounds)
            !bounds.isEmpty
        }
        val density = app.resources.displayMetrics.density
        val center = bounds.centerX()
        val bottom = bounds.top - (Metrics.compact.value * density).toInt()
        val halfWidth = (105 * density).toInt()
        bounds.set(center - halfWidth, bottom - (26 * density).toInt(), center + halfWidth, bottom)
        return bounds
    }

    private fun waveformSample(bounds: Rect): Int {
        val image = openScreenCapture().use { checkNotNull(BitmapFactory.decodeStream(it)) }
        return try {
            var sample = 1
            for (y in bounds.top until bounds.bottom step 4) {
                for (x in bounds.left until bounds.right step 4) sample = 31 * sample + image.getPixel(x, y)
            }
            sample
        } finally {
            image.recycle()
        }
    }

    // Sample the display compositor so that each pixel comparison sees a newly rendered frame.
    private fun openScreenCapture() = ParcelFileDescriptor.AutoCloseInputStream(
        automation.executeShellCommand("screencap -p"),
    )

    private suspend fun awaitStaticWaveform(bounds: Rect) {
        awaitCondition {
            val first = waveformSample(bounds)
            delay(180)
            val second = waveformSample(bounds)
            delay(180)
            first == second && second == waveformSample(bounds)
        }
    }

    private suspend fun verifyWaveformViewportChanges(scenario: ActivityScenario<MainActivity>) {
        val originalFont = shell("settings get system font_scale").trim()
        try {
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            awaitCondition { orientation(scenario) == Configuration.ORIENTATION_LANDSCAPE }
            captureStage("now-playing-landscape")
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            awaitCondition { orientation(scenario) == Configuration.ORIENTATION_PORTRAIT }
            shell("settings put system font_scale 1.35")
            awaitCondition {
                var resized = false
                scenario.onActivity { resized = it.resources.configuration.fontScale >= 1.3f }
                resized
            }
            captureStage("now-playing-large-font")
        } finally {
            if (originalFont == "null") shell("settings delete system font_scale")
            else shell("settings put system font_scale $originalFont")
        }
        awaitCondition {
            var restored = false
            scenario.onActivity { restored = it.resources.configuration.fontScale < 1.3f }
            restored
        }
        val power = app.getSystemService(android.os.PowerManager::class.java)
        repeat(2) {
            try {
                shell("input keyevent KEYCODE_SLEEP")
                awaitCondition { !power.isInteractive && scenario.state != Lifecycle.State.RESUMED }
                recordWaveformResources("screen-off")
            } finally {
                shell("input keyevent KEYCODE_WAKEUP")
                shell("wm dismiss-keyguard")
            }
            ui.awaitFullNowPlaying()
        }
    }

    private suspend fun recordWaveformResources(phase: String) {
        fun frames(): Int = shell("dumpsys gfxinfo ${app.packageName}").lineSequence()
            .mapNotNull { it.trim().takeIf { line -> line.startsWith("Total frames rendered:") }
                ?.substringAfter(':')?.trim()?.toIntOrNull() }.firstOrNull() ?: error("No frame total")
        val initialFrames = frames()
        val initialCpu = Process.getElapsedCpuTime()
        val start = SystemClock.elapsedRealtime()
        delay(3000)
        Log.i("TuneScapeUxProbe", "waveform=$phase elapsed_ms=${SystemClock.elapsedRealtime() - start}" +
            " frames=${frames() - initialFrames} process_cpu_ms=${Process.getElapsedCpuTime() - initialCpu} ${resources()}")
    }

    private val ui = SearchUiDriver()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ui.app
    private val automation get() = instrumentation.uiAutomation

    @Test
    fun repeatedNowPlayingNavigationAndRecreationKeepOnePlaybackOwner() = withCache { directory ->
        assumeTrue(InstrumentationRegistry.getArguments().getString("nowPlayingStress") == "true")
        runBlocking {
            ControlledRadio().use { radio ->
                val http = radio.server()
                val updates = (4..23).associateWith { "Studio update ${it - 3}" }
                http.enqueue(toneResponse(false, delayMs = 700, copies = 55, icyTitles = updates, icyInterval = 4_096))
                repeat(20) { http.enqueue(toneResponse(false, copies = 32)) }
                repeat(2) { http.enqueue(toneResponse(false, copies = 32)) }
                val stable = artworkFixture(240, 240, Color.CYAN)
                val store = StationArtworkStore(directory, fetch = { url, request, bytes ->
                    request()
                    if (url.encodedPath == "/slow") awaitCancellation()
                    bytes(stable.size.toLong())
                    EncodedArtwork(stable, "image/png")
                })
                val first = RadioStation("stress-initial", "Studio stress radio", radio.url(http, "original"),
                    faviconUrl = "https://artwork.fixture.example/stable")
                val repo = CatalogFixture(listOf(first), emptyList())
                val diagnostics = PlaybackOutputEvidence()
                withPlayback(radio, repo, diagnostics, store) { scenario, engines ->
                    val controllerOwner = playbackOwner(scenario)
                    ui.text(first.name)
                    clickRowControl(first.name, "Play")
                    ui.click("Settings")
                    awaitEngine(engines, first.id, PlaybackPhase.Playing)
                    val owner = main { engines.single() }
                    val titles = CopyOnWriteArrayList<String>()
                    val collector = launch(Dispatchers.Default) { owner.state.collect { snapshot ->
                        snapshot.metadata?.title?.let { if (titles.lastOrNull() != it) titles.add(it) }
                    } }
                    try {
                        openNowPlaying(ui)
                        awaitCondition { store.stats().queue.active == 0 && store.stats().requests == 2 }
                        val initialBuffers = diagnostics.currentRendered
                        stressSample("before", http.requestCount, radio.finished.size, diagnostics, store)
                        repeat(30) {
                            ui.click("Close Now Playing")
                            refreshPlayerViewport()
                            ui.text("GPL-3.0-only")
                            openNowPlaying(ui)
                        }
                        try {
                            awaitCondition { titles.containsAll(updates.values) }
                        } catch (failure: kotlinx.coroutines.TimeoutCancellationException) {
                            error("Observed synthetic stress titles: $titles")
                        }
                        assertEquals(updates.values.toList(), titles.toList())
                        assertEquals(2, store.stats().requests)
                        assertEquals(1, http.requestCount)
                        assertTrue(diagnostics.currentRendered > initialBuffers)
                        stressSample("after-navigation", http.requestCount, radio.finished.size, diagnostics, store)
                        val cancelledBeforeReplacement = store.stats().queue.cancelled
                        repeat(20) { index ->
                            val station = first.copy(id = "switch-$index", name = "Studio transition $index",
                                streamUrl = radio.url(http, "switch-$index"),
                                faviconUrl = if (index % 2 == 0) "https://artwork.fixture.example/slow" else first.faviconUrl)
                            scenario.onActivity { ViewModelProvider.create(it)[PlaybackViewModel::class].play(station) }
                            awaitEngine(engines, station.id, PlaybackPhase.Playing)
                            ui.text(station.name)
                            awaitCondition { store.stats().queue.active == if (index % 2 == 0) 1 else 0 }
                        }
                        assertEquals(10, store.stats().queue.cancelled - cancelledBeforeReplacement)
                        repeat(10) {
                            scenario.recreate()
                            refreshPlayerViewport()
                            ui.awaitFullNowPlaying()
                            assertSame(controllerOwner, playbackOwner(scenario))
                        }
                        assertEquals(21, http.requestCount)
                        assertEquals(1, main { engines.size })
                        assertEquals(listOf(0), repo.popularOffsets)
                        awaitCondition { radio.finished.size == 20 }
                        stressSample("after-replacements-and-recreation", http.requestCount, radio.finished.size,
                            diagnostics, store)
                        repeat(2) {
                            clickPlayerControl("Pause")
                            ui.text("Paused")
                            clickPlayerControl("Resume")
                            ui.text("Live radio")
                        }
                        clickPlayerControl("Stop")
                        ui.text("GPL-3.0-only")
                        awaitCondition { notifications().isEmpty() && radio.finished.size == http.requestCount }
                        awaitCondition { main { owner.state.value.failure?.kind == PlaybackFailure.Kind.Released } }
                        assertTrue(diagnostics.rendered.get() > 0)
                        stressSample("stopped", http.requestCount, radio.finished.size, diagnostics, store)
                        Log.i("TuneScapeNowStress", "navigation=30 metadata=${titles.size} replacements=20" +
                            " recreations=10 pause_resume=2 owners_created=1 owners_active=0 controller_owner_reused=true")
                    } finally {
                        collector.cancel()
                    }
                }
            }
            Log.i("TuneScapeNowStress", "phase=fixture-closed ${resources()}")
        }
    }

    @Test
    fun nowPlayingShowsControlledLiveMetadataAndReturnsToTheOriginAfterStop() = withCache { directory ->
        runBlocking {
            ControlledRadio().use { radio ->
                val http = radio.server()
                val logo = artworkFixture(640, 640, Color.CYAN, transparent = true)
                val store = StationArtworkStore(directory, fetch = { _, request, bytes ->
                    request()
                    bytes(logo.size.toLong())
                    EncodedArtwork(logo, "image/png")
                })
                val longTitle = "Artist – " + "Long international broadcast 🎶 ".repeat(9)
                val safeTitle = checkNotNull(sanitizeIcyTitle(longTitle))
                http.enqueue(toneResponse(false, delayMs = 1_800, copies = 42, icyTitles = mapOf(
                    0 to "Studio opening", 1 to "Studio opening", 10 to longTitle, 11 to longTitle,
                )))
                http.enqueue(toneResponse(false, copies = 24))
                http.enqueue(toneResponse(false, copies = 24))
                val first = RadioStation("now-first", "Studio Radio", radio.url(http, "first"),
                    Country("PL", "Poland"), "https://artwork.fixture.example/studio.png",
                    listOf("classical", "community"), "MP3", 192)
                val second = RadioStation("now-second", "A Different Station Without Track Metadata",
                    radio.url(http, "replacement"), faviconUrl = "http://artwork.fixture.example/blocked.png")
                val rejected = RadioStation("now-error", "Rejected station", "http://127.0.0.1/stream")
                val diagnostics = PlaybackOutputEvidence()
                withPlayback(radio, CatalogFixture(listOf(first, second, rejected), listOf(first)),
                    diagnostics, store
                ) { scenario, engines ->
                    ui.text(first.name)
                    clickRowControl(first.name, "Play")
                    ui.await { ui.visible("Connecting to player") || ui.visible("Connecting") || ui.visible("Buffering") }
                    captureNow("07-connecting")
                    awaitEngine(engines, first.id, PlaybackPhase.Playing)
                    try {
                        ui.await {
                            refreshPlayerViewport()
                            ui.visible("Now playing · LIVE · Studio opening")
                        }
                    } catch (failure: IllegalStateException) {
                        captureNow("diagnostic-mini")
                        val snapshot = main { engines.single().state.value }
                        error("Unexpected synthetic metadata in ${snapshot.phase}: ${snapshot.metadata}" +
                            "; visible text: ${ui.nodes().mapNotNull { it.text }.toList()}")
                    }
                    captureNow("02-mini-with-metadata")
                    val changes = CopyOnWriteArrayList<String>()
                    val owner = main { engines.single() }
                    val collector = launch(Dispatchers.Default) { owner.state.collect {
                        it.metadata?.title?.let { title -> if (changes.lastOrNull() != title) changes.add(title) }
                    } }
                    try {
                        ui.click("Settings")
                        openNowPlaying(ui)
                        ui.text("Studio opening")
                        ui.text("Catalog: MP3 · 192 kbps · Poland")
                        ui.await { ui.nodes().any { it.text?.startsWith("Decoder: MP3") == true } }
                        ui.text("Station broadcast: Studio broadcast · news · 128 kbps")
                        ui.await { ui.nodes().any { it.contentDescription == "Add to favorites" && it.isEnabled } }
                        ui.await { store.stats().requests == 2 && store.stats().queue.active == 0 }
                        ui.await { hasArtworkColor(Color.CYAN) }
                        captureNow("03-now-playing-artwork")
                        captureNow("05-now-playing-with-metadata")
                        try {
                            awaitCondition { main { owner.state.value.metadata?.title == safeTitle } }
                        } catch (failure: kotlinx.coroutines.TimeoutCancellationException) {
                            error("Synthetic ICY update not observed. Titles observed: ${changes.map(String::length)}")
                        }
                        ui.text(safeTitle)
                        assertEquals(listOf("Studio opening", safeTitle), changes.toList())
                        assertEquals(2, store.stats().requests)
                        assertEquals(1, http.requestCount)
                        captureNow("10-long-metadata")
                        awaitCondition { notificationTitle() == safeTitle }
                        refreshPlayerViewport()
                        if (!ui.visible("classical")) ui.scrollForward()
                        refreshPlayerViewport()
                        ui.text("classical")

                        if (nowEvidenceEnabled) {
                            try {
                                shell("wm user-rotation lock 1")
                                awaitCondition { orientation(scenario) == Configuration.ORIENTATION_LANDSCAPE }
                                ui.awaitFullNowPlaying()
                                ui.await { ui.nodes().any { it.contentDescription == "Stop" && it.isEnabled } }
                                captureNow("11-landscape")
                            } finally {
                                shell("wm user-rotation lock 0")
                            }
                            awaitCondition { orientation(scenario) == Configuration.ORIENTATION_PORTRAIT }
                            val originalScale = shell("settings get system font_scale").trim()
                            try {
                                shell("settings put system font_scale 1.3")
                                awaitCondition {
                                    var scale = 1f
                                    scenario.onActivity { scale = it.resources.configuration.fontScale }
                                    scale >= 1.3f
                                }
                                refreshPlayerViewport()
                                ui.awaitFullNowPlaying()
                                ui.await { ui.nodes().any { it.contentDescription == "Stop" && it.isEnabled } }
                                captureNow("14-large-text")
                            } finally {
                                if (originalScale == "null") shell("settings delete system font_scale")
                                else shell("settings put system font_scale $originalScale")
                            }
                        }
                        recreateWhilePlaying()
                        ui.awaitFullNowPlaying()
                        assertEquals(1, http.requestCount)
                        assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
                        ui.await {
                            refreshPlayerViewport()
                            ui.visible("Appearance") || ui.visible("Artwork & Storage")
                        }
                        if (!ui.visible("GPL-3.0-only")) ui.scrollForward()
                        ui.text("GPL-3.0-only")
                        captureNow("12-returned-origin")
                        openNowPlaying(ui)
                        clickPlayerControl("Pause")
                        awaitEngine(engines, first.id, PlaybackPhase.Paused)
                        ui.text("Paused")
                        assertFalse(ui.visible(safeTitle))
                        awaitCondition { notificationTitle() == first.name }
                        captureNow("08-paused")
                        clickPlayerControl("Resume")
                        awaitEngine(engines, first.id, PlaybackPhase.Playing)
                        assertNull(main { owner.state.value.metadata })
                        assertEquals(2, http.requestCount)
                        scenario.onActivity { ViewModelProvider.create(it)[PlaybackViewModel::class].play(second) }
                        awaitEngine(engines, second.id, PlaybackPhase.Playing)
                        ui.text(second.name)
                        assertNull(main { owner.state.value.metadata })
                        assertFalse(hasArtworkColor(Color.CYAN))
                        captureNow("04-now-playing-initials")
                        captureNow("06-now-playing-without-metadata")
                        assertEquals(1, main { engines.size })
                        assertEquals(3, http.requestCount)
                        assertEquals(2, store.stats().requests)
                        ui.click("Close Now Playing")
                        ui.text("Now playing · LIVE")
                        captureNow("01-mini-playing")
                        openNowPlaying(ui)
                        clickPlayerControl("Stop")
                        ui.text("GPL-3.0-only")
                        ui.await { !ui.visible(second.name) }
                        awaitCondition { notifications().isEmpty() }
                        assertTrue(diagnostics.rendered.get() > 0)
                        captureNow("13-stopped")

                        ui.click("Discover")
                        clickRowControl(rejected.name, "Play")
                        ui.text("Stream address rejected")
                        openNowPlaying(ui)
                        ui.text("Stream address rejected")
                        captureNow("09-playback-failure")
                        clickPlayerControl("Stop")
                        ui.text("Popular stations")
                    } finally {
                        collector.cancel()
                    }
                }
            }
        }
    }

    @Test
    fun explicitPlaySharesServiceStateAcrossCatalogMiniPlayerAndSystemControls() = runBlocking {
        ControlledRadio().use { radio ->
            val http = radio.server()
            val https = radio.server(tls = true)
            http.enqueue(toneResponse(false, delayMs = 1_800, title = "Synthetic live title"))
            http.enqueue(toneResponse(false, title = "Synthetic resumed title"))
            https.enqueue(toneResponse(true))
            val first = RadioStation("first", "Fixture Radio One", radio.url(http, "first"), codec = "MP3")
            val second = RadioStation("second", "Fixture Radio Two", radio.url(https, "second"), codec = "AAC")
            val rejected = RadioStation("rejected", "Fixture Unavailable", "http://127.0.0.1/stream")
            val diagnostics = PlaybackOutputEvidence()
            withPlayback(radio, CatalogFixture(listOf(first), listOf(first, second, rejected)), diagnostics) { scenario, engines ->
                ui.text(first.name)
                assertTrue(main { engines.isEmpty() })
                assertEquals(0, http.requestCount)
                assertTrue(notifications().isEmpty())
                capture("01-idle-popular")
                val before = resources()

                val began = SystemClock.elapsedRealtime()
                ui.click("Play")
                ui.await { ui.visible("Connecting to player") || ui.visible("Connecting") || ui.visible("Buffering") }
                capture("02-connecting")
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                ui.text("Now playing · LIVE · Synthetic live title")
                val startupMs = SystemClock.elapsedRealtime() - began
                assertTrue(diagnostics.advancing.get() > 0)
                assertEquals("audio/mpeg", diagnostics.format)
                assertEquals("/first", http.takeRequest(3, TimeUnit.SECONDS)?.url?.encodedPath)
                capture("03-selected-playing")
                ui.click("Settings")
                ui.text(first.name)
                capture("04-mini-playing")
                ui.click("Pause")
                awaitEngine(engines, first.id, PlaybackPhase.Paused)
                ui.text("Paused")
                awaitCondition { diagnostics.rendered.get() > 0 }
                assertNotNull(radio.finished.poll(5, TimeUnit.SECONDS))
                capture("06-mini-paused")
                ui.click("Discover")
                ui.text(first.name)
                capture("05-selected-paused")

                shell("cmd media_session dispatch play")
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                assertEquals("/first", http.takeRequest(4, TimeUnit.SECONDS)?.url?.encodedPath)
                assertEquals(2, http.requestCount)
                ui.replace("radio")
                ui.text("Search results")
                ui.text(second.name)
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                capture("07-search-playback")

                ui.click("Countries")
                ui.click("Poland")
                ui.text(second.name)
                capture("08-country-playback")
                clickRowControl(second.name, "Play")
                awaitEngine(engines, second.id, PlaybackPhase.Playing)
                assertEquals("audio/mp4a-latm", diagnostics.format)
                assertEquals("/second", https.takeRequest(4, TimeUnit.SECONDS)?.url?.encodedPath)
                awaitCondition { radio.finished.isNotEmpty() }
                assertEquals(1, main { engines.size })

                if (evidenceEnabled) {
                    try {
                        shell("wm user-rotation lock 1")
                        awaitCondition { orientation(scenario) == Configuration.ORIENTATION_LANDSCAPE }
                        awaitEngine(engines, second.id, PlaybackPhase.Playing)
                    } finally {
                        shell("wm user-rotation lock 0")
                    }
                    awaitCondition { orientation(scenario) == Configuration.ORIENTATION_PORTRAIT }
                    evidence("rotation=landscape_and_portrait playback=retained")
                }
                scenario.recreate()
                ui.text("Now playing · LIVE")
                capture("11-restored")
                assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME))
                awaitCondition { scenario.state == Lifecycle.State.CREATED }
                awaitEngine(engines, second.id, PlaybackPhase.Playing)
                shell("am start -W -f 0x24000000 -n ${app.packageName}/.MainActivity")
                ui.await {
                    refreshPlayerViewport()
                    automation.rootInActiveWindow?.packageName?.toString() == app.packageName
                }
                ui.text("Now playing · LIVE")
                assertEquals(1, main { engines.size })

                awaitCondition { notifications().isNotEmpty() }
                if (evidenceEnabled) {
                    try {
                        shell("cmd statusbar expand-notifications")
                        ui.await {
                            ui.nodes().any { it.packageName?.toString() == "com.android.systemui" &&
                                (it.text?.toString()?.contains(second.name) == true ||
                                    it.contentDescription?.toString()?.contains(second.name) == true) }
                        }
                        capture("10-notification")
                    } finally {
                        shell("cmd statusbar collapse")
                    }
                }
                ui.click("Settings")
                ui.click("Stop")
                awaitCondition { main { engines.all { it.state.value.phase == PlaybackPhase.Idle ||
                    it.state.value.failure?.kind == PlaybackFailure.Kind.Released } } }
                awaitCondition { notifications().isEmpty() }
                ui.await { !ui.visible(second.name) }
                capture("12-stopped")
                assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
                ui.replace("failure")
                ui.text(rejected.name)
                clickRowControl(rejected.name, "Play")
                ui.await {
                    // This selection can fail immediately after the previous session disconnects.
                    refreshPlayerViewport()
                    ui.visible("Stream address rejected")
                }
                capture("09-playback-failure")
                ui.click("Stop")
                ui.text(rejected.name)
                ui.await { !ui.visible("Stream address rejected") }
                ui.await { ui.nodes().any { it.contentDescription == "Play" && it.isEnabled } }
                assertTrue(notifications().isEmpty())
                evidence("http_mp3_startup_ms=$startupMs https_aac_requests=${https.requestCount}" +
                    " advancing=${diagnostics.advancing.get()} rendered=${diagnostics.rendered.get()}" +
                    " before={$before} after={${resources()}}")
            }
        }
    }

    @Test
    fun paginationKeepsPlaybackAndStopRetiresAPendingStationSwitch() = runBlocking { checkPlaybackPagination() }

    @Test
    fun lastSignalPaginationKeepsPlaybackAndStopRetiresAPendingStationSwitch() = runBlocking {
        withStageSettings { settings ->
            settings.selectTheme(ThemeId.LastSignal)
            withTimeout(10_000) { settings.state.first { it.confirmed.theme == ThemeId.LastSignal } }
            checkPlaybackPagination()
        }
    }

    @Test
    fun odysseyPaginationKeepsPlaybackAndStopRetiresAPendingStationSwitch() = runBlocking {
        withStageSettings { settings ->
            settings.selectTheme(ThemeId.Odyssey)
            withTimeout(10_000) { settings.state.first { it.confirmed.theme == ThemeId.Odyssey } }
            checkPlaybackPagination()
        }
    }

    @Test
    fun phosphorPaginationKeepsPlaybackAndStopRetiresAPendingStationSwitch() =
        checkTerminalPagination(ThemeId.Phosphor)

    @Test
    fun amberPaginationKeepsPlaybackAndStopRetiresAPendingStationSwitch() =
        checkTerminalPagination(ThemeId.Amber)

    private fun checkTerminalPagination(theme: ThemeId) = runBlocking {
        withStageSettings { settings ->
            settings.selectTheme(theme)
            withTimeout(10_000) { settings.state.first { it.confirmed.theme == theme } }
            checkPlaybackPagination()
        }
    }

    private suspend fun checkPlaybackPagination() {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.enqueue(toneResponse(false))
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            val first = RadioStation("base", "Fixture Base", radio.url(server, "base"))
            val next = RadioStation("next", "Fixture Next", radio.url(server, "next"))
            val initial = listOf(first) + (2..50).map { first.copy(id = "page-$it", name = "Fixture Row $it") }
            val repository = CatalogFixture(initial, listOf(first), listOf(next))
            withPlayback(radio, repository, PlaybackOutputEvidence()) { _, engines ->
                ui.text(first.name)
                clickRowControl(first.name, "Play")
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                reveal(ui, next.name, (initial + next).map(RadioStation::name))
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                assertEquals("/base", server.takeRequest(3, TimeUnit.SECONDS)?.url?.encodedPath)
                clickRowControl(next.name, "Play")
                assertEquals("/next", server.takeRequest(4, TimeUnit.SECONDS)?.url?.encodedPath)
                ui.click("Settings")
                ui.click("Stop")
                awaitCondition { main { engines.single().state.value.failure?.kind == PlaybackFailure.Kind.Released } }
                assertEquals(2, server.requestCount)
                assertTrue((1..2).mapNotNull { radio.finished.poll(4, TimeUnit.SECONDS) }.any { it.isCanceled() })
                assertTrue(notifications().isEmpty())
                assertEquals(listOf(0, 50), repository.popularOffsets)
                evidence("switch_requests=${server.requestCount} retained_engines=${main { engines.size }} stopped=true")
            }
        }
    }

    @Test
    fun catalogHttpFailuresAndExplicitRetryLeaveTheActiveAudioConnectionAlone() = runBlocking {
        ControlledRadio().use { radio ->
            CatalogSocketFixture().use { catalog ->
                val stream = radio.server()
                stream.enqueue(toneResponse(false))
                val mirror = catalog.server(MIRROR_A)
                mirror.enqueue(MockResponse(code = 502))
                mirror.enqueue(MockResponse(code = 503))
                mirror.enqueueJson("[${stationJson(name = "Recovered catalog station")}]")
                val station = RadioStation("on-air", "Controlled on air", radio.url(stream, "on-air"))
                val firstPage = CatalogFixture(listOf(station), emptyList())
                val remote = catalog.repository(catalog.api(MIRROR_A))
                val repository = object : StationRepository by firstPage {
                    override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage =
                        if (query is StationQuery.ByName) remote.getStationPage(query, limit, offset)
                        else firstPage.getStationPage(query, limit, offset)
                }
                withPlayback(radio, repository, PlaybackOutputEvidence()) { _, engines ->
                    ui.text(station.name)
                    clickRowControl(station.name, "Play")
                    awaitEngine(engines, station.id, PlaybackPhase.Playing)
                    ui.replace("recovered")

                    repeat(2) { failureIndex ->
                        ui.await { catalog.endedCalls.size >= failureIndex + 1 }
                        ui.text("The station directory is temporarily unavailable.")
                        awaitEngine(engines, station.id, PlaybackPhase.Playing)
                        assertEquals(1, stream.requestCount)
                        assertTrue(radio.finished.isEmpty())
                        ui.click("Retry")
                    }
                    ui.text("Recovered catalog station")
                    assertEquals(3, mirror.requestCount)
                    assertEquals(listOf("0", "0", "0"), catalog.calls.map { it.request().url.queryParameter("offset") })
                    awaitEngine(engines, station.id, PlaybackPhase.Playing)
                    assertEquals(1, stream.requestCount)
                    assertTrue(radio.finished.isEmpty())
                    ui.click("Stop")
                    awaitCondition { notifications().isEmpty() }
                }
            }
        }
    }

    @Test
    fun repeatedStationFlingsKeepProgressiveAndHlsAudioOnOneOwner() = runBlocking { checkStationFlings() }

    @Test
    fun adaptiveRotationKeepsProgressiveAndHlsAudioAndCatalogScrollOnOneOwner() = runBlocking {
        checkStationFlings(adaptiveRotation = true)
    }

    @Test
    fun lastSignalSwitchesKeepProgressiveAndHlsAudioOnOneOwner() = runBlocking {
        withStageSettings { settings ->
            settings.selectTheme(ThemeId.LastSignal)
            withTimeout(10_000) { settings.state.first { it.confirmed.theme == ThemeId.LastSignal } }
            checkStationFlings(settings)
        }
    }

    @Test
    fun odysseySwitchesKeepProgressiveAndHlsAudioOnOneOwner() = runBlocking {
        withStageSettings { settings ->
            settings.selectTheme(ThemeId.Odyssey)
            withTimeout(10_000) { settings.state.first { it.confirmed.theme == ThemeId.Odyssey } }
            checkStationFlings(settings)
        }
    }

    @Test
    fun phosphorSwitchesKeepProgressiveAndHlsAudioOnOneOwner() =
        checkTerminalFormats(ThemeId.Phosphor)

    @Test
    fun amberSwitchesKeepProgressiveAndHlsAudioOnOneOwner() =
        checkTerminalFormats(ThemeId.Amber)

    private fun checkTerminalFormats(theme: ThemeId) = runBlocking {
        withStageSettings { settings ->
            settings.selectTheme(theme)
            withTimeout(10_000) { settings.state.first { it.confirmed.theme == theme } }
            checkStationFlings(settings)
        }
    }

    @Test
    fun inventoryStressKeepsProgressiveAndHlsOwnersAcrossThreeCompleteCycles() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("themeInventoryStress") == "true")
        withStageSettings { settings -> checkStationFlings(settings, themeCycles = 3) }
    }

    private suspend fun checkStationFlings(settings: SettingsRepository? = null, themeCycles: Int = 1, adaptiveRotation: Boolean = false) {
        for (hls in listOf(false, true)) {
            ControlledRadio().use { radio ->
                val server = radio.server(true)
                val manifests = AtomicInteger()
                val segments = AtomicInteger()
                val progressive = AtomicInteger()
                val unexpected = AtomicInteger()
                val tone = progressiveAsset("radio-tone.aac")
                server.dispatcher = object : mockwebserver3.Dispatcher() {
                    override fun dispatch(request: mockwebserver3.RecordedRequest): MockResponse =
                        when (request.url.encodedPath) {
                            "/progressive" -> {
                                progressive.incrementAndGet()
                                toneResponse(false, copies = 64)
                            }
                            "/hls" -> {
                                val sequence = manifests.getAndIncrement()
                                MockResponse.Builder().body(buildString {
                                    append("#EXTM3U\n#EXT-X-TARGETDURATION:3\n#EXT-X-MEDIA-SEQUENCE:$sequence\n")
                                    repeat(4) { append("#EXTINF:3,\npart-${sequence + it}.aac\n") }
                                }).build()
                            }
                            else -> if (request.url.encodedPath.startsWith("/part-")) {
                                segments.incrementAndGet()
                                MockResponse.Builder().body(Buffer().write(tone)).build()
                            } else MockResponse(code = 404).also { unexpected.incrementAndGet() }
                        }
                }
                val rows = List(48) { index ->
                    val path = if (index != 0) "unselected-$index" else if (hls) "hls" else "progressive"
                    RadioStation("fling-$index", "Fling fixture $index", radio.url(server, path))
                }
                val diagnostics = PlaybackOutputEvidence()
                val catalog = CatalogFixture(rows, emptyList())
                withPlayback(radio, catalog, diagnostics) { scenario, engines ->
                    ui.text(rows.first().name)
                    tapStation(rows.first().name)
                    awaitEngine(engines, rows.first().id, PlaybackPhase.Playing)
                    awaitCondition { diagnostics.currentRendered >= 10 }
                    val initial = diagnostics.currentRendered
                    val revision = main { engines.single().state.value.selectionRevision }
                    val originalEngine = main { engines.single() }
                    if (adaptiveRotation) {
                        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                        awaitCondition { orientation(scenario) == Configuration.ORIENTATION_LANDSCAPE }
                        ui.awaitFullNowPlaying()
                        assertTrue(ui.nodes().any { it.viewIdResourceName == "dual-pane-layout" })
                        awaitCondition { diagnostics.currentRendered > initial }
                        Log.i("TuneScapeThemeInventory", "adaptive_rotation hls=$hls wide_rendered=${diagnostics.currentRendered}")
                    }
                    if (settings != null) {
                        val interactionTheme = settings.state.value.confirmed.theme
                        val engine = main { engines.single() }
                        val catalogCalls = catalog.popularOffsets.toList()
                        suspend fun settledSample(cycle: Int) {
                            delay(1_500)
                            val memory = Debug.MemoryInfo().also(Debug::getMemoryInfo)
                            Log.i("TuneScapeThemeInventory", "hls=$hls cycle=$cycle pss_kib=${memory.totalPss}" +
                                " graphics_kib=${memory.getMemoryStat("summary.graphics")}" +
                                " threads=${File("/proc/self/task").list()?.size} fds=${File("/proc/self/fd").list()?.size}" +
                                " engines=${main { engines.size }} rendered=${diagnostics.currentRendered}" +
                                " progressive=${progressive.get()} manifests=${manifests.get()} segments=${segments.get()}" +
                                " catalog=${catalog.popularOffsets.size} active_calls=${radio.started.size - radio.finished.size}")
                            assertSame(engine, main { engines.single() })
                            assertEquals(catalogCalls, catalog.popularOffsets.toList())
                            assertEquals(0, unexpected.get())
                        }
                        if (themeCycles > 1) settledSample(0)
                        repeat(themeCycles) { cycle ->
                            for (choice in ThemeId.entries) {
                                settings.selectTheme(choice)
                                withTimeout(10_000) { settings.state.first { it.confirmed.theme == choice } }
                                awaitEngine(engines, rows.first().id, PlaybackPhase.Playing)
                                assertEquals(revision, main { engines.single().state.value.selectionRevision })
                                delay(120)
                            }
                            if (themeCycles > 1) settledSample(cycle + 1)
                        }
                        settings.selectTheme(interactionTheme)
                        withTimeout(10_000) { settings.state.first { it.confirmed.theme == interactionTheme } }
                    }
                    // A landscape catalog exposes fewer vertical rows per gesture than a portrait list.
                    repeat(if (adaptiveRotation) 14 else 5) {
                        refreshPlayerViewport()
                        val viewport = checkNotNull(ui.nodes().filter { node -> node.isScrollable &&
                            (!adaptiveRotation || generateSequence(node) { it.parent }
                                .any { it.viewIdResourceName == "catalog-pane" }) }
                            .map { Rect().also(it::getBoundsInScreen) }.maxByOrNull(Rect::height))
                        val x = viewport.left + viewport.width() / 3
                        val from = viewport.bottom - viewport.height() / 5
                        val to = viewport.top + viewport.height() / 5
                        shell("input swipe $x $from $x $to 145")
                    }
                    if (adaptiveRotation) Log.i("TuneScapeThemeInventory", "adaptive_rotation hls=$hls scroll_rows=" +
                        ui.nodes().mapNotNull { it.text?.toString()?.removePrefix("Fling fixture ")?.toIntOrNull() }.toList())
                    awaitCondition {
                        refreshPlayerViewport()
                        ui.nodes().any { node ->
                            node.text?.toString()?.removePrefix("Fling fixture ")?.toIntOrNull()?.let { it >= 12 } == true
                        } && diagnostics.currentRendered > initial + 25
                    }
                    awaitEngine(engines, rows.first().id, PlaybackPhase.Playing)
                    assertEquals(1, main { engines.size })
                    if (adaptiveRotation) {
                        val before = diagnostics.currentRendered
                        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
                        awaitCondition { orientation(scenario) == Configuration.ORIENTATION_PORTRAIT }
                        ui.await {
                            refreshPlayerViewport()
                            ui.nodes().any { it.viewIdResourceName == "mini-player" } && ui.nodes().any { node ->
                                node.text?.toString()?.removePrefix("Fling fixture ")?.toIntOrNull()?.let { it >= 12 } == true
                            }
                        }
                        awaitCondition { diagnostics.currentRendered > before }
                        assertSame(originalEngine, main { engines.single() })
                        Log.i("TuneScapeThemeInventory", "adaptive_rotation hls=$hls compact_rendered=${diagnostics.currentRendered}")
                    }
                    assertEquals(revision, main { engines.single().state.value.selectionRevision })
                    assertEquals(0, unexpected.get())
                    if (hls) {
                        assertTrue(manifests.get() >= 1 && segments.get() >= 1)
                    } else {
                        assertEquals(1, progressive.get())
                        assertEquals(1, server.requestCount)
                    }
                }
            }
        }
    }

    @Test
    fun playbackSurvivesScrollingPastTheStationWindowAndEvictingTheSelectedRow() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("catalogEviction") == "true")
        val directory = File(app.noBackupFilesDir, "favorites-eviction-${UUID.randomUUID()}").apply { check(mkdir()) }
        val favorites = SqliteFavoritesRepository(app, databaseFile = { File(directory, FAVORITES_DATABASE_NAME) })
        try {
            runCatalogEviction(favorites)
        } finally {
            favorites.close()
            check(directory.deleteRecursively())
        }
    }

    private suspend fun runCatalogEviction(favorites: FavoritesRepository) {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.enqueue(toneResponse(false, copies = 48))
            val seed = RadioStation("window-0", "Window fixture 0", radio.url(server, "selected"))
            val base = CatalogFixture(listOf(seed), emptyList())
            val offsets = CopyOnWriteArrayList<Int>()
            val repository = object : StationRepository by base {
                override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
                    check(query == StationQuery.Popular && limit == 50 && offset in 0..600)
                    offsets.add(offset)
                    val count = if (offset == 600) 6 else limit
                    val rows = (offset until offset + count).map {
                        seed.copy(id = "window-$it", name = "Window fixture $it")
                    }
                    return StationPage(rows, offset, limit, count, 0, 0)
                }
            }
            withPlayback(radio, repository, PlaybackOutputEvidence(), favorites = favorites) { _, engines ->
                ui.text(seed.name)
                clickRowControl(seed.name, "Play")
                awaitEngine(engines, seed.id, PlaybackPhase.Playing)
                fun inViewport() = ui.nodes().mapNotNull { it.text?.toString() }
                    .filter { it.startsWith("Window fixture ") }.toList()
                var gestures = 0
                var unchanged = 0
                while (!ui.visible("Continue") && gestures < 170) {
                    val before = inViewport()
                    val lastOffset = offsets.last()
                    val viewport = checkNotNull(ui.nodes().filter(AccessibilityNodeInfo::isScrollable)
                        .map { it to Rect().also(it::getBoundsInScreen) }.maxByOrNull { it.second.height() }) {
                        "Missing scrollable station list after remote offset $lastOffset"
                    }
                    val (node, bounds) = viewport
                    if (unchanged % 2 == 0 || !node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                        val x = bounds.centerX()
                        val from = bounds.bottom - bounds.height() / 8
                        val to = bounds.top + bounds.height() / 8
                        shell("input swipe $x $from $x $to 270")
                    }
                    val advanced = withTimeoutOrNull(1_500) {
                        while (!ui.visible("Continue") && inViewport() == before && offsets.last() == lastOffset) delay(45)
                        true
                    } == true
                    unchanged = if (advanced) 0 else unchanged + 1
                    gestures++
                    check(unchanged < 4) {
                        "No catalog progress after $gestures gestures, offsets=$offsets, rows=${inViewport()}"
                    }
                }
                ui.text("Continue")
                assertEquals((0..550 step 50).toList(), offsets.toList())
                ui.click("Continue")
                ui.text("Window fixture 600")
                assertTrue(ui.visible(seed.name)) // The Mini Player retains the selected identity.
                awaitEngine(engines, seed.id, PlaybackPhase.Playing)
                assertEquals(1, server.requestCount)
                assertEquals((0..600 step 50).toList(), offsets.toList())
                openNowPlaying(ui)
                ui.text(seed.name)
                ui.click("Add to favorites")
                awaitCondition { favorites.state.value.collection.ids == setOf(seed.id) }
                ui.click("Close Now Playing")
                refreshPlayerViewport()
                ui.text("Window fixture 600")
                assertEquals((0..600 step 50).toList(), offsets.toList())
                assertEquals(1, server.requestCount)
                ui.click("Stop")
                awaitCondition { notifications().isEmpty() }
                ui.await { !ui.visible(seed.name) }
                Log.i("TuneScapePaginationStress",
                    "pages=${offsets.size} gestures=$gestures selectedReleased=true savedAfterEviction=true")
            }
        }
    }

    private suspend fun withPlayback(
        radio: ControlledRadio,
        repository: StationRepository,
        diagnostics: PlaybackOutputEvidence,
        artwork: StationArtworkStore? = null,
        favorites: FavoritesRepository? = null,
        run: suspend (ActivityScenario<MainActivity>, List<ExoPlayerPlaybackEngine>) -> Unit,
    ) {
        val engines = mutableListOf<ExoPlayerPlaybackEngine>()
        main {
            app.stationRepositoryForTest = repository
            app.stationArtworkForTest = artwork
            app.favoritesRepositoryForTest = favorites
            app.engineForTest = {
                val policy = StreamNetworkPolicy()
                ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also {
                    it.addDiagnostics(diagnostics)
                    engines.add(it)
                }
            }
        }
        try {
            shell("cmd statusbar collapse")
            ActivityScenario.launch(MainActivity::class.java).use { run(it, engines) }
        } finally {
            main {
                app.stationRepositoryForTest = null
                app.stationArtworkForTest = null
                app.favoritesRepositoryForTest = null
                app.engineForTest = null
                app.stopService(Intent(app, PlaybackSessionService::class.java))
            }
            awaitCondition { main { engines.all { it.state.value.failure?.kind == PlaybackFailure.Kind.Released } } }
        }
    }

    private suspend fun awaitEngine(engines: List<ExoPlayerPlaybackEngine>, id: String, phase: PlaybackPhase) {
        awaitCondition { main { engines.lastOrNull()?.state?.value?.let { it.station?.id == id && it.phase == phase } == true } }
    }

    private fun notifications() = app.getSystemService(NotificationManager::class.java).activeNotifications
    private fun orientation(scenario: ActivityScenario<MainActivity>): Int {
        var observed = Configuration.ORIENTATION_UNDEFINED
        scenario.onActivity { observed = it.resources.configuration.orientation }
        return observed
    }

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
        .bufferedReader().use { it.readText() }

    private fun clickRowControl(station: String, control: String) = ui.clickRowControl(station, control)

    private fun toneResponse(
        aac: Boolean,
        delayMs: Long = 0,
        title: String? = null,
        copies: Int = 16,
        icyTitles: Map<Int, String> = emptyMap(),
        icyInterval: Int = 8_192,
    ): MockResponse {
        val audio = instrumentation.context.assets.open(if (aac) "radio-tone.aac" else "radio-tone.mp3")
            .use { it.readBytes() }
        val response = MockResponse.Builder().addHeader("Content-Type", if (aac) "audio/aac" else "audio/mpeg")
        val body = Buffer()
        if (title == null && icyTitles.isEmpty()) repeat(copies) { body.write(audio) } else {
            val interval = if (icyTitles.isEmpty()) 2_048 else icyInterval
            val bytes = ByteArray(audio.size * copies) { audio[it % audio.size] }
            var start = 0
            while (start + interval <= bytes.size) {
                body.write(bytes, start, interval)
                val current = if (icyTitles.isEmpty() && start == 0) title else icyTitles[start / interval]
                if (current == null) body.writeByte(0) else {
                    val metadata = "StreamTitle='$current';".encodeToByteArray()
                    val units = (metadata.size + 15) / 16
                    body.writeByte(units).write(metadata.copyOf(units * 16))
                }
                start += interval
            }
            body.write(bytes, start, bytes.size - start)
            response.addHeader("icy-metaint", interval.toString())
            if (icyTitles.isNotEmpty()) response.addHeader("icy-name", "Studio broadcast")
                .addHeader("icy-genre", "news").addHeader("icy-br", "128")
        }
        return response.body(body).bodyDelay(delayMs, TimeUnit.MILLISECONDS)
            .throttleBody(4_096, 170, TimeUnit.MILLISECONDS).build()
    }

    private val evidenceEnabled get() = InstrumentationRegistry.getArguments().getString("playbackEvidence") == "true"
    private val nowEvidenceEnabled get() = InstrumentationRegistry.getArguments().getString("nowPlayingEvidence") == "true"

    private fun captureNow(name: String) {
        if (nowEvidenceEnabled) ui.capture(name, "stage-1g")
    }

    private fun clickPlayerControl(label: String) {
        refreshPlayerViewport()
        if (ui.nodes().none { it.contentDescription == label && it.isEnabled }) ui.scrollForward()
        refreshPlayerViewport()
        ui.click(label)
    }

    private fun hasArtworkColor(color: Int): Boolean {
        val image = automation.takeScreenshot() ?: return false
        return try {
            (image.height / 4 until image.height * 3 / 4 step 4).any { image.getPixel(image.width / 2, it) == color }
        } finally {
            image.recycle()
        }
    }

    @Suppress("DEPRECATION")
    private fun notificationTitle(): String? {
        val token = notifications().firstNotNullOfOrNull {
            it.notification.extras.getParcelable<android.media.session.MediaSession.Token>(
                android.app.Notification.EXTRA_MEDIA_SESSION,
            )
        } ?: return null
        return android.media.session.MediaController(app, token).metadata
            ?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
    }

    private fun capture(name: String) {
        if (evidenceEnabled) ui.capture(name, "stage-1f5b")
    }

    private fun evidence(message: String) {
        if (evidenceEnabled) Log.i("TuneScapePlaybackUi", message)
    }

    private fun resources() = "pss_kib=${Debug.getPss()} fds=${File("/proc/self/fd").list()?.size}" +
        " threads=${File("/proc/self/task").list()?.size}"

    private fun playbackOwner(scenario: ActivityScenario<MainActivity>): PlaybackViewModel {
        lateinit var owner: PlaybackViewModel
        scenario.onActivity { owner = ViewModelProvider.create(it)[PlaybackViewModel::class] }
        return owner
    }

    private fun stressSample(
        phase: String,
        requests: Int,
        finished: Int,
        playback: PlaybackOutputEvidence,
        artwork: StationArtworkStore,
    ) {
        Log.i("TuneScapeNowStress", "phase=$phase ${resources()} stream_requests=$requests stream_finished=$finished" +
            " advancing=${playback.advancing.get()} rendered=${playback.rendered.get() + playback.currentRendered}" +
            " artwork_requests=${artwork.stats().requests} artwork_cancelled=${artwork.stats().queue.cancelled}")
    }

    private suspend fun awaitCondition(condition: suspend () -> Boolean) = withTimeout(12_000) {
        while (!condition()) delay(50)
    }

    private suspend fun <T> main(block: () -> T) = withContext(Dispatchers.Main) { block() }

    private class CatalogFixture(
        private val popular: List<RadioStation>,
        private val search: List<RadioStation>,
        private val next: List<RadioStation> = emptyList(),
    ) : FixtureStationRepository {
        val popularOffsets = java.util.concurrent.CopyOnWriteArrayList<Int>()
        override suspend fun getPopularStations(limit: Int, offset: Int): List<RadioStation> {
            popularOffsets += offset
            return if (offset == 0) popular else next
        }
        override suspend fun searchStations(query: String, limit: Int, offset: Int) = search
        override suspend fun getCountries() = listOf(Country("PL", "Poland"))
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = search
        override suspend fun getTags() = listOf(StationTag("jazz"))
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = search
    }
}

internal fun refreshPlayerViewport() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
    }
}

internal fun SearchUiDriver.clickRowControl(station: String, control: String) {
    try {
        await {
            refreshPlayerViewport()
            val current = nodes().toList()
            val label = current.firstOrNull { it.text?.toString() == station } ?: return@await false
            val bounds = Rect().also(label::getBoundsInScreen)
            val candidate = current.firstOrNull {
                it.isEnabled && it.contentDescription?.toString() == control &&
                    Rect().also(it::getBoundsInScreen).let { rect ->
                        rect.top <= bounds.centerY() && rect.bottom >= bounds.centerY()
                    }
            }
            candidate?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    } catch (failure: IllegalStateException) {
        refreshPlayerViewport()
        val candidates = nodes().filter {
            it.text?.toString() == station || it.contentDescription?.toString() == control
        }.map { node ->
            "${node.text}/${node.contentDescription}/${Rect().also(node::getBoundsInScreen)}" +
                "/enabled=${node.isEnabled}/clickable=${node.isClickable}"
        }.toList()
        throw IllegalStateException("Cannot click $control for $station. Candidates: $candidates", failure)
    }
}

internal suspend fun recreateWhilePlaying() {
    val monitor = ActivityLifecycleMonitorRegistry.getInstance()
    val resumed = CompletableDeferred<Unit>()
    val callback = withContext(Dispatchers.Main) {
        val previous = monitor.getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().single()
        ActivityLifecycleCallback { activity, stage ->
            if (stage == Stage.RESUMED && activity is MainActivity && activity !== previous) resumed.complete(Unit)
        }.also {
            monitor.addLifecycleCallback(it)
            previous.recreate()
        }
    }
    try {
        // The animated waveform can keep the main queue busy during ActivityScenario.recreate().
        withTimeout(12_000) { resumed.await() }
    } finally {
        withContext(Dispatchers.Main) { monitor.removeLifecycleCallback(callback) }
    }
}

internal fun SearchUiDriver.fullNowPlayingVisible() =
    visible("Now Playing") && (nodes().any { it.contentDescription?.toString() == "Close Now Playing" } ||
        (nodes().any { it.viewIdResourceName == "dual-pane-layout" } &&
            nodes().any { it.viewIdResourceName == "now-playing" } &&
            nodes().any { it.viewIdResourceName == "catalog-pane" } &&
            nodes().none { it.viewIdResourceName == "mini-player" }))

internal fun SearchUiDriver.awaitFullNowPlaying() = await {
    refreshPlayerViewport()
    fullNowPlayingVisible()
}

internal fun openNowPlaying(ui: SearchUiDriver) {
    ui.await {
        refreshPlayerViewport()
        ui.nodes().firstOrNull { node -> node.isEnabled && node.actionList.any {
            it.id == AccessibilityNodeInfo.ACTION_CLICK && it.label == "Open Now Playing"
        } }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }
    refreshPlayerViewport()
    ui.awaitFullNowPlaying()
}

@OptIn(markerClass = [UnstableApi::class])
internal class PlaybackOutputEvidence : AnalyticsListener {
    val advancing = AtomicInteger()
    val rendered = AtomicInteger()
    @Volatile private var currentCounters: DecoderCounters? = null
    val currentRendered: Int get() = currentCounters?.let { it.ensureUpdated(); it.renderedOutputBufferCount } ?: 0
    @Volatile var format: String? = null
        private set

    override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
        advancing.incrementAndGet()
    }

    override fun onAudioEnabled(eventTime: AnalyticsListener.EventTime, decoderCounters: DecoderCounters) {
        currentCounters = decoderCounters
    }

    override fun onAudioInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
    ) {
        this.format = format.sampleMimeType
    }

    override fun onAudioDisabled(eventTime: AnalyticsListener.EventTime, counters: DecoderCounters) {
        counters.ensureUpdated()
        if (currentCounters === counters) currentCounters = null
        rendered.addAndGet(counters.renderedOutputBufferCount)
    }
}
