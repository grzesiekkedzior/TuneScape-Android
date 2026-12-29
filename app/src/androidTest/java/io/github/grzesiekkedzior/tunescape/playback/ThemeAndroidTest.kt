package io.github.grzesiekkedzior.tunescape.playback

import android.app.NotificationManager
import io.github.grzesiekkedzior.tunescape.data.updates.Release
import io.github.grzesiekkedzior.tunescape.data.updates.UpdateCoordinator
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.PowerManager
import android.os.StrictMode
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.FrameMetrics
import android.view.Window
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.memorySettings
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.favorites.FAVORITES_DATABASE_NAME
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.data.favorites.SqliteFavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.remote.CatalogSocketFixture
import io.github.grzesiekkedzior.tunescape.data.remote.MIRROR_A
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.fixtureStationPage
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsRepository
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsSource
import io.github.grzesiekkedzior.tunescape.data.settings.SharedPreferencesSettingsStorage
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsStorage
import io.github.grzesiekkedzior.tunescape.data.settings.restored
import io.github.grzesiekkedzior.tunescape.data.settings.settled
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import io.github.grzesiekkedzior.tunescape.ui.reveal
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackViewModel
import io.github.grzesiekkedzior.tunescape.ui.settings.label
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemePalettes
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.Assert.*
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

@OptIn(markerClass = [UnstableApi::class])
class ThemeAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = SearchUiDriver()
    private val app = ui.app
    private val evidence get() = InstrumentationRegistry.getArguments().getString("themeEvidence") == "true"
    private val settingsEvidence get() = InstrumentationRegistry.getArguments().getString("settingsEvidence") == "true"
    private val settingsScope = CoroutineScope(SupervisorJob())

    @Before
    fun isolateSettings() {
        app.settingsRepositoryForTest = memorySettings(settingsScope)
    }

    @After
    fun releaseSettings() {
        app.settingsRepositoryForTest = null
        settingsScope.cancel()
    }

    @Test
    fun updateSaveErrorsExplainRestartAndAllowRetry() = runBlocking<Unit> {
        val writes = AtomicInteger()
        val updates = UpdateCoordinator(
            CoroutineScope(settingsScope.coroutineContext + Dispatchers.Main.immediate),
            { null }, { _, _ -> writes.incrementAndGet() % 2 == 0 }, { null },
        )
        app.testUpdates = updates
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                ui.click("Settings")
                ui.await {
                    if (!ui.visible("About")) scrollSettings(ui.nodes().toList(), AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    ui.visible("About")
                }
                ui.click("About")
                ui.await {
                    if (!ui.visible("Updates")) scrollSettings(ui.nodes().toList(), AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    ui.visible("Updates")
                }
                ui.click("Updates")
                ui.click("Automatic update checks")
                ui.text("Retry saving")
                assertEquals(true, updates.state.value.unsavedAutomatic)
                ui.capture("enable-failed", "stage-1o2a")
                ui.click("Retry saving")
                ui.await { updates.state.value.confirmedAutomatic }
                ui.click("Automatic update checks")
                ui.text("Retry saving")
                scenario.recreate()
                ui.text("Retry saving")
                assertEquals(false, updates.state.value.unsavedAutomatic)
                ui.capture("disable-failed", "stage-1o2a")
                ui.click("Retry saving")
                ui.await { !updates.state.value.confirmedAutomatic && !updates.state.value.saving }
                assertNull(updates.state.value.unsavedAutomatic)
            }
        } finally {
            app.testUpdates = null
        }
    }

    @Test
    fun updateChecksKeepPlaybackAndSurviveRecreation() = runBlocking<Unit> {
        val gate = CompletableDeferred<Unit>()
        val count = AtomicInteger()
        val updates = UpdateCoordinator(
            CoroutineScope(settingsScope.coroutineContext + Dispatchers.Main.immediate),
            { null }, { _, _ -> true }, {
                when (count.incrementAndGet()) {
                    1, 4 -> {
                        gate.await()
                        Release("v1.1.0", "TuneScape", "Improved station search and playback controls.")
                    }
                    2 -> Release("1.0.0", null, "")
                    else -> null
                }
            },
        )
        app.testUpdates = updates
        try {
            withFixture { fixture, scenario ->
                fixture.server.enqueue(tone("Studio opening", copies = 110, nextTitle = "Studio live session"))
                ui.text(fixture.station.name)
                awaitFavoriteHeart()
                ui.click("Play")
                await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
                val revision = fixture.snapshot()?.selectionRevision
                val owner = playbackOwner(scenario)
                ui.click("Settings")
                ui.await {
                    if (!ui.visible("About")) scrollSettings(ui.nodes().toList(), AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    ui.visible("About")
                }
                ui.click("About")
                ui.await {
                    if (!ui.visible("Updates")) scrollSettings(ui.nodes().toList(), AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    ui.visible("Updates")
                }
                ui.click("Updates")
                ui.text("Automatic update checks")
                ui.capture("settings", "stage-1n")
                assertFalse(updates.state.value.automatic)
                assertEquals(0, count.get())
                ui.click("Check for updates")
                ui.text("Checking for updates…")
                if (InstrumentationRegistry.getArguments().getString("updateLayoutEvidence") != "true") {
                    scenario.recreate()
                    ui.text("Checking for updates…")
                }
                gate.complete(Unit)
                ui.text("Skip version")
                ui.capture("available", "stage-1n")
                assertEquals(1, count.get())
                ui.click("Skip version")
                ui.click("Check for updates")
                ui.text("You are up to date.")
                ui.capture("current", "stage-1n")
                ui.click("Close")
                ui.click("Check for updates")
                ui.text("Unable to check for updates.")
                ui.capture("failure", "stage-1n")
                ui.click("Close")
                ui.click("Check for updates")
                ui.text("Download")
                ui.capture("playback", "stage-1n")
                ui.click("Later")
                assertEquals(revision, fixture.snapshot()?.selectionRevision)
                assertEquals(PlaybackPhase.Playing, fixture.snapshot()?.phase)
                assertEquals(owner, playbackOwner(scenario))
                assertEquals(4, count.get())
            }
        } finally {
            app.testUpdates = null
        }
    }

    @Test
    fun aboutKeepsPlaybackAndReadsOfflineDocuments() = runBlocking<Unit> {
        withFixture { fixture, scenario ->
            fixture.server.enqueue(tone("Studio opening", copies = 110, nextTitle = "Studio live session"))
            ui.text(fixture.station.name)
            awaitFavoriteHeart()
            ui.click("Play")
            await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
            val owner = playbackOwner(scenario)
            val revision = fixture.snapshot()?.selectionRevision
            ui.click("Settings")
            ui.await {
                if (!ui.visible("About")) scrollSettings(ui.nodes().toList(), AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                ui.visible("About")
            }
            ui.click("About")
            ui.text("Version " + io.github.grzesiekkedzior.tunescape.BuildConfig.VERSION_NAME)
            ui.capture("about", "stage-1m")
            ui.click("License")
            ui.await { ui.nodes().any { it.text?.contains("GNU GENERAL PUBLIC LICENSE") == true } }
            ui.capture("license", "stage-1m")
            shell("input keyevent KEYCODE_BACK")
            ui.click("Third-party licenses")
            ui.text("credits.txt")
            ui.capture("notices", "stage-1m")
            shell("input keyevent KEYCODE_BACK")
            ui.click("Privacy")
            ui.await { ui.nodes().any { it.text?.contains("Radio Browser") == true } }
            ui.capture("privacy", "stage-1m")
            scenario.recreate()
            ui.await { ui.nodes().any { it.text?.contains("Radio Browser") == true } }
            ui.click("Back")
            ui.click("Back")
            ui.text("About")
            assertEquals(revision, fixture.snapshot()?.selectionRevision)
            assertEquals(PlaybackPhase.Playing, fixture.snapshot()?.phase)
            assertEquals(owner, playbackOwner(scenario))
        }
    }
    @Test
    fun durableRapidChangesKeepPlaybackCatalogArtworkAndFavoritesOnTheirOriginalOwners() = runBlocking<Unit> {
        val name = if (settingsEvidence) DEVICE_SETTINGS_FIXTURE else "stage1i2_stress_${UUID.randomUUID()}"
        val storage = TimedThemeStorage(SharedPreferencesSettingsStorage(app, name))
        val settings = SettingsRepository(storage, settingsScope)
        app.settingsRepositoryForTest = settings
        try {
            withOriginalNightMode {
                setNightMode(false)
                val strict = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) observeMainDiskIo() else null
                try {
                    withFixture { fixture, scenario -> exerciseDurableThemes(fixture, scenario, settings, storage) }
                    instrumentation.waitForIdleSync()
                    strict?.let { assertTrue("Main-looper disk I/O: ${it.violations}", it.violations.isEmpty()) }
                } finally {
                    strict?.let { instrumentation.runOnMainSync { StrictMode.setThreadPolicy(it.original) } }
                }
            }
        } finally {
            if (!settingsEvidence) app.deleteSharedPreferences(name)
        }
    }

    private suspend fun exerciseDurableThemes(
        fixture: ThemeFixture,
        scenario: ActivityScenario<MainActivity>,
        settings: SettingsRepository,
        storage: TimedThemeStorage,
    ) {
        fixture.server.enqueue(tone("Studio opening", copies = 110, nextTitle = "Studio live session"))
        ui.text(fixture.station.name)
        awaitFavoriteHeart()
        ui.click("Play")
        await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
        miniTitle("Studio live session")
        val owner = playbackOwner(scenario)
        val revision = fixture.snapshot()?.selectionRevision
        val engine = fixture.engines.single()
        ui.click("Favorites")
        ui.text(fixture.station.name)
        openNowPlaying(ui)
        ui.text("Studio live session")
        val initialControls = playbackControlBounds()
        closeNowPlaying()
        await { fixture.artwork.stats().requests >= 2 }
        val artworkRequests = fixture.artwork.stats().requests
        val catalogCalls = fixture.catalogCalls.toList()
        val favorites = fixture.store.state.value.collection.stations.map { it.id }
        val bytes = withContext(Dispatchers.IO) { fixture.file.readBytes() }
        fixture.sample("settings-before", 0)
        ui.click("Settings")
        var selections = 0
        for (choice in ThemeId.entries) {
            select(choice, verifyChecked = true)
            assertEquals(choice, settings.settled().confirmed.theme)
            if (choice in listOf(ThemeId.Dark, ThemeId.Nordic, ThemeId.Ivory, ThemeId.System)) {
                captureSettings("settings-${choice.id}")
            }
            selections++
        }
        val gate = PreferenceWriteGate()
        storage.gate = gate
        val previousWrites = storage.durations.size
        try {
            settings.selectTheme(ThemeId.Classic)
            selections++
            assertTrue(gate.started.await(10, TimeUnit.SECONDS))
            repeat(22) { index ->
                settings.selectTheme(ThemeId.entries[index % ThemeId.entries.size])
                selections++
            }
            settings.selectTheme(ThemeId.Nordic)
            selections++
            assertEquals(ThemeId.Nordic, settings.state.value.pendingTheme)
            assertEquals(ThemeId.entries.last(), settings.state.value.confirmed.theme)
            ui.click("Favorites")
            ui.text(fixture.station.name)
            scenario.recreate()
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertPalette(ThemeId.Nordic)
            assertEquals(ThemeId.Nordic, settings.state.value.pendingTheme)
            assertSame(settings, app.settingsRepository)
        } finally {
            gate.released.countDown()
        }
        assertEquals(ThemeId.entries.size + 24, selections)
        assertEquals(ThemeId.Nordic, settings.settled().confirmed.theme)
        assertEquals(2, storage.durations.size - previousWrites)
        assertEquals(1, storage.peak.get())
        assertSame(fixture.store, app.favoritesRepository)
        assertSame(owner, playbackOwner(scenario))
        assertSame(engine, fixture.engines.single())
        assertEquals(revision, fixture.snapshot()?.selectionRevision)
        assertEquals(PlaybackPhase.Playing, fixture.snapshot()?.phase)
        assertEquals(1, fixture.server.requestCount)
        assertEquals(1, fixture.radio.started.size)
        assertTrue(fixture.radio.finished.isEmpty())
        assertEquals(artworkRequests, fixture.artwork.stats().requests)
        assertEquals(catalogCalls, fixture.catalogCalls.toList())
        assertEquals(favorites, fixture.store.state.value.collection.stations.map { it.id })
        assertArrayEquals(bytes, withContext(Dispatchers.IO) { fixture.file.readBytes() })
        openNowPlaying(ui)
        ui.text("Studio live session")
        assertPalette(ThemeId.Nordic)
        assertEquals(initialControls, playbackControlBounds())
        Log.i("TuneScapeSettingsProbe", "selections=$selections settings_owners=1 active_peak=${storage.peak.get()}" +
            " queued_peak=1 writes=${storage.durations.size} commit_us=${storage.durations.joinToString(",")}" +
            " read_us=${storage.readMicros} saved=nordic pid=${Process.myPid()}")
        fixture.sample("settings-after", selections)
        ui.click("Stop")
        await { fixture.notifications().isEmpty() && fixture.radio.finished.isNotEmpty() }
    }

    @Test
    fun failedThemeSaveRestoresTheConfirmedPaletteAndShowsAccessibleFeedback() = runBlocking {
        val settings = SettingsRepository(object : SettingsStorage {
            override fun readThemeValue() = ThemeId.Dark.id
            override fun commitTheme(id: String) = false
            override fun readInteractionValue() = null
            override fun commitInteraction(id: String) = false
            override fun readArtworkValue() = null
            override fun commitArtwork(enabled: Boolean) = false
        }, settingsScope)
        app.settingsRepositoryForTest = settings
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.click("Settings")
            clickSelector(expanded = false)
            chooseExpanded(ThemeId.Ivory)
            ui.text(app.getString(R.string.theme_save_failed))
            val saved = settings.settled()
            assertTrue(saved.saveFailed)
            assertEquals(ThemeId.Dark, saved.selectedTheme)
            assertPalette(ThemeId.Dark)
            captureSettings("save-failed")
        }
    }

    @Test
    fun isolatedThemeAndFavoritesSurviveHostControlledProcessBoundaries() = runBlocking<Unit> {
        val args = InstrumentationRegistry.getArguments()
        val action = args.getString("settingsDevice")
        assumeTrue(action == "seed" || action == "restore")
        val choice = ThemeId.entries.single { it.id == args.getString("settingsTheme") }
        val darkSystem = args.getString("settingsNight") == "yes"
        val inventory = args.getString("settingsInventory") == "true"
        val fixtureId = "${choice.id}-${if (darkSystem) "dark" else "light"}"
        val preferenceName = if (inventory) "stage1i2d5-$fixtureId-device-fixture" else when (choice) {
            ThemeId.LastSignal -> "stage1i2d4_device_fixture"
            ThemeId.Odyssey -> "stage1i2d3_device_fixture"
            ThemeId.Phosphor, ThemeId.Amber -> "stage1i2d2_${choice.id}_device_fixture"
            else -> DEVICE_SETTINGS_FIXTURE
        }
        val settings = SettingsRepository(SharedPreferencesSettingsStorage(app, preferenceName), settingsScope)
        app.settingsRepositoryForTest = settings
        app.engineForTest = { error("Restoring a preference must not start audio") }
        val directory = withContext(Dispatchers.IO) {
            val name = if (inventory) "stage1i2d5-$fixtureId-device-fixture" else when (choice) {
                ThemeId.LastSignal -> "stage1i2d4-device-fixture"
                ThemeId.Odyssey -> "stage1i2d3-device-fixture"
                ThemeId.Phosphor, ThemeId.Amber -> "stage1i2d2-${choice.id}-device-fixture"
                else -> "stage1i2-device-fixture"
            }
            File(app.noBackupFilesDir, name).apply { check(isDirectory || mkdir()) }
        }
        val favorites = SqliteFavoritesRepository(app, databaseFile = { File(directory, FAVORITES_DATABASE_NAME) })
        val station = RadioStation("stage1i2-restart", "Saved studio before restart", "https://radio.example.org/live")
        app.favoritesRepositoryForTest = favorites
        try {
            val restored = settings.restored()
            if (action == "seed") {
                favorites.load()
                assertEquals(FavoriteResult.Applied, favorites.add(station))
            } else {
                assertEquals(SettingsSource.Stored, restored.source)
                assertEquals(choice, restored.confirmed.theme)
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                ui.click("Settings")
                if (inventory && action == "seed" && restored.confirmed.theme == choice &&
                    restored.source != SettingsSource.Stored) {
                    // Persist the default choice through the same user-facing selector.
                    select(ThemeId.Classic, verifyChecked = true)
                    select(choice, darkSystem, verifyChecked = true)
                } else if (action == "seed" && restored.confirmed.theme != choice) {
                    select(choice, darkSystem, verifyChecked = true)
                } else {
                    assertPalette(choice, darkSystem)
                    clickSelector(expanded = false)
                    ui.await { themeOption(choice, clickable = false)?.let(::checked) == true }
                    clickSelector(expanded = true)
                    if (choice == ThemeId.System) ui.text(if (darkSystem) "Dark" else "Light")
                    val suffix = when {
                        choice != ThemeId.System -> ""
                        darkSystem -> "-dark"
                        else -> "-light"
                    }
                    if (action == "restore") captureSettings("restored-${choice.id}$suffix")
                }
                assertEquals(choice, settings.settled().confirmed.theme)
                ui.click("Favorites")
                ui.text(station.name)
                assertEquals(station, favorites.stationForPlayback(station.id))
                assertFalse(app.hasRetainedPlaybackSession)
            }
        } finally {
            app.favoritesRepositoryForTest = null
            app.engineForTest = null
            favorites.close()
        }
        if (action == "restore" && choice == ThemeId.Nordic) {
            withFixture { fixture, _ ->
                fixture.server.enqueue(tone("Studio opening", copies = 32, nextTitle = "Studio live session"))
                ui.text(fixture.station.name)
                ui.click("Play")
                await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
                openNowPlaying(ui)
                ui.text("Studio live session")
                assertPalette(choice)
                playbackControlBounds()
                captureSettings("restored-now-playing")
                ui.click("Stop")
                await { fixture.notifications().isEmpty() }
            }
        }
        Log.i("TuneScapeSettingsProbe", "action=$action theme=${choice.id} system_dark=$darkSystem" +
            " pid=${Process.myPid()} uptime_ms=${SystemClock.elapsedRealtime()} favorites=1")
    }

    private fun playbackControlBounds(): List<Rect> {
        var controls = emptyList<Rect>()
        ui.await {
            refreshPlayerViewport()
            controls = ui.nodes().filter { it.contentDescription in listOf("Pause", "Stop") }
                .map { Rect().also(it::getBoundsInScreen) }.toList()
            controls.size == 2 && controls.all { !it.isEmpty }
        }
        return controls
    }

    private fun captureSettings(name: String) {
        if (settingsEvidence) ui.capture(name, "stage-1i2")
    }

    private class PreferenceWriteGate {
        val started = CountDownLatch(1)
        val released = CountDownLatch(1)
    }

    private class TimedThemeStorage(private val delegate: SettingsStorage) : SettingsStorage {
        override fun readInteractionValue(): Any? = delegate.readInteractionValue()
        override fun commitInteraction(id: String) = delegate.commitInteraction(id)
        override fun readArtworkValue() = delegate.readArtworkValue()
        override fun commitArtwork(enabled: Boolean) = delegate.commitArtwork(enabled)
        val peak = AtomicInteger()
        val durations = CopyOnWriteArrayList<Long>()
        private val active = AtomicInteger()
        @Volatile var gate: PreferenceWriteGate? = null
        @Volatile var readMicros = 0L

        override fun readThemeValue(): Any? {
            val start = SystemClock.elapsedRealtimeNanos()
            return delegate.readThemeValue().also { readMicros = (SystemClock.elapsedRealtimeNanos() - start) / 1_000 }
        }

        override fun commitTheme(id: String): Boolean {
            val writers = active.incrementAndGet()
            peak.updateAndGet { maxOf(it, writers) }
            try {
                gate?.let {
                    gate = null
                    it.started.countDown()
                    check(it.released.await(30, TimeUnit.SECONDS))
                }
                val start = SystemClock.elapsedRealtimeNanos()
                return delegate.commitTheme(id).also {
                    durations += (SystemClock.elapsedRealtimeNanos() - start) / 1_000
                }
            } finally {
                active.decrementAndGet()
            }
        }
    }

    private companion object {
        const val DEVICE_SETTINGS_FIXTURE = "stage1i2_device_fixture"
    }

    @Test
    fun allThemeChoicesAreAccessibleAndSystemTracksTheAndroidConfiguration() {
        withOriginalNightMode {
            setNightMode(false)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                ui.click("Settings")
                assertPalette(ThemeId.Dark)
                for (choice in ThemeId.entries) select(choice, systemIsDark = false, verifyChecked = true)
                select(ThemeId.System, systemIsDark = false)
                ui.text("Light")
                assertBars(scenario, light = true)
                setNightMode(true)
                ui.text("Dark")
                assertPalette(ThemeId.System, systemIsDark = true)
                assertBars(scenario, light = false)
                scenario.recreate()
                assertPalette(ThemeId.System, systemIsDark = true)
                select(ThemeId.Ivory)
                setNightMode(false)
                awaitConfiguration(scenario) { it.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_NO }
                assertPalette(ThemeId.Ivory)
                ui.click("Favorites")
                ui.text("No favorite stations yet.")
                assertPalette(ThemeId.Ivory)
                capture("states", "empty-favorites")
            }
        }
    }

    @Test
    fun lightThemeStylesSearchLoadingEmptyAndErrorStates() = CatalogSocketFixture().use { fixture ->
        val mirror = fixture.server(MIRROR_A)
        mirror.enqueue(MockResponse(code = 503))
        val remote = fixture.repository(fixture.api(MIRROR_A))
        val finishSearch = CompletableDeferred<Unit>()
        app.stationRepositoryForTest = object : StationRepository by remote {
            override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
                if (query == StationQuery.ByName("outage")) return remote.getStationPage(query, limit, offset)
                if (query is StationQuery.ByName) finishSearch.await()
                return fixtureStationPage(emptyList(), limit, offset)
            }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                ui.click("Settings")
                select(ThemeId.Classic)
                ui.click("Discover")
                ui.replace("studio")
                ui.text("Searching stations…")
                assertPalette(ThemeId.Classic)
                capture("states", "loading-search")
                finishSearch.complete(Unit)
                ui.text("No stations found\nTry a different station name.")
                assertPalette(ThemeId.Classic)
                capture("states", "empty-search")
                ui.replace("outage")
                ui.text("The station directory is temporarily unavailable.")
                assertEquals(1, mirror.requestCount)
                assertPalette(ThemeId.Classic)
                capture("states", "error-search")
            }
        } finally {
            app.stationRepositoryForTest = null
        }
    }

    @Test
    fun themeSwitchesDuringConnectingPausedAndReconnectKeepThePlaybackOwner() = runBlocking {
        withFixture { fixture, scenario ->
            val first = CountDownLatch(1)
            val requests = AtomicInteger()
            fixture.server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (requests.incrementAndGet()) {
                    1 -> {
                        check(first.await(10, TimeUnit.SECONDS)) { "First theme switch did not finish" }
                        tone("Studio opening", copies = 32)
                    }
                    2 -> MockResponse.Builder().code(503).addHeader("Retry-After", "4").build()
                    else -> tone("Studio resumed", copies = 32)
                }
            }
            try {
                ui.text(fixture.station.name)
                ui.click("Play")
                await { fixture.snapshot()?.phase == PlaybackPhase.Connecting && fixture.server.requestCount == 1 }
                val owner = playbackOwner(scenario)
                val revision = fixture.snapshot()?.selectionRevision
                ui.click("Settings")
                select(ThemeId.Cyberpunk)
                assertEquals(PlaybackPhase.Connecting, fixture.snapshot()?.phase)
                assertEquals(1, fixture.server.requestCount)
                first.countDown()
                await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
                miniTitle("Studio opening")
                ui.click("Pause")
                await { fixture.snapshot()?.phase == PlaybackPhase.Paused }
                select(ThemeId.Ivory)
                assertEquals(PlaybackPhase.Paused, fixture.snapshot()?.phase)
                assertEquals(1, fixture.server.requestCount)
                clickSelector(expanded = false)
                ui.click("Resume")
                await { fixture.snapshot()?.failure?.httpStatus == 503 }
                chooseExpanded(ThemeId.Graphite)
                assertPalette(ThemeId.Graphite)
                assertEquals(2, fixture.server.requestCount)
                await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
                miniTitle("Studio resumed")
                assertEquals(3, fixture.server.requestCount)
                assertEquals(revision, fixture.snapshot()?.selectionRevision)
                assertSame(owner, playbackOwner(scenario))
                assertEquals(1, fixture.engines.size)
                assertTrue(fixture.notifications().isNotEmpty())
                ui.click("Stop")
                await { fixture.notifications().isEmpty() }
            } finally {
                first.countDown()
            }
        }
    }

    @Test
    fun continuousPlaybackAcrossTwentyFourThemeSelectionsAndNativeCaptures() = runBlocking {
        assumeTrue(evidence)
        val night = nightMode()
        val font = shell("settings get system font_scale").trim()
        try {
            setNightMode(false)
            withFixture { fixture, scenario ->
                fixture.server.enqueue(tone("Studio opening", copies = 110, nextTitle = "Studio live session"))
                ui.text(fixture.station.name)
                awaitFavoriteHeart()
                ui.click("Play")
                await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
                miniTitle("Studio opening")
                ui.replace("studio")
                ui.text("Search results")
                ui.text(fixture.station.name)
                awaitFavoriteHeart()
                ui.replace("")
                ui.text("Popular stations")
                ui.click("Favorites")
                ui.text(fixture.station.name)
                openNowPlaying(ui)
                ui.text("Studio live session")
                closeNowPlaying()
                val owner = playbackOwner(scenario)
                val revision = fixture.snapshot()?.selectionRevision
                await { fixture.artwork.stats().requests >= 2 }
                val artworkRequests = fixture.artwork.stats().requests
                val catalogCalls = fixture.catalogCalls.toList()
                val order = fixture.store.state.value.collection.stations.map { it.id }
                val stored = withContext(Dispatchers.IO) { fixture.file.readBytes() }
                val strict = observeMainDiskIo()
                try {
                    fixture.sample("before", 0)
                    var selections = 0
                    repeat(3) { cycle ->
                        for (choice in ThemeId.entries) {
                            ui.click("Settings")
                            val systemDark = cycle != 0
                            select(choice, systemDark)
                            selections++
                            if (cycle == 0) {
                                recordSurfaces(choice, false, fixture)
                                if (choice == ThemeId.System) {
                                    setNightMode(true)
                                    assertPalette(choice, true)
                                    recordSurfaces(choice, true, fixture)
                                }
                            } else {
                                ui.click("Favorites")
                                ui.text(fixture.station.name)
                                openNowPlaying(ui)
                                ui.text("Studio live session")
                                closeNowPlaying()
                            }
                            assertEquals(PlaybackPhase.Playing, fixture.snapshot()?.phase)
                            assertEquals(revision, fixture.snapshot()?.selectionRevision)
                            assertEquals(1, fixture.server.requestCount)
                            assertEquals(1, fixture.engines.size)
                            assertSame(owner, playbackOwner(scenario))
                        }
                        fixture.sample("cycle-${cycle + 1}", selections)
                    }
                    assertEquals(ThemeId.entries.size * 3, selections)
                    scenario.recreate()
                    assertPalette(ThemeId.entries.last())
                    // Retain the historical Obsidian viewport evidence for direct pixel comparisons.
                    ui.click("Settings")
                    select(ThemeId.Obsidian)
                    ui.click("Favorites")
                    openNowPlaying(ui)
                    ui.text("Studio live session")
                    scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                    awaitConfiguration(scenario) { it.orientation == Configuration.ORIENTATION_LANDSCAPE }
                    assertPalette(ThemeId.Obsidian)
                    capture("states", "landscape-now-playing")
                    scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
                    awaitConfiguration(scenario) { it.orientation == Configuration.ORIENTATION_PORTRAIT }
                    shell("settings put system font_scale 1.35")
                    awaitConfiguration(scenario) { it.fontScale >= 1.3f }
                    assertPalette(ThemeId.Obsidian)
                    capture("states", "large-font-now-playing")
                    assertSame(owner, playbackOwner(scenario))
                    assertEquals(revision, fixture.snapshot()?.selectionRevision)
                    assertEquals(PlaybackPhase.Playing, fixture.snapshot()?.phase)
                    assertTrue(fixture.output.currentRendered > 200)
                    assertTrue(fixture.notifications().isNotEmpty())
                    assertEquals(1, fixture.server.requestCount)
                    assertTrue(fixture.radio.finished.isEmpty())
                    assertEquals(artworkRequests, fixture.artwork.stats().requests)
                    assertEquals(catalogCalls, fixture.catalogCalls.toList())
                    assertEquals(order, fixture.store.state.value.collection.stations.map { it.id })
                    assertArrayEquals(stored, withContext(Dispatchers.IO) { fixture.file.readBytes() })
                    assertTrue("Theme-related main-looper disk I/O: ${strict.violations}", strict.violations.isEmpty())
                    fixture.sample("after", selections)
                    ui.click("Stop")
                    await { fixture.notifications().isEmpty() && fixture.radio.finished.isNotEmpty() }
                } finally {
                    instrumentation.runOnMainSync { StrictMode.setThreadPolicy(strict.original) }
                }
            }
        } finally {
            if (font == "null") shell("settings delete system font_scale") else shell("settings put system font_scale $font")
            shell("cmd uimode night $night")
        }
    }

    @Test
    fun lastSignalNativeEvidenceShowsCatalogTransportAndBothArtworkPaths() =
        captureSpecialThemeEvidence(ThemeId.LastSignal, "lastSignalEvidence", "stage-1i2d4")

    @Test
    fun odysseyNativeEvidenceShowsCatalogTransportAndBothArtworkPaths() =
        captureSpecialThemeEvidence(ThemeId.Odyssey, "odysseyEvidence", "stage-1i2d3", captureTags = true)

    @Test
    fun phosphorNativeEvidenceShowsCatalogTransportAndBothArtworkPaths() =
        captureSpecialThemeEvidence(ThemeId.Phosphor, "terminalEvidence", "stage-1i2d2/phosphor", captureTags = true)

    @Test
    fun amberNativeEvidenceShowsCatalogTransportAndBothArtworkPaths() =
        captureSpecialThemeEvidence(ThemeId.Amber, "terminalEvidence", "stage-1i2d2/amber", captureTags = true)

    @Test
    fun inventoryNativeEvidenceAndExpandedFrameMeasurements() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue(arguments.getString("themeInventoryEvidence") == "true")
        val palette = checkNotNull(arguments.getString("themeInventoryPalette"))
        val revision = checkNotNull(arguments.getString("themeInventoryRevision"))
        require(revision in listOf("baseline", "final"))
        val choice = if (palette.startsWith("system-")) ThemeId.System
            else ThemeId.entries.single { it.id == palette }
        val darkSystem = palette == "system-dark"
        withOriginalNightMode {
            setNightMode(darkSystem)
            captureSpecialThemeEvidence(choice, "themeInventoryEvidence", "stage-1i2d5/$revision/$palette",
                captureTags = true, inventory = true, systemDark = darkSystem)
        }
    }

    @Test
    fun adaptivePlayerKeepsCatalogOriginAndSingleAudioConnectionThroughRecreation() = runBlocking {
        withFixture(expandedCatalog = true) { fixture, scenario ->
            repeat(3) { fixture.server.enqueue(tone("Adaptive studio session", copies = 128)) }
            ui.text(fixture.station.name)
            ui.clickRowControl(fixture.station.name, "Play")
            await { fixture.snapshot()?.phase == PlaybackPhase.Playing && fixture.output.currentRendered > 20 }
            val owner = playbackOwner(scenario)
            val revision = fixture.snapshot()?.selectionRevision
            val initialRequests = fixture.server.requestCount
            openNowPlaying(ui)
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            awaitConfiguration(scenario) { it.orientation == Configuration.ORIENTATION_LANDSCAPE }
            awaitDualPane(selected = true)
            ui.text("Popular stations")
            ui.text("Adaptive studio session")
            val rendered = fixture.output.currentRendered
            recreateWhilePlaying()
            awaitDualPane(selected = true)
            await { fixture.output.currentRendered > rendered }
            assertSame(owner, playbackOwner(scenario))
            assertEquals(revision, fixture.snapshot()?.selectionRevision)
            assertEquals(initialRequests, fixture.server.requestCount)
            assertEquals(1, fixture.engines.size)
            verifyAdaptiveWaveformWakeup(fixture)
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            awaitConfiguration(scenario) { it.orientation == Configuration.ORIENTATION_PORTRAIT }
            ui.await { refreshPlayerViewport(); ui.nodes().any { it.contentDescription == "Close Now Playing" } }
            closeNowPlaying()
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            awaitConfiguration(scenario) { it.orientation == Configuration.ORIENTATION_LANDSCAPE }
            awaitDualPane(selected = true)
            ui.click("Countries")
            revealCatalogLabel("Poland")
            ui.click("Poland")
            ui.text("Poland")
            clickPaneControl("Remove from favorites")
            await { fixture.station.id !in fixture.store.state.value.collection.ids }
            assertEquals(PlaybackPhase.Playing, fixture.snapshot()?.phase)
            assertEquals(initialRequests, fixture.server.requestCount)
            ui.click("Genres")
            revealCatalogLabel("Jazz")
            ui.click("Jazz")
            revealCatalogLabel("Smooth Jazz")
            ui.click("Popular")
            ui.replace("studio")
            ui.text("Search results")
            revealCatalogLabel(fixture.second.name)
            ui.clickRowControl(fixture.second.name, "Play")
            await { fixture.snapshot()?.station?.id == fixture.second.id && fixture.snapshot()?.phase == PlaybackPhase.Playing }
            withTimeout(15_000) { owner.state.first { it.station?.id == fixture.second.id && it.isActivelyPlaying } }
            clickPaneControl("Pause")
            await { fixture.snapshot()?.phase == PlaybackPhase.Paused }
            clickPaneControl("Resume")
            await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
            ui.click("Settings")
            awaitDualPane(selected = true)
            ui.click("Favorites")
            awaitDualPane(selected = true)
            clickPaneControl("Stop")
            awaitDualPane(selected = false)
            ui.text("Favorites")
            assertEquals(1, fixture.engines.size)
            fixture.sample("adaptive-rotation", 2)
        }
    }

    /** Native captures reuse the same catalog, artwork and audio fixtures as the accepted theme inventory. */
    @Test
    fun adaptiveNativePaletteEvidence() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue(arguments.getString("adaptiveEvidence") == "true")
        val palette = checkNotNull(arguments.getString("adaptivePalette"))
        val choice = if (palette.startsWith("system-")) ThemeId.System else ThemeId.entries.single { it.id == palette }
        val darkSystem = palette == "system-dark"
        val viewport = arguments.getString("adaptiveViewport") ?: "phone-landscape"
        val compact = arguments.getString("adaptiveMode") == "compact"
        val detailed = arguments.getString("adaptiveDetails") == "true"
        val overview = arguments.getString("adaptiveOverview") == "true"
        val longText = viewport.contains("font")
        withOriginalNightMode {
            setNightMode(darkSystem)
            runBlocking {
                withFixture(expandedCatalog = true, adaptiveFailure = detailed, adaptiveLongText = longText) { fixture, scenario ->
                    val title = if (longText) "Łódź — 東京 — Extended live studio interview with international guests and credits" else "Controlled studio session"
                    fixture.server.enqueue(tone(title, copies = 128))
                    fun shot(name: String) {
                        refreshPlayerViewport()
                        SystemClock.sleep(350)
                        val file = File(app.filesDir, "stage-1i2e/$viewport/$palette/$name.png")
                        file.parentFile?.mkdirs()
                        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                        try { file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
                        finally { image.recycle() }
                    }
                    ui.click("Settings")
                    if (app.settingsRepository.state.value.confirmed.theme != choice) select(choice, darkSystem)
                    ui.click("Discover")
                    ui.text(fixture.station.name)
                    val portrait = viewport.endsWith("portrait")
                    scenario.onActivity { it.requestedOrientation = if (portrait) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                    awaitConfiguration(scenario) { it.orientation == if (portrait) Configuration.ORIENTATION_PORTRAIT else Configuration.ORIENTATION_LANDSCAPE }
                    val config = arrayOf(0, 0)
                    scenario.onActivity { config[0] = it.resources.configuration.screenWidthDp; config[1] = it.resources.configuration.screenHeightDp }
                    Log.i("TuneScapeThemeProbe", "adaptive viewport=$viewport palette=$palette width_dp=${config[0]} height_dp=${config[1]}")
                    if (compact) ui.await { refreshPlayerViewport(); ui.nodes().any { it.viewIdResourceName == "compact-layout" } }
                    else awaitDualPane(selected = false)
                    shot("01-empty")
                    revealCatalogLabel(fixture.station.name)
                    ui.clickRowControl(fixture.station.name, "Play")
                    await { fixture.snapshot()?.phase == PlaybackPhase.Playing && fixture.output.currentRendered > 20 }
                    withTimeout(15_000) {
                        playbackOwner(scenario).state.first { it.station?.id == fixture.station.id && it.isActivelyPlaying }
                    }
                    if (compact) {
                        ui.await { refreshPlayerViewport(); ui.nodes().any { it.viewIdResourceName == "mini-player" } }
                        if (viewport.startsWith("short-")) {
                            var density = 1f
                            scenario.onActivity { density = it.resources.displayMetrics.density }
                            val minimum = (48 * density).toInt()
                            ui.await {
                                refreshPlayerViewport()
                                val catalog = ui.nodes().filter { node ->
                                    generateSequence(node) { it.parent }.any { it.viewIdResourceName == "catalog-pane" }
                                }.toList()
                                val reachable = catalog.any { node ->
                                    node.contentDescription?.toString() in setOf("Play", "Pause") && node.isEnabled &&
                                        Rect().also(node::getBoundsInScreen).let { it.width() >= minimum && it.height() >= minimum }
                                }
                                if (!reachable) catalog.firstOrNull { it.isScrollable }
                                    ?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                                reachable
                            }
                        }
                        shot("02-playing")
                        openNowPlaying(ui)
                        shot("03-full-player")
                        if (arguments.getString("sleepEvidence") == "true") {
                            scenario.onActivity { requireNotNull(app.serviceTimer).start(30) }
                            ui.await { ui.nodes().any { it.viewIdResourceName == "sleep-indicator" } }
                            shot("03-timer")
                        }
                        ui.click("Stop")
                        await { fixture.notifications().isEmpty() }
                        return@withFixture
                    }
                    awaitDualPane(selected = true)
                    assertAdaptiveTransportTargets(scenario)
                    shot("02-playing")
                    if (arguments.getString("sleepEvidence") == "true") {
                        ui.await { ui.nodes().none { it.viewIdResourceName == "sleep-indicator" } }
                        scenario.onActivity { requireNotNull(app.serviceTimer).start(30) }
                        ui.await { ui.nodes().any { it.viewIdResourceName == "sleep-indicator" } }
                        assertAdaptiveTransportTargets(scenario)
                        shot("02-timer")
                        scenario.onActivity { requireNotNull(app.serviceTimer).cancel() }
                        ui.await { ui.nodes().none { it.viewIdResourceName == "sleep-indicator" } }
                        shot("02-canceled")
                    }
                    if (overview) {
                        fixture.sample("adaptive-$viewport-$palette", 1)
                        clickPaneControl("Stop")
                        awaitDualPane(selected = false)
                        return@withFixture
                    }
                    ui.replace("studio")
                    ui.text("Search results")
                    shot("03-search")
                    if (detailed) {
                        ui.focusField()
                        ui.await {
                            var visible = false
                            scenario.onActivity { activity ->
                                visible = ViewCompat.getRootWindowInsets(activity.window.decorView)
                                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true
                            }
                            visible
                        }
                        shot("03b-keyboard")
                        scenario.onActivity { activity ->
                            WindowCompat.getInsetsController(activity.window, activity.window.decorView).hide(WindowInsetsCompat.Type.ime())
                        }
                        awaitDualPane(selected = true)
                    }
                    ui.click("Countries")
                    revealCatalogLabel("Poland")
                    ui.click("Poland")
                    ui.text("Poland")
                    shot("04-country")
                    ui.click("Genres")
                    ui.text("Browse genres")
                    shot("05-genres")
                    ui.click("Favorites")
                    shot("06-favorites")
                    ui.click("Settings")
                    shot("07-settings")
                    clickPaneControl("Pause")
                    await { fixture.snapshot()?.phase == PlaybackPhase.Paused }
                    shot("08-paused")
                    fixture.sample("adaptive-$viewport-$palette", 1)
                    clickPaneControl("Stop")
                    awaitDualPane(selected = false)
                    if (detailed) {
                        fixture.server.enqueue(tone("Delayed studio session", copies = 128).newBuilder()
                            .headersDelay(3, TimeUnit.SECONDS).bodyDelay(12, TimeUnit.SECONDS).build())
                        ui.click("Discover")
                        ui.replace("Studio T")
                        revealCatalogLabel(fixture.second.name)
                        ui.clickRowControl(fixture.second.name, "Play")
                        ui.await { ui.visible("Connecting") || ui.visible("Buffering") }
                        shot("09-connecting-buffering")
                        ui.text("Buffering")
                        shot("09b-buffering")
                        clickPaneControl("Stop")
                        awaitDualPane(selected = false)
                        ui.replace("Rejected")
                        revealCatalogLabel("Rejected stream fixture")
                        ui.clickRowControl("Rejected stream fixture", "Play")
                        withTimeout(15_000) { playbackOwner(scenario).state.first { it.status == io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerStatus.StreamFailed } }
                        awaitDualPane(selected = true)
                        shot("10-playback-error")
                        clickPaneControl("Stop")
                        awaitDualPane(selected = false)
                    }
                }
            }
        }
    }

    private fun awaitDualPane(selected: Boolean) = ui.await {
        refreshPlayerViewport()
        val ids = ui.nodes().mapNotNull { it.viewIdResourceName }.toSet()
        "dual-pane-layout" in ids && "catalog-pane" in ids && "player-pane" in ids &&
            "mini-player" !in ids && (if (selected) "now-playing" in ids else "empty-player-pane" in ids)
    }

    private fun clickPaneControl(label: String) = ui.await {
        refreshPlayerViewport()
        ui.nodes().firstOrNull { node ->
            node.contentDescription?.toString() == label && node.isEnabled &&
                generateSequence(node) { it.parent }.any { it.viewIdResourceName == "player-pane" }
        }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun assertAdaptiveTransportTargets(scenario: ActivityScenario<MainActivity>) {
        var density = 1f
        scenario.onActivity { density = it.resources.displayMetrics.density }
        val minimum = (48 * density).toInt()
        ui.await {
            refreshPlayerViewport()
            val controls = ui.nodes().filter { node -> node.isEnabled && node.isClickable &&
                node.contentDescription?.toString() in setOf("Pause", "Stop", "Remove from favorites") &&
                generateSequence(node) { it.parent }.any { it.viewIdResourceName == "player-pane" }
            }.map { Rect().also(it::getBoundsInScreen) }.toList()
            controls.size == 3 && controls.all { it.width() >= minimum && it.height() >= minimum } &&
                controls.indices.all { i -> controls.drop(i + 1).none { Rect.intersects(controls[i], it) } }
        }
    }

    private fun revealCatalogLabel(label: String) = ui.await {
        refreshPlayerViewport()
        val catalog = ui.nodes().filter { node ->
            generateSequence(node) { it.parent }.any { it.viewIdResourceName == "catalog-pane" }
        }.toList()
        if (catalog.any { it.text?.toString() == label }) true
        else {
            catalog.firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            SystemClock.sleep(150)
            false
        }
    }

    private fun waveformSample(): Int {
        var region: Rect? = null
        ui.await {
            refreshPlayerViewport()
            region = ui.nodes().find { it.viewIdResourceName == "playback-waveform" }?.let { Rect().also(it::getBoundsInScreen) }
            region?.isEmpty == false
        }
        val bounds = checkNotNull(region)
        val screenshot = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("screencap -p"))
            .use { checkNotNull(BitmapFactory.decodeStream(it)) }
        return try {
            var sample = 1
            for (y in bounds.top until bounds.bottom step 3) for (x in bounds.left until bounds.right step 3) {
                sample = sample * 31 + screenshot.getPixel(x, y)
            }
            sample
        } finally { screenshot.recycle() }
    }

    private fun verifyAdaptiveWaveformWakeup(fixture: ThemeFixture) {
        val scale = shell("settings get global animator_duration_scale").trim()
        val power = app.getSystemService(PowerManager::class.java)
        try {
            shell("settings put global animator_duration_scale 1")
            fun moving() {
                val initial = waveformSample()
                ui.await { waveformSample() != initial }
            }
            moving()
            repeat(2) {
                val rendered = fixture.output.currentRendered
                shell("input keyevent KEYCODE_SLEEP")
                ui.await { !power.isInteractive }
                ui.await { fixture.output.currentRendered > rendered }
                shell("input keyevent KEYCODE_WAKEUP")
                shell("wm dismiss-keyguard")
                awaitDualPane(selected = true)
                moving()
            }
            shell("settings put global animator_duration_scale 0")
            ui.await {
                val first = waveformSample()
                SystemClock.sleep(190)
                first == waveformSample()
            }
            Log.i("TuneScapeThemeProbe", "adaptive_waveform=two_unlocks_and_reduced_motion_pass")
        } finally {
            if (scale == "null") shell("settings delete global animator_duration_scale")
            else shell("settings put global animator_duration_scale $scale")
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
        }
    }

    private fun captureSpecialThemeEvidence(
        choice: ThemeId,
        argument: String,
        folder: String,
        captureTags: Boolean = false,
        inventory: Boolean = false,
        systemDark: Boolean = false,
    ) = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString(argument) == "true")
        val font = shell("settings get system font_scale").trim()
        val animation = shell("settings get global animator_duration_scale").trim()
        try {
            withFixture(expandedCatalog = true) { fixture, scenario ->
                repeat(4) { fixture.server.enqueue(tone("Controlled studio session", copies = 128)) }
                val inventoryPlayback = if (inventory) playbackOwner(scenario) else null
                fun shot(name: String) {
                    Log.i("TuneScapeThemeProbe", "${choice.id}_capture=$name")
                    refreshPlayerViewport()
                    assertPalette(choice, systemDark)
                    SystemClock.sleep(450)
                    // Awaiting global main-queue idleness can stall while the full waveform draws.
                    val directory = File(app.filesDir, folder).apply { mkdirs() }
                    val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                    try {
                        File(directory, "$name.png").outputStream().use {
                            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                        }
                    } finally {
                        image.recycle()
                    }
                }
                ui.click("Settings")
                if (inventory && app.settingsRepository.state.value.confirmed.theme == choice) {
                    // The default Dark option is already selected and intentionally not clickable.
                    assertPalette(choice, systemDark)
                    clickSelector(expanded = false)
                    ui.await { themeOption(choice, clickable = false)?.let(::checked) == true }
                    clickSelector(expanded = true)
                } else select(choice, systemDark, verifyChecked = true)
                shot("11-settings")
                clickSelector(expanded = false)
                ui.await { themeOption(choice, clickable = false)?.let(::checked) == true }
                shot("12-theme-chooser")
                clickSelector(expanded = true)
                ui.click("Discover")
                ui.text(fixture.station.name)
                await { fixture.artwork.stats().decoded >= 1 }
                shot("01-popular")
                ui.click("Countries")
                ui.text("Poland")
                shot("02-countries")
                ui.click("Poland")
                ui.text(fixture.station.name)
                shot("03-country-results")
                shell("input keyevent KEYCODE_BACK")
                ui.click("Genres")
                ui.text("Browse genres")
                shot("04-genres")
                ui.click("Jazz")
                ui.text("Smooth Jazz")
                shot("04b-subgenres")
                shell("input keyevent KEYCODE_BACK")
                if (captureTags) {
                    reveal(ui, "All Tags")
                    ui.click("All Tags")
                    ui.text("jazz")
                    shot("04c-all-tags")
                    ui.click("jazz")
                    ui.text("Copper Ridge FM")
                    shot("04d-tag-results")
                    shell("input keyevent KEYCODE_BACK")
                    shell("input keyevent KEYCODE_BACK")
                }
                ui.click("Popular")
                ui.replace("studio")
                ui.text("Search results")
                ui.text(fixture.station.name)
                shot("05-search")
                if (inventory) {
                    ui.replace("loading")
                    ui.text("Searching stations…")
                    shot("05b-loading")
                }
                ui.replace("outage")
                ui.text("The station directory is temporarily unavailable.")
                shot("13-error")
                ui.replace("")
                ui.text(fixture.station.name)
                ui.click("Favorites")
                ui.text(fixture.station.name)
                shot("06-favorites")
                ui.click("Discover")
                ui.text(fixture.station.name)
                if (inventory) ui.clickRowControl(fixture.station.name, "Play") else ui.click("Play")
                await {
                    fixture.snapshot()?.phase == PlaybackPhase.Playing && fixture.output.currentRendered > 20 &&
                        (!inventory || fixture.snapshot()?.station?.id == fixture.station.id)
                }
                if (inventoryPlayback != null) withTimeout(15_000) {
                    inventoryPlayback.state.first {
                        it.station?.id == fixture.station.id && it.isActivelyPlaying
                    }
                }
                miniTitle("Controlled studio session")
                shot("07-mini-playing")
                ui.click("Pause")
                await { fixture.snapshot()?.phase == PlaybackPhase.Paused }
                shot("08-mini-paused")
                ui.click("Resume")
                await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
                openNowPlaying(ui)
                ui.text("Controlled studio session")
                await { fixture.artwork.stats().decoded >= 2 }
                shot("09-now-playing-fixture")
                closeNowPlaying()
                if (inventory) ui.await {
                    refreshPlayerViewport()
                    !ui.fullNowPlayingVisible()
                }
                ui.click("Favorites")
                ui.text(fixture.second.name)
                if (inventory) ui.clickRowControl(fixture.second.name, "Play") else ui.click(fixture.second.name)
                await { fixture.snapshot()?.station?.id == fixture.second.id && fixture.snapshot()?.phase == PlaybackPhase.Playing }
                // Audio output can reach Playing before the MediaController publishes the
                // matching selection to the Activity. Capture only the settled presentation.
                if (inventoryPlayback != null) {
                    Log.i("TuneScapeThemeProbe", "selection_engine_ready=${fixture.second.id}" +
                        " presentation=${inventoryPlayback.state.value.station?.id}")
                    try {
                        withTimeout(15_000) {
                            inventoryPlayback.state.first {
                                it.station?.id == fixture.second.id && it.isActivelyPlaying
                            }
                        }
                    } catch (failure: TimeoutCancellationException) {
                        Log.i("TuneScapeThemeProbe", "selection_engine=${fixture.snapshot()?.station?.id}" +
                            " phase=${fixture.snapshot()?.phase} presentation=${inventoryPlayback.state.value.station?.id}" +
                            " status=${inventoryPlayback.state.value.status}")
                        throw failure
                    }
                }
                openNowPlaying(ui)
                if (inventory) {
                    try {
                        ui.await {
                            refreshPlayerViewport()
                            ui.visible(fixture.second.name)
                        }
                    } catch (failure: IllegalStateException) {
                        shot("diagnostic-second-station")
                        throw failure
                    }
                } else ui.text(fixture.second.name)
                shot("10-now-playing-fallback")
                val revision = fixture.snapshot()?.selectionRevision
                val before = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                app.settingsRepository.selectArtwork(false)
                withTimeout(10_000) {
                    app.settingsRepository.state.first { it.pendingArtwork == null && !it.confirmed.artworkEnabled }
                }
                SystemClock.sleep(650)
                val after = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                try {
                    val changed = (before.height / 5 until before.height / 2 step 5).sumOf { y ->
                        (before.width / 4 until before.width * 3 / 4 step 5).count { x ->
                            before.getPixel(x, y) != after.getPixel(x, y)
                        }
                    }
                    // The four historical special-theme cases and the new inventory cases for
                    // those themes must retain the original local-artwork assertion.
                    if (!inventory || choice in listOf(ThemeId.LastSignal, ThemeId.Odyssey,
                            ThemeId.Phosphor, ThemeId.Amber)) {
                        assertTrue("Expanded local artwork must disappear when artwork is disabled", changed > 200)
                    }
                } finally {
                    before.recycle()
                    after.recycle()
                }
                shot("10b-artwork-disabled")
                app.settingsRepository.selectArtwork(true)
                withTimeout(10_000) {
                    app.settingsRepository.state.first { it.pendingArtwork == null && it.confirmed.artworkEnabled }
                }
                if (inventory) measureExpandedFrames(choice, scenario, fixture)
                // Configuration captures use a fixed animation phase; the lock/unlock tests use motion.
                shell("settings put global animator_duration_scale 0")
                shell("settings put system font_scale 1.4")
                awaitConfiguration(scenario) { it.fontScale >= 1.3f }
                ui.awaitFullNowPlaying()
                shot("14-large-font")
                shell("settings put system font_scale 1.0")
                awaitConfiguration(scenario) { it.fontScale < 1.1f }
                scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                awaitConfiguration(scenario) { it.orientation == Configuration.ORIENTATION_LANDSCAPE }
                ui.awaitFullNowPlaying()
                shot("15-landscape")
                assertEquals(revision, fixture.snapshot()?.selectionRevision)
                assertEquals(PlaybackPhase.Playing, fixture.snapshot()?.phase)
                assertTrue(fixture.output.currentRendered > 20)
                ui.click("Stop")
                await { fixture.notifications().isEmpty() }
            }
        } finally {
            if (font == "null") shell("settings delete system font_scale") else shell("settings put system font_scale $font")
            if (animation == "null") shell("settings delete global animator_duration_scale")
            else shell("settings put global animator_duration_scale $animation")
        }
    }

    private suspend fun measureExpandedFrames(
        choice: ThemeId, scenario: ActivityScenario<MainActivity>, fixture: ThemeFixture,
    ) {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        val originalScale = shell("settings get global animator_duration_scale").trim()
        lateinit var window: Window
        var refresh = 0f
        scenario.onActivity {
            window = it.window
            refresh = checkNotNull(window.decorView.display).refreshRate
        }
        val handler = HandlerThread("Expanded frame metrics").apply { start() }
        val budget = (1_000_000_000.0 / refresh).toLong()
        suspend fun sample(state: String, run: Int) {
            delay(600)
            val frames = mutableListOf<Pair<Long, Boolean>>()
            val dropped = AtomicInteger()
            val listener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
                dropped.addAndGet(lost)
                if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) {
                    val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
                    val deadline = metrics.getMetric(FrameMetrics.DEADLINE).takeIf { it > 0 } ?: budget
                    synchronized(frames) { frames.add(duration / 1_000 to (duration > deadline)) }
                }
            }
            val start = Process.getElapsedCpuTime()
            instrumentation.runOnMainSync {
                window.addOnFrameMetricsAvailableListener(listener, Handler(handler.looper))
            }
            try {
                delay(3_000)
            } finally {
                instrumentation.runOnMainSync { window.removeOnFrameMetricsAvailableListener(listener) }
            }
            val drained = CountDownLatch(1)
            Handler(handler.looper).post { drained.countDown() }
            check(drained.await(3, TimeUnit.SECONDS))
            val captured = synchronized(frames) { frames.toList() }
            val durations = captured.map { it.first }.sorted()
            val memory = Debug.MemoryInfo().also(Debug::getMemoryInfo)
            Log.i("TuneScapeExpandedFrames", "theme=${choice.id} state=$state run=$run hz=$refresh" +
                " frames=${durations.size} jank=${captured.count { it.second }} dropped=$dropped" +
                " cpu_ms=${Process.getElapsedCpuTime() - start}" +
                " pss_kib=${memory.totalPss} graphics_kib=${memory.getMemoryStat("summary.graphics")}" +
                " threads=${File("/proc/self/task").list()?.size} fds=${File("/proc/self/fd").list()?.size}" +
                " durations_us=${durations.joinToString(",")}")
            if (state == "playing") check(durations.isNotEmpty()) { "No active waveform frames were received" }
        }
        try {
            shell("settings put global animator_duration_scale 1")
            repeat(2) { sample("playing", it + 1) }
            // The accessibility driver can wait for an animated window to become idle.
            // Keep navigation deterministic, then measure Pause with normal animation enabled.
            shell("settings put global animator_duration_scale 0")
            ui.click("Pause")
            await { fixture.snapshot()?.phase == PlaybackPhase.Paused }
            delay(1_000)
            shell("settings put global animator_duration_scale 1")
            repeat(2) { sample("paused", it + 1) }
            shell("settings put global animator_duration_scale 0")
            ui.click("Resume")
            await { fixture.snapshot()?.phase == PlaybackPhase.Playing }
        } finally {
            if (originalScale == "null") shell("settings delete global animator_duration_scale")
            else shell("settings put global animator_duration_scale $originalScale")
            handler.quitSafely()
            handler.join(3_000)
        }
    }

    private fun recordSurfaces(choice: ThemeId, systemDark: Boolean, fixture: ThemeFixture) {
        val folder = if (choice == ThemeId.System) "system-${if (systemDark) "dark" else "light"}" else choice.id
        capture(folder, "04-settings")
        ui.click("Discover")
        ui.text("Popular stations")
        ui.text(fixture.station.name)
        assertPalette(choice, systemDark)
        capture(folder, "01-discover")
        ui.click("Favorites")
        ui.text(fixture.station.name)
        assertPalette(choice, systemDark)
        capture(folder, "02-favorites")
        openNowPlaying(ui)
        ui.text("Studio live session")
        awaitFavoriteHeart()
        assertPalette(choice, systemDark)
        capture(folder, "03-now-playing")
        closeNowPlaying()
        if (choice == ThemeId.System && !systemDark) ui.click("Settings")
    }

    private suspend fun withFixture(
        expandedCatalog: Boolean = false,
        adaptiveFailure: Boolean = false,
        adaptiveLongText: Boolean = false,
        action: suspend (ThemeFixture, ActivityScenario<MainActivity>) -> Unit,
    ) {
        val directory = withContext(Dispatchers.IO) {
            File(app.noBackupFilesDir, "theme-test-${UUID.randomUUID()}").apply { check(mkdir()) }
        }
        ControlledRadio().use { radio ->
            val fixture = ThemeFixture(radio, directory, expandedCatalog, adaptiveFailure, adaptiveLongText)
            try {
                fixture.store.load()
                assertEquals(FavoriteResult.Applied, fixture.store.add(fixture.station))
                assertEquals(FavoriteResult.Applied, fixture.store.add(fixture.second))
                app.stationRepositoryForTest = fixture.catalog
                app.stationArtworkForTest = fixture.artwork
                app.favoritesRepositoryForTest = fixture.store
                app.engineForTest = {
                    val policy = StreamNetworkPolicy()
                    ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also {
                        fixture.engines.add(it)
                        it.addDiagnostics(fixture.output, muted = true)
                    }
                }
                ActivityScenario.launch(MainActivity::class.java).use { action(fixture, it) }
            } finally {
                app.stationRepositoryForTest = null
                app.stationArtworkForTest = null
                app.favoritesRepositoryForTest = null
                app.engineForTest = null
                app.stopService(Intent(app, PlaybackSessionService::class.java))
                fixture.store.close()
                withContext(Dispatchers.IO) { check(directory.deleteRecursively()) }
            }
        }
    }

    private inner class ThemeFixture(val radio: ControlledRadio, directory: File, private val expandedCatalog: Boolean,
                                     adaptiveFailure: Boolean, adaptiveLongText: Boolean) {
        val server: MockWebServer = radio.server()
        private val countries = listOf(Country("PL", "Poland", 3), Country("IT", "Italy", 1),
            Country("GB", "United Kingdom", 1), Country("JP", "Japan", 1))
        val station = RadioStation("theme-studio", if (adaptiveLongText)
            "Żółć 東京 — Studio One International radio and regional broadcasts" else "Studio One", radio.url(server, "one"),
            country = countries.first().takeIf { expandedCatalog },
            faviconUrl = "https://artwork.fixture.example/studio.png", tags = listOf("rock"), codec = "MP3", bitrate = 128)
        val second = RadioStation("theme-other", "Studio Two", radio.url(server, "two"), codec = "MP3")
        private val rows = listOf(station, second) + (if (expandedCatalog) listOf(
            station.copy(id = "copper", name = "Copper Ridge FM", country = countries[1],
                faviconUrl = "https://artwork.fixture.example/copper.png", tags = listOf("jazz")),
            station.copy(id = "night", name = "Night Beacon", country = countries[2],
                faviconUrl = "https://artwork.fixture.example/night.png", tags = listOf("ambient")),
            station.copy(id = "international", name = "Żółć 東京 — International Radio", country = countries[3],
                faviconUrl = "https://artwork.fixture.example/international.png", tags = listOf("jazz")),
            station.copy(id = "valley", name = "Valley Relay", faviconUrl = "https://artwork.fixture.example/valley.png"),
        ) else emptyList()) + (if (adaptiveFailure) listOf(
            RadioStation("adaptive-rejected", "Rejected stream fixture", "http://127.0.0.1/stream"),
        ) else emptyList())
        val file = File(directory, FAVORITES_DATABASE_NAME)
        val store = SqliteFavoritesRepository(app, databaseFile = { file })
        val engines = CopyOnWriteArrayList<ExoPlayerPlaybackEngine>()
        val output = PlaybackOutputEvidence()
        val catalogCalls = CopyOnWriteArrayList<String>()
        val catalog = object : FixtureStationRepository {
            override suspend fun getPopularStations(limit: Int, offset: Int): List<RadioStation> {
                catalogCalls += "popular:$offset"
                return rows
            }

            override suspend fun searchStations(query: String, limit: Int, offset: Int): List<RadioStation> {
                catalogCalls += "search:$offset"
                if (expandedCatalog && query == "loading") awaitCancellation()
                if (expandedCatalog && query == "outage") throw RadioBrowserNetworkException(
                    RadioBrowserNetworkException.Kind.HTTP, statusCode = 503)
                return if (expandedCatalog) rows.filter { it.name.contains(query, ignoreCase = true) } else rows
            }

            override suspend fun getCountries() = if (expandedCatalog) countries else error("Unexpected countries request")
            override suspend fun getTags() = if (expandedCatalog) listOf(StationTag("jazz", 2),
                StationTag("smooth jazz", 1), StationTag("rock", 2), StationTag("ambient", 1))
                else error("Unexpected tags request")
            override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) =
                if (expandedCatalog) rows.filter { it.country?.code == country.code }
                else error("Unexpected country station request")
            override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) =
                if (expandedCatalog) rows.filter { row -> row.tags.any { it.equals(tag, true) } }
                else error("Unexpected tag station request")
        }
        private val image = artworkFixture(192, 192, Color.CYAN, transparent = true)
        val artwork = StationArtworkStore(File(directory, "artwork"), fetch = { url, request, addedBytes ->
            val encoded = if (expandedCatalog) industrialFixtureArtwork(url.hashCode()) else image
            request()
            addedBytes(encoded.size.toLong())
            EncodedArtwork(encoded, "image/png")
        })

        fun snapshot(): PlaybackState? = engines.singleOrNull()?.state?.value

        fun notifications() = app.getSystemService(NotificationManager::class.java).activeNotifications

        fun sample(phase: String, selections: Int) {
            val files = File("/proc/self/fd").listFiles().orEmpty()
            val canonical = file.canonicalPath
            val storage = files.count { runCatching { Os.readlink(it.path) }.getOrNull()?.startsWith(canonical) == true }
            Log.i("TuneScapeThemeProbe", "phase=$phase selections=$selections engines=${engines.size}" +
                " active_streams=${radio.started.size - radio.finished.size} connections=${server.requestCount}" +
                " rendered=${output.currentRendered} catalog=${catalogCalls.size} artwork=${artwork.stats().requests}" +
                " storage_handles=$storage pss_kib=${Debug.getPss()} fds=${files.size}" +
                " threads=${File("/proc/self/task").list()?.size}")
        }
    }

    /** Original geometric broadcast-tower artwork, generated only for the controlled audit fixture. */
    private fun industrialFixtureArtwork(seed: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            canvas.drawColor(listOf(0xFF574137, 0xFF344C48, 0xFF415369, 0xFF544E36)[(seed and Int.MAX_VALUE) % 4].toInt())
            paint.color = 0xFFD8B67E.toInt()
            canvas.drawCircle(137f, 53f, 29f, paint)
            paint.color = 0xFF23261F.toInt()
            canvas.drawRect(0f, 147f, 192f, 192f, paint)
            paint.strokeWidth = 6f
            canvas.drawLine(87f, 30f, 43f, 162f, paint)
            canvas.drawLine(87f, 30f, 130f, 162f, paint)
            canvas.drawLine(58f, 120f, 116f, 120f, paint)
            canvas.drawLine(69f, 88f, 105f, 88f, paint)
            paint.color = 0xFFF9E5BB.toInt()
            canvas.drawCircle(87f, 29f, 6f, paint)
            return ByteArrayOutputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun select(choice: ThemeId, systemIsDark: Boolean = false, verifyChecked: Boolean = false) {
        clickSelector(expanded = false)
        chooseExpanded(choice)
        assertPalette(choice, systemIsDark)
        if (verifyChecked) {
            clickSelector(expanded = false)
            try {
                ui.await { themeOption(choice, clickable = false)?.let(::checked) == true }
            } catch (failure: IllegalStateException) {
                error("Theme ${choice.id} not checked. Options: " + ui.nodes().filter { it.isCheckable }
                    .map { "${it.viewIdResourceName}/${it.isSelected}/${checked(it)}/${it.stateDescription}" }.toList())
            }
            clickSelector(expanded = true)
        }
    }

    private fun clickSelector(expanded: Boolean) {
        val status = if (expanded) "Theme choices expanded" else "Theme choices collapsed"
        ui.await {
            refreshPlayerViewport()
            val nodes = ui.nodes().toList()
            val selector = nodes.firstOrNull { it.stateDescription?.toString() == status && it.isClickable }
            if (selector != null) selector.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            else {
                scrollSettings(nodes, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                false
            }
        }
    }

    private fun themeOption(choice: ThemeId, clickable: Boolean = true): AccessibilityNodeInfo? {
        refreshPlayerViewport()
        val nodes = ui.nodes().toList()
        val selector = nodes.firstOrNull { it.viewIdResourceName == "theme-selector" }
        if (selector?.stateDescription?.toString() == "Theme choices collapsed") return null
        fun matches(node: AccessibilityNodeInfo) = node.isCheckable && (!clickable || node.isClickable) &&
            node.viewIdResourceName != "station-artwork-switch"
        nodes.firstOrNull { it.viewIdResourceName == "theme-${choice.id}" && matches(it) }?.let { return it }
        val name = app.getString(choice.label)
        val labels = nodes.filter { it.text?.toString() == name }
        for (label in labels) {
            generateSequence(label) { it.parent }.firstOrNull(::matches)?.let { return it }
            val bounds = Rect().also(label::getBoundsInScreen)
            nodes.firstOrNull { node ->
                matches(node) && Rect().also(node::getBoundsInScreen).contains(bounds)
            }?.let { return it }
        }
        val firstVisible = nodes.asSequence()
            .filter { it.isCheckable }
            .mapNotNull { node -> ThemeId.entries.firstOrNull { "theme-${it.id}" == node.viewIdResourceName } }
            .minOfOrNull { it.ordinal }
        // A fast accessibility scroll can land below all choices in the following Settings sections.
        val direction = if ((firstVisible != null && choice.ordinal < firstVisible) ||
            (firstVisible == null && selector == null)
        ) {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        } else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        scrollSettings(nodes, direction)
        return null
    }

    private fun scrollSettings(nodes: List<AccessibilityNodeInfo>, action: Int) {
        nodes.firstOrNull { node -> node.actionList.any { it.id == action } }?.performAction(action)
    }

    private fun chooseExpanded(choice: ThemeId) {
        try {
            ui.await { themeOption(choice)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true }
        } catch (_: IllegalStateException) {
            error("Theme ${choice.id} is not actionable. Options: " + ui.nodes().filter { it.isCheckable }
                .map { "${it.viewIdResourceName}/${it.isClickable}/${it.stateDescription}" }.toList())
        }
    }

    private fun awaitFavoriteHeart() {
        ui.await {
            refreshPlayerViewport()
            ui.nodes().any { it.contentDescription == "Remove from favorites" && it.isEnabled }
        }
    }

    @Suppress("DEPRECATION") // The boolean query is still needed below API 36.
    private fun checked(node: AccessibilityNodeInfo): Boolean = node.isSelected ||
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) node.checked == AccessibilityNodeInfo.CHECKED_STATE_TRUE
        else node.isChecked

    private fun assertPalette(choice: ThemeId, systemIsDark: Boolean = false) {
        val expected = ThemePalettes.resolve(choice, systemIsDark).background.toArgb()
        ui.await {
            val screen = instrumentation.uiAutomation.takeScreenshot() ?: return@await false
            try {
                screen.getPixel(3, screen.height / 4) == expected ||
                    screen.getPixel(screen.width - 4, screen.height / 4) == expected
            } finally {
                screen.recycle()
            }
        }
    }

    private fun assertBars(scenario: ActivityScenario<MainActivity>, light: Boolean) {
        ui.await {
            var matches = false
            scenario.onActivity { activity ->
                val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                matches = bars.isAppearanceLightStatusBars == light && bars.isAppearanceLightNavigationBars == light
            }
            matches
        }
    }

    private fun capture(folder: String, name: String) {
        if (evidence) {
            if (folder == "states") {
                // The configuration can be reported before the compositor finishes rotating the surface.
                ui.awaitFullNowPlaying()
                SystemClock.sleep(700)
            }
            ui.capture(name, "stage-1i1/$folder")
        }
    }

    private fun miniTitle(title: String) {
        ui.await {
            refreshPlayerViewport()
            ui.visible("Now playing · LIVE · $title")
        }
    }

    private fun closeNowPlaying() {
        refreshPlayerViewport()
        ui.click(app.getString(R.string.close_now_playing))
    }

    private fun tone(title: String, copies: Int, nextTitle: String? = null): MockResponse {
        val audio = instrumentation.context.assets.open("radio-tone.mp3").use { it.readBytes() }
        val bytes = ByteArray(audio.size * copies) { audio[it % audio.size] }
        val interval = 8_192
        val body = Buffer()
        var offset = 0
        while (offset + interval <= bytes.size) {
            body.write(bytes, offset, interval)
            val current = when (offset / interval) {
                0, 1 -> title
                8, 9 -> nextTitle
                else -> null
            }
            if (current == null) body.writeByte(0) else {
                val metadata = "StreamTitle='$current';".encodeToByteArray()
                val units = (metadata.size + 15) / 16
                body.writeByte(units).write(metadata.copyOf(units * 16))
            }
            offset += interval
        }
        body.write(bytes, offset, bytes.size - offset)
        return MockResponse.Builder().addHeader("Content-Type", "audio/mpeg")
            .addHeader("icy-metaint", interval.toString())
            .addHeader("icy-name", "Studio broadcast").addHeader("icy-br", "128")
            .body(body).throttleBody(4_096, 170, TimeUnit.MILLISECONDS).build()
    }

    private fun playbackOwner(scenario: ActivityScenario<MainActivity>): PlaybackViewModel {
        lateinit var owner: PlaybackViewModel
        scenario.onActivity { owner = ViewModelProvider.create(it)[PlaybackViewModel::class] }
        return owner
    }

    private fun awaitConfiguration(scenario: ActivityScenario<MainActivity>, condition: (Configuration) -> Boolean) {
        ui.await {
            var matches = false
            scenario.onActivity { matches = condition(it.resources.configuration) }
            matches
        }
    }

    private fun observeMainDiskIo(): DiskObservation {
        val violations = CopyOnWriteArrayList<String>()
        lateinit var original: StrictMode.ThreadPolicy
        instrumentation.runOnMainSync {
            original = StrictMode.getThreadPolicy()
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
                .penaltyListener({ it.run() }) { failure ->
                    if (failure.stackTrace.any {
                        it.className.startsWith("${app.packageName}.ui.theme.") ||
                            it.className.startsWith("${app.packageName}.ui.settings.") ||
                            it.className.startsWith("${app.packageName}.data.settings.") ||
                            it.className == MainActivity::class.java.name && it.methodName == "updateSystemBars"
                    }) {
                        violations.add(failure.javaClass.simpleName)
                    }
                }.build())
        }
        return DiskObservation(original, violations)
    }

    private data class DiskObservation(val original: StrictMode.ThreadPolicy, val violations: List<String>)

    private inline fun withOriginalNightMode(action: () -> Unit) {
        val original = nightMode()
        try {
            action()
        } finally {
            shell("cmd uimode night $original")
        }
    }

    private fun nightMode() = shell("cmd uimode night").substringAfterLast(':').trim().also {
        check(it in listOf("auto", "yes", "no", "custom")) { "Unrecognized Android night mode" }
    }

    private fun setNightMode(dark: Boolean) {
        shell("cmd uimode night ${if (dark) "yes" else "no"}")
    }

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText() }

    private suspend fun await(condition: () -> Boolean) = withTimeout(15_000) {
        while (!condition()) delay(40)
    }
}
