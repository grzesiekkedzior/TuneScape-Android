package io.github.grzesiekkedzior.tunescape.data.settings

import io.github.grzesiekkedzior.tunescape.model.AppSettings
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
    fun missingPreferenceUsesDarkAndAUserCanExplicitlySaveTheDefault() = runBlocking {
        val storage = MemoryThemeStorage()
        val settings = SettingsRepository(storage, worker)
        assertEquals(SettingsState(source = SettingsSource.Default), settings.restored())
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
        assertEquals(9, storage.commits.size)
    }

    @Test
    fun unsupportedIdentifiersAndTypesAreLeftIntactUntilAnExplicitSave() = runBlocking {
        for (raw in listOf("future-theme", "System", " ivory ", 2, true, setOf("dark"))) {
            val storage = MemoryThemeStorage(raw)
            val settings = SettingsRepository(storage, worker)
            assertEquals(SettingsState(source = SettingsSource.Invalid), settings.restored())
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
        assertEquals(SettingsState(source = SettingsSource.Unavailable), settings.restored())
        assertTrue(storage.commits.isEmpty())
        settings.selectTheme(ThemeId.Nordic)
        assertEquals(SettingsState(AppSettings(ThemeId.Nordic), SettingsSource.Stored), settings.settled())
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
        assertEquals(SettingsState(AppSettings(ThemeId.Classic), SettingsSource.Stored, saveFailed = true),
            settings.settled())
        storage.write = { true }
        settings.selectTheme(ThemeId.Ivory)
        assertEquals(SettingsState(AppSettings(ThemeId.Ivory), SettingsSource.Stored), settings.settled())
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
        assertEquals(SettingsState(AppSettings(ThemeId.Dark), SettingsSource.Stored), settings.settled())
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

private class MemoryThemeStorage(@Volatile var raw: Any? = null) : ThemeSettingsStorage {
    val commits = CopyOnWriteArrayList<String>()
    var failRead = false
    @Volatile var write: (String) -> Boolean = { true }

    override fun readThemeValue(): Any? {
        check(!failRead)
        return raw
    }

    override fun commitTheme(id: String): Boolean {
        commits += id
        return write(id).also { if (it) raw = id }
    }
}
