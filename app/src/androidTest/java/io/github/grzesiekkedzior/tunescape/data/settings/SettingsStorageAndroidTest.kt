package io.github.grzesiekkedzior.tunescape.data.settings

import android.content.Context
import io.github.grzesiekkedzior.tunescape.data.updates.UpdateStorage
import io.github.grzesiekkedzior.tunescape.data.updates.CheckResult
import io.github.grzesiekkedzior.tunescape.data.updates.Release
import io.github.grzesiekkedzior.tunescape.data.updates.UpdateCoordinator
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import android.os.Build
import android.os.StrictMode
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.model.AppSettings
import io.github.grzesiekkedzior.tunescape.model.StationInteraction
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class SettingsStorageAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = SearchUiDriver()
    private val app = ui.app
    private val name = "stage1i2_test_${UUID.randomUUID()}"
    private val file = File(app.applicationInfo.dataDir, "shared_prefs/$name.xml")
    private val scope = CoroutineScope(SupervisorJob())

    @After
    fun release() {
        app.settingsRepositoryForTest = null
        scope.cancel()
        app.deleteSharedPreferences(name)
        File(app.noBackupFilesDir, name).deleteRecursively()
    }

    @Test
    fun bothPreferencesPersistInOneFileWithoutChangingUnrelatedValues() = runBlocking {
        val settings = repository()
        val preferences = app.getSharedPreferences(name, Context.MODE_PRIVATE)
        assertTrue(preferences.edit().putString("fixture_unrelated", "keep").commit())
        assertEquals(StationInteraction.EntireRow, settings.restored().selectedInteraction)
        settings.selectStationInteraction(StationInteraction.PlayButtonOnly)
        settings.selectTheme(ThemeId.Nordic)
        withTimeout(10_000) {
            settings.state.first { it.pendingTheme == null && it.pendingInteraction == null }
        }
        assertEquals(
            mapOf(THEME_KEY to "nordic", STATION_INTERACTION_KEY to "play_button_only", "fixture_unrelated" to "keep"),
            preferences.all,
        )
        assertEquals(AppSettings(ThemeId.Nordic, StationInteraction.PlayButtonOnly), repository().restored().confirmed)
    }

    @Test
    fun artworkUsesNativeBooleanAndPreservesEarlierValuesEvenAfterRepairingAWrongType() = runBlocking {
        val preferences = app.getSharedPreferences(name, Context.MODE_PRIVATE)
        assertTrue(preferences.edit().putString(ARTWORK_ENABLED_KEY, "false").putInt("unrelated", 31)
            .putString(THEME_KEY, "nordic").putString(STATION_INTERACTION_KEY, "play_button_only").commit())
        val settings = repository()
        assertTrue(settings.restored().selectedArtwork)
        assertEquals(SettingsSource.Invalid, settings.state.value.artworkSource)
        assertEquals("false", preferences.all[ARTWORK_ENABLED_KEY])
        settings.selectArtwork(false)
        val saved = withTimeout(10_000) { settings.state.first { it.pendingArtwork == null } }
        assertFalse(saved.confirmed.artworkEnabled)
        assertEquals(false, preferences.all[ARTWORK_ENABLED_KEY])
        assertTrue(file.readText().contains("<boolean name=\"$ARTWORK_ENABLED_KEY\" value=\"false\""))
        assertEquals(AppSettings(ThemeId.Nordic, StationInteraction.PlayButtonOnly, false), repository().restored().confirmed)
        assertEquals(31, preferences.getInt("unrelated", 0))
    }

    @Test
    fun platformStorageCreatesPrivateFileAndReopensEveryId() = runBlocking {
        val settings = repository()
        assertEquals(SettingsState(source = SettingsSource.Default, interactionSource = SettingsSource.Default, artworkSource = SettingsSource.Default), settings.restored())
        assertFalse(file.exists())
        val preferences = app.getSharedPreferences(name, Context.MODE_PRIVATE)
        assertTrue(preferences.edit().putInt("fixture_unrelated", 37).commit())
        for (theme in ThemeId.entries) {
            settings.selectTheme(theme)
            assertEquals(AppSettings(theme), settings.settled().confirmed)
            assertEquals(theme.id, preferences.getString(THEME_KEY, null))
            assertEquals(37, preferences.getInt("fixture_unrelated", -1))
            assertTrue(file.readText().contains("name=\"$THEME_KEY\">${theme.id}</string>"))
            assertEquals(AppSettings(theme), repository().restored().confirmed)
        }
        assertEquals(File(app.applicationInfo.dataDir).canonicalFile, file.canonicalFile.parentFile?.parentFile)
    }

    @Test
    fun unsupportedDataIsPreservedUntilExplicitRepairAndOtherKeysSurvive() = runBlocking {
        val preferences = app.getSharedPreferences(name, Context.MODE_PRIVATE)
        assertTrue(preferences.edit().putInt(THEME_KEY, 7).putString("fixture_unrelated", "keep").commit())
        assertEquals(SettingsSource.Invalid, repository().restored().source)
        assertEquals(7, preferences.getInt(THEME_KEY, -1))
        assertTrue(preferences.edit().putString(THEME_KEY, "future-theme").commit())
        val reopened = repository()
        assertEquals(SettingsState(source = SettingsSource.Invalid, interactionSource = SettingsSource.Default, artworkSource = SettingsSource.Default), reopened.restored())
        assertEquals("future-theme", preferences.getString(THEME_KEY, null))
        reopened.selectTheme(ThemeId.Nordic)
        assertEquals(ThemeId.Nordic, reopened.settled().confirmed.theme)
        assertEquals(mapOf(THEME_KEY to "nordic", "fixture_unrelated" to "keep"), preferences.all)
    }

    @Test
    fun malformedXmlUsesSafeFallbackWithoutRewritingItDuringStartup() = runBlocking {
        val malformed = "<map><string".encodeToByteArray()
        withContext(Dispatchers.IO) {
            check(file.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
            file.writeBytes(malformed)
        }
        val settings = repository()
        val result = settings.restored()
        assertEquals(ThemeId.Dark, result.selectedTheme)
        assertTrue(result.source in listOf(SettingsSource.Default, SettingsSource.Unavailable))
        assertArrayEquals(malformed, file.readBytes())
        settings.selectTheme(ThemeId.Ivory)
        assertEquals(ThemeId.Ivory, settings.settled().confirmed.theme)
        assertEquals("ivory", app.getSharedPreferences(name, Context.MODE_PRIVATE).getString(THEME_KEY, null))
    }

    @Test
    fun productionActivityRestoresAndSavesWithoutSettingsDiskIoOnMain() = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        val violations = CopyOnWriteArrayList<String>()
        lateinit var original: StrictMode.ThreadPolicy
        lateinit var settings: SettingsRepository
        app.engineForTest = { error("Settings must not start playback") }
        try {
            instrumentation.runOnMainSync {
                original = StrictMode.getThreadPolicy()
                StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
                    .penaltyListener({ it.run() }) { failure ->
                        if (failure.stackTrace.any {
                                it.className.startsWith("${app.packageName}.data.settings.") ||
                                    it.className == MainActivity::class.java.name ||
                                    it.className.startsWith("${app.packageName}.ui.settings.")
                            }) violations += failure.javaClass.simpleName
                    }.build())
                // Construct a new storage adapter without resolving its preference handle on main.
                settings = repository()
                app.settingsRepositoryForTest = settings
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                assertEquals(SettingsSource.Default, settings.restored().source)
                ui.click("Settings")
                scenario.onActivity { settings.selectTheme(ThemeId.Ivory) }
                assertEquals(ThemeId.Ivory, settings.settled().confirmed.theme)
                scenario.onActivity { settings.selectStationInteraction(StationInteraction.PlayButtonOnly) }
                withTimeout(10_000) {
                    settings.state.first { it.confirmed.stationInteraction == StationInteraction.PlayButtonOnly }
                }
                scenario.recreate()
                scenario.onActivity { assertSame(settings, app.settingsRepository) }
                ui.await {
                    ui.nodes().any { node ->
                        node.text?.toString() == "Ivory" ||
                            node.viewIdResourceName == "theme-selector" && node.text?.toString()?.contains("Ivory") == true
                    }
                }
                scenario.onActivity { assertTrue(androidx.core.view.WindowCompat.getInsetsController(it.window,
                    it.window.decorView).isAppearanceLightStatusBars) }
            }
            instrumentation.waitForIdleSync()
            assertTrue("Main-looper settings disk I/O: $violations", violations.isEmpty())
        } finally {
            instrumentation.runOnMainSync { StrictMode.setThreadPolicy(original) }
            app.engineForTest = null
        }
    }

    @Test
    fun processBoundaryProbeRestoresBothConfirmedSelections() = runBlocking {
        val mode = InstrumentationRegistry.getArguments().getString("stage1i2aSettings")
        assumeTrue(mode == "seed" || mode == "restore")
        val settings = SettingsRepository(SharedPreferencesSettingsStorage(app, "stage1i2a_device_fixture"), scope)
        settings.restored()
        if (mode == "seed") {
            settings.selectTheme(ThemeId.Nordic)
            settings.selectStationInteraction(StationInteraction.PlayButtonOnly)
            withTimeout(10_000) {
                settings.state.first { it.pendingTheme == null && it.pendingInteraction == null }
            }
        }
        assertEquals(AppSettings(ThemeId.Nordic, StationInteraction.PlayButtonOnly), settings.state.value.confirmed)
        assertEquals(SettingsSource.Stored, settings.state.value.source)
        assertEquals(SettingsSource.Stored, settings.state.value.interactionSource)
    }

    @Test
    fun updateOptInAndAutomaticAttemptSurviveRestartWithoutStartupTrafficByDefault() = runBlocking<Unit> {
        val calls = AtomicInteger()
        fun create(): UpdateCoordinator {
            val storage = UpdateStorage(app, name)
            return UpdateCoordinator(CoroutineScope(scope.coroutineContext + Dispatchers.Main.immediate),
                storage::read, storage::commit, {
                    calls.incrementAndGet()
                    Release("v1.0.1", "Patch", "")
                }, startupDelay = 50)
        }
        val updates = create()
        app.testUpdates = updates
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                withTimeout(5000) { updates.state.first { !it.saving } }
                delay(250)
                assertFalse(updates.state.value.automatic)
                assertEquals(0, calls.get())
                scenario.onActivity { updates.setAutomatic(true) }
                withTimeout(5000) { updates.state.first { it.result is CheckResult.Available } }
                scenario.onActivity { updates.dismiss() }
            }
            val restored = create()
            app.testUpdates = restored
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                assertTrue(withTimeout(5000) { restored.state.first { !it.saving } }.automatic)
                delay(250)
                assertEquals(1, calls.get())
                scenario.onActivity { restored.setAutomatic(false) }
                withTimeout(5000) { restored.state.first { !it.saving } }
            }
            assertFalse(withTimeout(5000) { create().state.first { !it.saving } }.automatic)
        } finally {
            app.testUpdates = null
        }
    }

    @Test
    fun legacyRestoreCannotSeedOrReplaceInstallationPreferences() {
        val legacy = app.getSharedPreferences(name, Context.MODE_PRIVATE)
        val local = UpdateStorage(app, name)
        assertNull(local.read("automatic_v1"))
        assertTrue(legacy.edit().putBoolean("automatic_v1", true).putLong("attempt_v1", Long.MAX_VALUE)
            .putString("skipped_v1", "3.0.0").commit())
        for (key in legacy.all.keys) assertNull(local.read(key))
        assertTrue(local.commit("automatic_v1", true))
        assertTrue(legacy.edit().putBoolean("automatic_v1", false).commit())
        assertEquals(true, UpdateStorage(app, name).read("automatic_v1"))
        assertTrue(local.commit("automatic_v1", false))
        assertTrue(legacy.edit().putBoolean("automatic_v1", true).commit())
        assertEquals(false, UpdateStorage(app, name).read("automatic_v1"))
        assertTrue(File(app.noBackupFilesDir, "$name/automatic_v1").isFile)
    }

    @Test
    fun failedAtomicReplacementCannotLeakThroughSkipOrTimestamp() {
        val storage = UpdateStorage(app, name)
        assertTrue(storage.commit("automatic_v1", true))
        val blocker = File(app.noBackupFilesDir, "$name/automatic_v1.tmp")
        assertTrue(blocker.mkdir())
        assertFalse(storage.commit("automatic_v1", false))
        assertTrue(storage.commit("skipped_v1", "3.0.0"))
        assertTrue(storage.commit("attempt_v1", 123L))
        assertEquals(true, UpdateStorage(app, name).read("automatic_v1"))
        assertTrue(storage.commit("automatic_v1", false))
        assertEquals(false, UpdateStorage(app, name).read("automatic_v1"))
    }

    private fun repository() = SettingsRepository(SharedPreferencesSettingsStorage(app, name), scope)
}

internal suspend fun SettingsRepository.restored() = withTimeout(10_000) { state.first { it.isRestored } }

internal suspend fun SettingsRepository.settled() = withTimeout(10_000) { state.first { it.pendingTheme == null } }
