package io.github.grzesiekkedzior.tunescape.data.settings

import io.github.grzesiekkedzior.tunescape.model.AppSettings
import io.github.grzesiekkedzior.tunescape.model.StationInteraction
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemePalettes
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class SettingsRepositoryTest {
    private val worker = CoroutineScope(SupervisorJob())

    @After
    fun stopWorker() = worker.cancel()

    @Test
    fun artworkDefaultsToEnabledAndInvalidTypesAreUntouchedUntilAnExplicitSave() = runBlocking {
        for (original in listOf(null, "false", 0, false)) {
            val storage = MemoryThemeStorage().apply { artwork = original }
            val admission = CopyOnWriteArrayList<Boolean>()
            val settings = SettingsRepository(storage, worker) { admission += it }
            val restored = settings.restored()
            assertEquals(original != false, restored.selectedArtwork)
            assertEquals(when (original) {
                null -> SettingsSource.Default
                false -> SettingsSource.Stored
                else -> SettingsSource.Invalid
            }, restored.artworkSource)
            assertEquals(listOf(original != false), admission)
            assertEquals(original, storage.artwork)
            if (original != false) {
                settings.selectArtwork(false)
                assertFalse(settings.allSettled().confirmed.artworkEnabled)
                assertEquals(false, storage.artwork)
                assertEquals(listOf(false), storage.artworkCommits)
            }
            assertFalse(SettingsRepository(storage, worker).restored().selectedArtwork)
        }
    }

    @Test
    fun failedArtworkMutationClosesThenRestoresAdmissionAndOtherSettingsStillCommit() = runBlocking {
        val gate = CommitGate()
        val storage = MemoryThemeStorage("dark").apply {
            artwork = true
            writeArtwork = { gate.waitForRelease(); false }
        }
        val admission = CopyOnWriteArrayList<Boolean>()
        val settings = SettingsRepository(storage, worker) { admission += it }
        settings.restored()
        try {
            settings.selectArtwork(false)
            gate.awaitEntry()
            assertFalse(settings.state.value.selectedArtwork)
            assertTrue(settings.state.value.confirmed.artworkEnabled)
            settings.selectStationInteraction(StationInteraction.PlayButtonOnly)
            settings.selectTheme(ThemeId.Ivory)
        } finally {
            gate.release()
        }
        val settled = settings.allSettled()
        assertTrue(settled.artworkSaveFailed)
        assertEquals(listOf(true, false, true), admission)
        assertEquals(AppSettings(ThemeId.Ivory, StationInteraction.PlayButtonOnly, true), settled.confirmed)
        assertEquals(settled.confirmed, SettingsRepository(storage, worker).restored().confirmed)
    }

    @Test
    fun threeSimultaneousKeysRetainOneLatestPendingValueEach() = runBlocking {
        val gate = CommitGate()
        val storage = MemoryThemeStorage("dark").apply {
            artwork = true
            write = { if (it == "classic") gate.waitForRelease(); true }
        }
        val settings = SettingsRepository(storage, worker)
        settings.restored()
        try {
            settings.selectTheme(ThemeId.Classic)
            gate.awaitEntry()
            repeat(30) { index ->
                settings.selectArtwork(index % 2 == 0)
                settings.selectTheme(ThemeId.entries[index % ThemeId.entries.size])
                settings.selectStationInteraction(StationInteraction.entries[index % 2])
            }
            assertEquals(false, settings.state.value.pendingArtwork)
            assertTrue(storage.artworkCommits.isEmpty())
        } finally {
            gate.release()
        }
        val confirmed = settings.allSettled().confirmed
        assertEquals(AppSettings(ThemeId.entries[29 % ThemeId.entries.size], StationInteraction.PlayButtonOnly, false), confirmed)
        assertEquals(listOf(false), storage.artworkCommits)
        assertEquals(confirmed, SettingsRepository(storage, worker).restored().confirmed)
    }

    @Test
    fun interactionIdsRoundTripAndUnsupportedDataRemainsUntilSelection() = runBlocking {
        assertEquals(listOf("entire_row", "play_button_only"), StationInteraction.entries.map { it.id })
        val storage = MemoryThemeStorage()
        val settings = SettingsRepository(storage, worker)
        assertEquals(StationInteraction.EntireRow, settings.restored().selectedInteraction)
        for (invalid in listOf("future_mode", false)) {
            storage.interaction = invalid
            val reopened = SettingsRepository(storage, worker)
            assertEquals(SettingsSource.Invalid, reopened.restored().interactionSource)
            assertEquals(StationInteraction.EntireRow, reopened.state.value.selectedInteraction)
            assertEquals(invalid, storage.interaction)
        }
        for (mode in StationInteraction.entries.reversed()) {
            settings.selectStationInteraction(mode)
            assertEquals(mode, settings.allSettled().confirmed.stationInteraction)
            assertEquals(mode.id, storage.interaction)
            assertEquals(mode, SettingsRepository(storage, worker).restored().selectedInteraction)
        }
        settings.selectStationInteraction(StationInteraction.EntireRow)
        assertNull(settings.state.value.pendingInteraction)
        assertEquals(listOf("play_button_only", "entire_row"), storage.interactionCommits)
    }

    @Test
    fun failedThemeAndSuccessfulInteractionSettleIndependently() = runBlocking {
        val storage = MemoryThemeStorage("classic").apply { write = { false } }
        val settings = SettingsRepository(storage, worker)
        settings.restored()
        settings.selectTheme(ThemeId.Nordic)
        settings.selectStationInteraction(StationInteraction.PlayButtonOnly)
        val end = settings.allSettled()
        assertTrue(end.saveFailed)
        assertFalse(end.interactionSaveFailed)
        assertEquals(AppSettings(ThemeId.Classic, StationInteraction.PlayButtonOnly), end.confirmed)
        assertEquals(end.confirmed, SettingsRepository(storage, worker).restored().confirmed)
    }

    @Test
    fun failedInteractionAndSuccessfulThemeSettleIndependently() = runBlocking {
        val storage = MemoryThemeStorage("classic").apply {
            interaction = "entire_row"
            writeInteraction = { false }
        }
        val settings = SettingsRepository(storage, worker)
        settings.restored()
        settings.selectStationInteraction(StationInteraction.PlayButtonOnly)
        settings.selectTheme(ThemeId.Ivory)
        val end = settings.allSettled()
        assertFalse(end.saveFailed)
        assertTrue(end.interactionSaveFailed)
        assertEquals(AppSettings(ThemeId.Ivory, StationInteraction.EntireRow), end.confirmed)
        assertEquals(end.confirmed, SettingsRepository(storage, worker).restored().confirmed)
    }

    @Test
    fun alternatingRequestsKeepTheLatestChoiceForEachKeyWhileACommitIsActive() = runBlocking {
        val storage = MemoryThemeStorage("dark")
        val gate = CommitGate()
        storage.write = { id -> if (id == "classic") gate.waitForRelease(); true }
        val settings = SettingsRepository(storage, worker)
        settings.restored()
        try {
            settings.selectTheme(ThemeId.Classic)
            gate.awaitEntry()
            repeat(32) { index ->
                settings.selectStationInteraction(StationInteraction.entries[index % 2])
                settings.selectTheme(ThemeId.entries[index % ThemeId.entries.size])
            }
            settings.selectTheme(ThemeId.Nordic)
            settings.selectStationInteraction(StationInteraction.PlayButtonOnly)
            assertEquals(ThemeId.Nordic, settings.state.value.pendingTheme)
            assertEquals(StationInteraction.PlayButtonOnly, settings.state.value.pendingInteraction)
            assertEquals(listOf("classic"), storage.commits)
            assertTrue(storage.interactionCommits.isEmpty())
        } finally {
            gate.release()
        }
        assertEquals(AppSettings(ThemeId.Nordic, StationInteraction.PlayButtonOnly), settings.allSettled().confirmed)
        assertEquals(listOf("classic", "nordic"), storage.commits)
        assertEquals(listOf("play_button_only"), storage.interactionCommits)
    }

    @Test
    fun missingPreferenceUsesDarkAndAUserCanExplicitlySaveTheDefault() = runBlocking {
        val storage = MemoryThemeStorage()
        val settings = SettingsRepository(storage, worker)
        assertEquals(SettingsState(source = SettingsSource.Default, interactionSource = SettingsSource.Default, artworkSource = SettingsSource.Default), settings.restored())
        assertTrue(storage.commits.isEmpty())
        settings.selectTheme(ThemeId.Dark)
        assertEquals(SettingsSource.Stored, settings.settled().source)
        assertEquals(listOf("dark"), storage.commits)
    }

    @Test
    fun everyIdentifierRoundTripsAndSystemRemainsASelection() = runBlocking {
        val storage = MemoryThemeStorage()
        val settings = SettingsRepository(storage, worker)
        settings.restored()
        for (theme in ThemeId.entries) {
            settings.selectTheme(theme)
            assertEquals(AppSettings(theme), settings.settled().confirmed)
            assertEquals(theme.id, storage.raw)
            assertEquals(AppSettings(theme), SettingsRepository(storage, worker).restored().confirmed)
        }
        assertEquals(ThemeId.entries.map { it.id }, storage.commits)
        settings.selectTheme(ThemeId.System)
        val selected = settings.settled().selectedTheme
        assertFalse(ThemePalettes.resolve(selected, systemIsDark = false).isDark)
        assertTrue(ThemePalettes.resolve(selected, systemIsDark = true).isDark)
        assertEquals(ThemeId.System, settings.state.value.confirmed.theme)
        assertEquals("system", storage.raw)
        assertEquals(ThemeId.entries.size + 1, storage.commits.size)
    }

    @Test
    fun unsupportedIdentifiersAndTypesAreLeftIntactUntilAnExplicitSave() = runBlocking {
        for (raw in listOf("future-theme", "System", " ivory ", 2, true, setOf("dark"))) {
            val storage = MemoryThemeStorage(raw)
            val settings = SettingsRepository(storage, worker)
            assertEquals(SettingsState(source = SettingsSource.Invalid, interactionSource = SettingsSource.Default, artworkSource = SettingsSource.Default), settings.restored())
            assertEquals(raw, storage.raw)
            assertTrue(storage.commits.isEmpty())
            settings.selectTheme(ThemeId.Ivory)
            assertEquals(AppSettings(ThemeId.Ivory), settings.settled().confirmed)
            assertEquals("ivory", storage.raw)
        }
    }

    @Test
    fun readExceptionFallsBackWithoutWritingAndAnExplicitRetryCanRecover() = runBlocking {
        val storage = MemoryThemeStorage().apply { failRead = true }
        val settings = SettingsRepository(storage, worker)
        assertEquals(SettingsState(source = SettingsSource.Unavailable, interactionSource = SettingsSource.Default, artworkSource = SettingsSource.Default), settings.restored())
        assertTrue(storage.commits.isEmpty())
        settings.selectTheme(ThemeId.Nordic)
        assertEquals(SettingsState(AppSettings(ThemeId.Nordic), SettingsSource.Stored, interactionSource = SettingsSource.Default, artworkSource = SettingsSource.Default), settings.settled())
    }

    @Test
    fun observedPreviewRollsBackOnFalseAndCanBeSavedOnRetry() = runBlocking {
        val storage = MemoryThemeStorage("classic")
        val block = CommitGate()
        storage.write = { block.waitForRelease(); false }
        val settings = SettingsRepository(storage, worker)
        settings.restored()
        try {
            settings.selectTheme(ThemeId.Ivory)
            block.awaitEntry()
            val preview = withTimeout(5_000) { settings.state.first { it.pendingTheme == ThemeId.Ivory } }
            assertEquals(ThemeId.Ivory, preview.selectedTheme)
            assertEquals(ThemeId.Classic, preview.confirmed.theme)
        } finally {
            block.release()
        }
        assertEquals(SettingsState(AppSettings(ThemeId.Classic), SettingsSource.Stored, saveFailed = true, interactionSource = SettingsSource.Default, artworkSource = SettingsSource.Default),
            settings.settled())
        storage.write = { true }
        settings.selectTheme(ThemeId.Ivory)
        assertEquals(SettingsState(AppSettings(ThemeId.Ivory), SettingsSource.Stored, interactionSource = SettingsSource.Default, artworkSource = SettingsSource.Default), settings.settled())
    }

    @Test
    fun supersededSuccessBecomesTheRollbackTargetIfTheLatestCommitThrows() = runBlocking {
        val storage = MemoryThemeStorage("dark")
        val block = CommitGate()
        storage.write = {
            when (it) {
                "nordic" -> { block.waitForRelease(); true }
                else -> throw IllegalStateException("Fixture write failure")
            }
        }
        val settings = SettingsRepository(storage, worker)
        settings.restored()
        try {
            settings.selectTheme(ThemeId.Nordic)
            block.awaitEntry()
            settings.selectTheme(ThemeId.Ivory)
            assertEquals(ThemeId.Ivory, settings.state.value.selectedTheme)
        } finally {
            block.release()
        }
        val settled = settings.settled()
        assertTrue(settled.saveFailed)
        assertEquals(ThemeId.Nordic, settled.selectedTheme)
        assertEquals("nordic", storage.raw)
        assertEquals(listOf("nordic", "ivory"), storage.commits)
    }

    @Test
    fun failedSupersededCommitDoesNotDisplaceLatestPreviewOrSkipRepair() = runBlocking {
        val storage = MemoryThemeStorage("dark")
        val block = CommitGate()
        storage.write = { id ->
            if (id == "nordic") {
                block.waitForRelease()
                storage.raw = id // Model platform memory updating before a failed disk write.
                false
            } else true
        }
        val settings = SettingsRepository(storage, worker)
        settings.restored()
        try {
            settings.selectTheme(ThemeId.Nordic)
            block.awaitEntry()
            settings.selectTheme(ThemeId.Dark)
            assertEquals(ThemeId.Dark, settings.state.value.selectedTheme)
        } finally {
            block.release()
        }
        assertEquals(SettingsState(AppSettings(ThemeId.Dark), SettingsSource.Stored, interactionSource = SettingsSource.Default, artworkSource = SettingsSource.Default), settings.settled())
        assertEquals(listOf("nordic", "dark"), storage.commits)
        assertEquals("dark", storage.raw)
    }

    @Test
    fun concurrentSelectionsConflateAndRepeatedFinalSelectionDoesNotWrite() = runBlocking {
        val storage = MemoryThemeStorage("dark")
        val block = CommitGate()
        storage.write = { id ->
            if (id == "classic") block.waitForRelease()
            true
        }
        val settings = SettingsRepository(storage, worker)
        settings.restored()
        try {
            settings.selectTheme(ThemeId.Dark)
            assertNull(settings.state.value.pendingTheme)
            settings.selectTheme(ThemeId.Classic)
            block.awaitEntry()
            coroutineScope {
                repeat(100) { index ->
                    launch(Dispatchers.Default) {
                        settings.selectTheme(ThemeId.entries[index % ThemeId.entries.size])
                    }
                }
            }
            repeat(8) { settings.selectTheme(ThemeId.Obsidian) }
            assertEquals(ThemeId.Obsidian, settings.state.value.pendingTheme)
            assertEquals(listOf("classic"), storage.commits)
        } finally {
            block.release()
        }
        assertEquals(ThemeId.Obsidian, settings.settled().confirmed.theme)
        settings.selectTheme(ThemeId.Obsidian)
        assertNull(settings.state.value.pendingTheme)
        assertEquals(listOf("classic", "obsidian"), storage.commits)
    }

    private suspend fun SettingsRepository.restored() = withTimeout(5_000) { state.first { it.isRestored } }

    private suspend fun SettingsRepository.settled() = withTimeout(5_000) { state.first { it.pendingTheme == null } }

    private suspend fun SettingsRepository.allSettled() = withTimeout(5_000) {
        state.first { it.pendingTheme == null && it.pendingInteraction == null && it.pendingArtwork == null }
    }

    private class CommitGate {
        private val entered = CountDownLatch(1)
        private val released = CountDownLatch(1)

        fun waitForRelease() {
            entered.countDown()
            check(released.await(5, TimeUnit.SECONDS))
        }

        fun awaitEntry() = assertTrue(entered.await(5, TimeUnit.SECONDS))
        fun release() = released.countDown()
    }
}

internal suspend fun withRestoredThemeSettings(check: suspend (SettingsRepository) -> Unit) = coroutineScope {
    val scope = CoroutineScope(coroutineContext + SupervisorJob(coroutineContext[Job]))
    try {
        val settings = SettingsRepository(MemoryThemeStorage("dark"), scope)
        settings.state.first { it.isRestored }
        check(settings)
    } finally {
        scope.cancel()
    }
}

private class MemoryThemeStorage(@Volatile var raw: Any? = null) : SettingsStorage {
    val commits = CopyOnWriteArrayList<String>()
    val interactionCommits = CopyOnWriteArrayList<String>()
    var failRead = false
    @Volatile var write: (String) -> Boolean = { true }
    @Volatile var interaction: Any? = null
    @Volatile var writeInteraction: (String) -> Boolean = { true }
    @Volatile var artwork: Any? = null
    @Volatile var writeArtwork: (Boolean) -> Boolean = { true }
    val artworkCommits = CopyOnWriteArrayList<Boolean>()

    override fun readArtworkValue(): Any? = artwork
    override fun commitArtwork(enabled: Boolean): Boolean {
        artworkCommits += enabled
        return writeArtwork(enabled).also { if (it) artwork = enabled }
    }

    override fun readInteractionValue(): Any? = interaction
    override fun commitInteraction(id: String): Boolean {
        interactionCommits += id
        return writeInteraction(id).also { if (it) interaction = id }
    }

    override fun readThemeValue(): Any? {
        check(!failRead)
        return raw
    }

    override fun commitTheme(id: String): Boolean {
        commits += id
        return write(id).also { if (it) raw = id }
    }
}
