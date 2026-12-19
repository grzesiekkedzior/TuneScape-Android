package io.github.grzesiekkedzior.tunescape.playback

import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.StrictMode
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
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
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackViewModel
import io.github.grzesiekkedzior.tunescape.ui.settings.label
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemePalettes
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
            assertEquals(ThemeId.Obsidian, settings.state.value.confirmed.theme)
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
        assertEquals(32, selections)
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
        val settings = SettingsRepository(SharedPreferencesSettingsStorage(app, DEVICE_SETTINGS_FIXTURE), settingsScope)
        app.settingsRepositoryForTest = settings
        app.engineForTest = { error("Restoring a preference must not start audio") }
        val directory = withContext(Dispatchers.IO) {
            File(app.noBackupFilesDir, "stage1i2-device-fixture").apply { check(isDirectory || mkdir()) }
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
                if (action == "seed" && restored.confirmed.theme != choice) {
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
                    assertEquals(24, selections)
                    scenario.recreate()
                    assertPalette(ThemeId.Obsidian)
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

    private suspend fun withFixture(action: suspend (ThemeFixture, ActivityScenario<MainActivity>) -> Unit) {
        val directory = withContext(Dispatchers.IO) {
            File(app.noBackupFilesDir, "theme-test-${UUID.randomUUID()}").apply { check(mkdir()) }
        }
        ControlledRadio().use { radio ->
            val fixture = ThemeFixture(radio, directory)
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

    private inner class ThemeFixture(val radio: ControlledRadio, directory: File) {
        val server: MockWebServer = radio.server()
        val station = RadioStation("theme-studio", "Studio One", radio.url(server, "one"),
            faviconUrl = "https://artwork.fixture.example/studio.png", tags = listOf("rock"), codec = "MP3", bitrate = 128)
        val second = RadioStation("theme-other", "Studio Two", radio.url(server, "two"), codec = "MP3")
        val file = File(directory, FAVORITES_DATABASE_NAME)
        val store = SqliteFavoritesRepository(app, databaseFile = { file })
        val engines = CopyOnWriteArrayList<ExoPlayerPlaybackEngine>()
        val output = PlaybackOutputEvidence()
        val catalogCalls = CopyOnWriteArrayList<String>()
        val catalog = object : FixtureStationRepository {
            override suspend fun getPopularStations(limit: Int, offset: Int): List<RadioStation> {
                catalogCalls += "popular:$offset"
                return listOf(station, second)
            }

            override suspend fun searchStations(query: String, limit: Int, offset: Int): List<RadioStation> {
                catalogCalls += "search:$offset"
                return listOf(station, second)
            }

            override suspend fun getCountries() = error("Unexpected countries request")
            override suspend fun getTags() = error("Unexpected tags request")
            override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) =
                error("Unexpected country station request")
            override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) =
                error("Unexpected tag station request")
        }
        private val image = artworkFixture(192, 192, Color.CYAN, transparent = true)
        val artwork = StationArtworkStore(File(directory, "artwork"), fetch = { _, request, addedBytes ->
            request()
            addedBytes(image.size.toLong())
            EncodedArtwork(image, "image/png")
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
