package io.github.grzesiekkedzior.tunescape.ui

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.StrictMode
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.artwork.ARTWORK_CACHE_DIRECTORY
import io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkClearResult
import io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkDiskUsage
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsRepository
import io.github.grzesiekkedzior.tunescape.data.settings.SharedPreferencesSettingsStorage
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.playback.refreshPlayerViewport
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemePalettes
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class ArtworkSettingsAndroidTest {
    private val ui = SearchUiDriver()
    private val app = ui.app
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val evidence get() = InstrumentationRegistry.getArguments().getString("stage1i3Evidence") == "true"

    @Test
    fun activityRecreationKeepsMaintenanceInProgressAndTheLatestPreference() = withCache { directory ->
        runBlocking {
            val name = "artwork_progress_${UUID.randomUUID()}"
            val scope = CoroutineScope(SupervisorJob())
            val finishing = CountDownLatch(1)
            val opened = CountDownLatch(1)
            val store = StationArtworkStore(cache = {
                opened.countDown()
                check(finishing.await(12, TimeUnit.SECONDS))
                directory
            }, initiallyEnabled = false)
            val settings = SettingsRepository(SharedPreferencesSettingsStorage(app, name), scope, store::setEnabled)
            try {
                settings.selectArtwork(false)
                awaitSelection(settings, false)
                withActivity(ArtworkCatalog(), settings, store) { scenario ->
                    ui.text(STATION_NAME)
                    store.clearCache()
                    assertTrue(opened.await(5, TimeUnit.SECONDS))
                    try {
                        ui.click("Settings")
                        ui.text("Clearing artwork cache…")
                        assertTrue(ui.nodes().any { it.viewIdResourceName == "clear-artwork-cache" && !it.isEnabled })
                        capture("artwork-maintenance-in-progress")
                        scenario.recreate()
                        ui.text("Clearing artwork cache…")
                        assertSame(store, app.stationArtwork)
                        tapSwitch()
                        awaitSelection(settings, true)
                        assertTrue(store.state.value.clearing)
                    } finally {
                        finishing.countDown()
                    }
                    ui.text("Artwork cache cleared.")
                    assertTrue(store.state.value.enabled)
                    assertEquals(ArtworkDiskUsage(0, 0), store.state.value.usage)
                    assertEquals(0, store.stats().requests)
                }
            } finally {
                finishing.countDown()
                scope.cancel()
                app.deleteSharedPreferences(name)
            }
        }
    }

    @Test
    fun settingsToggleDiskUsageConfirmationAndPartialFailureUseTheProductionActivity() = withCache { directory ->
        runBlocking {
            val name = "artwork_test_${UUID.randomUUID()}"
            val violations = CopyOnWriteArrayList<String>()
            val scope = CoroutineScope(SupervisorJob())
            val catalog = ArtworkCatalog()
            val store = store(directory)
            val settings = SettingsRepository(SharedPreferencesSettingsStorage(app, name), scope, store::setEnabled)
            try {
                watchStrictMode(violations) {
                    withActivity(catalog, settings, store) { scenario ->
                        ui.text(STATION_NAME)
                        ui.await { hasLogo() }
                        capture("station-list-logos")
                        ui.click("Settings")
                        ui.text("Artwork & Storage")
                        ui.await { store.state.value.usage?.bytes?.let { it > 0 } == true }
                        assertEquals(File(directory, ARTWORK_CACHE_DIRECTORY).listFiles()?.sumOf(File::length), store.state.value.usage?.bytes)
                        assertTrue(switch().isChecked)
                        capture("artwork-enabled-populated")
                        val changedAt = SystemClock.elapsedRealtime()
                        tapSwitch()
                        awaitSelection(settings, false)
                        if (evidence) Log.i("TuneScapeArtworkSettings", "artwork_disable_confirmed_ms=${SystemClock.elapsedRealtime() - changedAt}")
                        ui.click("Discover")
                        ui.text(STATION_NAME)
                        ui.await { !hasLogo() }
                        capture("station-list-placeholders")
                        assertEquals(1, store.stats().requests)
                        ui.click("Settings")
                        assertFalse(switch().isChecked)
                        capture("artwork-disabled")
                        tapSwitch()
                        awaitSelection(settings, true)
                        ui.click("Discover")
                        ui.await { hasLogo() }
                        assertEquals(1, store.stats().requests)
                        assertTrue(store.stats().diskHits > 0)
                        ui.click("Settings")
                        tapSwitch()
                        awaitSelection(settings, false)
                        scenario.recreate()
                        assertFalse(switch().isChecked)
                        clearFromSettings(captureDialog = true)
                        ui.text("Artwork cache cleared.")
                        assertEquals(ArtworkDiskUsage(0, 0), store.state.value.usage)
                        capture("artwork-cleared-empty")
                        clearFromSettings()
                        ui.text("Artwork cache cleared.")
                        val file = File(directory, "unrelated").apply { writeText("keep") }
                        val link = File(directory, "$ARTWORK_CACHE_DIRECTORY/${"a".repeat(64)}.png")
                        Os.symlink(file.path, link.path)
                        try {
                            clearFromSettings()
                            ui.text("Could not clear all cached artwork.")
                            assertEquals(ArtworkClearResult.Incomplete, store.state.value.clearResult)
                            ui.text("Usage unavailable / 32 MiB")
                            assertEquals("keep", file.readText())
                            capture("artwork-clear-failure")
                        } finally {
                            check(link.delete())
                        }
                        assertEquals(1, catalog.popular.get())
                        assertFalse(settings.state.value.confirmed.artworkEnabled)
                        if (evidence) verifyThemesAndViewports(settings, scenario)
                    }
                }
                assertTrue("Artwork main-looper I/O: $violations", violations.isEmpty())
            } finally {
                scope.cancel()
                app.deleteSharedPreferences(name)
            }
        }
    }

    @Test
    fun processBoundaryRestoresArtworkDisabledBeforeVisibleRowsCanStartWork() = withCache { directory ->
        runBlocking {
            val mode = InstrumentationRegistry.getArguments().getString("stage1i3Settings")
            assumeTrue(mode == "seed" || mode == "restore")
            val scope = CoroutineScope(SupervisorJob())
            val store = store(directory)
            val settings = SettingsRepository(SharedPreferencesSettingsStorage(app, "stage1i3_process_fixture"), scope, store::setEnabled)
            try {
                if (mode == "seed") {
                    settings.selectArtwork(false)
                    awaitSelection(settings, false)
                }
                withActivity(ArtworkCatalog(), settings, store) {
                    ui.text(STATION_NAME)
                    assertFalse(settings.state.value.confirmed.artworkEnabled)
                    assertFalse(hasLogo())
                    ui.click("Settings")
                    assertFalse(switch().isChecked)
                    assertEquals(0, store.stats().requests)
                    assertEquals(0, store.stats().queue.peakActive)
                }
            } finally {
                scope.cancel()
            }
        }
    }

    private fun store(directory: File): StationArtworkStore {
        val png = artworkFixture(48, 48, Color.MAGENTA)
        return StationArtworkStore(directory, initiallyEnabled = false, fetch = { _, request, _ ->
            request()
            EncodedArtwork(png, "image/png")
        })
    }

    private inline fun withActivity(
        catalog: ArtworkCatalog, settings: SettingsRepository, store: StationArtworkStore,
        block: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        app.settingsRepositoryForTest = settings
        app.stationRepositoryForTest = catalog
        app.stationArtworkForTest = store
        try {
            ActivityScenario.launch(MainActivity::class.java).use(block)
        } finally {
            app.settingsRepositoryForTest = null
            app.stationRepositoryForTest = null
            app.stationArtworkForTest = null
        }
    }

    private inline fun watchStrictMode(violations: MutableList<String>, block: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return block()
        lateinit var old: StrictMode.ThreadPolicy
        instrumentation.runOnMainSync {
            old = StrictMode.getThreadPolicy()
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
                .penaltyListener({ it.run() }) { failure ->
                    if (failure.stackTrace.any {
                        it.className.startsWith("${app.packageName}.data.artwork.") ||
                            it.className.startsWith("${app.packageName}.data.settings.")
                    }) violations += failure.javaClass.simpleName
                }.build())
        }
        try {
            block()
        } finally {
            instrumentation.runOnMainSync { StrictMode.setThreadPolicy(old) }
        }
    }

    private fun switch(): AccessibilityNodeInfo {
        ui.await {
            refreshPlayerViewport()
            ui.nodes().any { it.viewIdResourceName == "station-artwork-switch" }
        }
        return ui.nodes().first { it.viewIdResourceName == "station-artwork-switch" }.also {
            assertTrue(it.isCheckable)
            assertTrue(it.isClickable)
        }
    }

    private fun tapSwitch() = assertTrue(switch().performAction(AccessibilityNodeInfo.ACTION_CLICK))

    private fun clearFromSettings(captureDialog: Boolean = false) {
        refreshPlayerViewport()
        if (ui.nodes().none { it.viewIdResourceName == "clear-artwork-cache" }) ui.scrollForward()
        ui.await {
            refreshPlayerViewport()
            ui.nodes().firstOrNull { it.viewIdResourceName == "clear-artwork-cache" }
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
        ui.text("Clear artwork cache?")
        if (captureDialog) capture("artwork-clear-confirmation")
        ui.click("Clear cache")
    }

    private fun capture(name: String) {
        if (!evidence) return
        val directory = File(app.filesDir, "stage-1i3").apply { check(isDirectory || mkdirs()) }
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("screencap -p")).use { source ->
            File(directory, "$name.png").outputStream().use { source.copyTo(it) }
        }
    }

    private suspend fun verifyThemesAndViewports(settings: SettingsRepository, scenario: ActivityScenario<MainActivity>) {
        for (theme in ThemeId.entries) {
            settings.selectTheme(theme)
            withTimeout(10_000) { settings.state.first { it.pendingTheme == null && it.confirmed.theme == theme } }
            if (theme == ThemeId.System) {
                val original = shell("cmd uimode night").substringAfterLast(':').trim()
                try {
                    shell("cmd uimode night no")
                    assertPalette(theme)
                    revealArtworkSwitch()
                    assertFalse(switch().isChecked)
                    shell("cmd uimode night yes")
                    assertPalette(theme, true)
                } finally {
                    if (original in listOf("auto", "yes", "no", "custom")) shell("cmd uimode night $original")
                }
            } else {
                assertPalette(theme)
            }
            revealArtworkSwitch()
            assertFalse(switch().isChecked)
            if (theme == ThemeId.Ivory) capture("artwork-ivory")
        }
        val originalFont = shell("settings get system font_scale").trim()
        try {
            shell("settings put system font_scale 1.35")
            ui.await {
                var resized = false
                scenario.onActivity { resized = it.resources.configuration.fontScale >= 1.3f }
                resized
            }
            revealArtworkSwitch()
            assertFalse(switch().isChecked)
            capture("artwork-large-font")
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            ui.await {
                var landscape = false
                scenario.onActivity { landscape = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
                landscape
            }
            revealArtworkSwitch()
            assertFalse(switch().isChecked)
            capture("artwork-landscape")
        } finally {
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            if (originalFont == "null") shell("settings delete system font_scale")
            else shell("settings put system font_scale $originalFont")
        }
    }

    private fun assertPalette(theme: ThemeId, systemDark: Boolean = false) {
        val background = ThemePalettes.resolve(theme, systemDark).background.toArgb()
        ui.await {
            val screen = instrumentation.uiAutomation.takeScreenshot() ?: return@await false
            try {
                screen.getPixel(3, screen.height / 4) == background || screen.getPixel(screen.width - 4, screen.height / 4) == background
            } finally {
                screen.recycle()
            }
        }
    }

    private fun revealArtworkSwitch() {
        refreshPlayerViewport()
        if (ui.nodes().none { it.viewIdResourceName == "station-artwork-switch" }) ui.scrollForward()
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText() }

    private fun hasLogo(): Boolean {
        val snapshot = instrumentation.uiAutomation.takeScreenshot() ?: return false
        return try {
            (0 until snapshot.width / 2 step 5).any { x ->
                (0 until snapshot.height / 2 step 5).any { y -> snapshot.getPixel(x, y) == Color.MAGENTA }
            }
        } finally {
            snapshot.recycle()
        }
    }

    private suspend fun awaitSelection(settings: SettingsRepository, enabled: Boolean) = withTimeout(10_000) {
        settings.state.first { it.isRestored && it.pendingArtwork == null && it.confirmed.artworkEnabled == enabled }
    }

    private class ArtworkCatalog : FixtureStationRepository {
        val popular = AtomicInteger()
        override suspend fun getPopularStations(limit: Int, offset: Int) = listOf(
            RadioStation("artwork-fixture", STATION_NAME, "http://fixture.example/stream", faviconUrl = "https://fixture.example/art"),
        ).also { popular.incrementAndGet() }
        override suspend fun searchStations(query: String, limit: Int, offset: Int) = emptyList<RadioStation>()
        override suspend fun getCountries() = emptyList<Country>()
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = emptyList<RadioStation>()
        override suspend fun getTags() = emptyList<StationTag>()
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = emptyList<RadioStation>()
    }

    private companion object {
        const val STATION_NAME = "Artwork Fixture Radio"
    }
}
