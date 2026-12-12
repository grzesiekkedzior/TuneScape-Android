package io.github.grzesiekkedzior.tunescape.data.settings

import io.github.grzesiekkedzior.tunescape.model.AppSettings
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class SettingsSource { Loading, Default, Stored, Invalid, Unavailable }

internal data class SettingsState(
    val confirmed: AppSettings = AppSettings(),
    val source: SettingsSource = SettingsSource.Loading,
    val pendingTheme: ThemeId? = null,
    val saveFailed: Boolean = false,
) {
    val selectedTheme: ThemeId get() = pendingTheme ?: confirmed.theme
    val isRestored: Boolean get() = source != SettingsSource.Loading
}

/** Blocking operations used only by the repository's IO worker. */
internal interface ThemeSettingsStorage {
    fun readThemeValue(): Any?
    fun commitTheme(id: String): Boolean
}

/** Owns confirmed settings and serializes the latest requested preview into platform storage. */
internal class SettingsRepository(private val storage: ThemeSettingsStorage, scope: CoroutineScope) {
    private val lock = Any()
    private val wakeups = Channel<Unit>(Channel.CONFLATED)
    private var queuedTheme: ThemeId? = null
    private var lastCommitFailed = false
    private val current = MutableStateFlow(SettingsState())
    val state = current.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            val restored = restore()
            synchronized(lock) {
                current.value = restored.copy(pendingTheme = current.value.pendingTheme)
            }
            for (signal in wakeups) saveLatest()
        }
    }

    fun selectTheme(theme: ThemeId) {
        synchronized(lock) {
            val snapshot = current.value
            if (theme == snapshot.pendingTheme) return
            if (snapshot.pendingTheme == null && isConfirmed(theme)) return
            queuedTheme = theme
            current.value = snapshot.copy(pendingTheme = theme, saveFailed = false)
            wakeups.trySend(Unit)
        }
    }

    private fun restore(): SettingsState = try {
        val raw = storage.readThemeValue()
        val stored = (raw as? String)?.let { id -> ThemeId.entries.firstOrNull { it.id == id } }
        when {
            stored != null -> SettingsState(AppSettings(stored), SettingsSource.Stored)
            raw == null -> SettingsState(source = SettingsSource.Default)
            else -> SettingsState(source = SettingsSource.Invalid)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: RuntimeException) {
        SettingsState(source = SettingsSource.Unavailable)
    }

    private fun saveLatest() {
        val theme = synchronized(lock) {
            val latest = queuedTheme ?: return
            queuedTheme = null
            if (isConfirmed(latest)) {
                current.value = current.value.copy(pendingTheme = null)
                return
            }
            latest
        }
        val saved = try {
            storage.commitTheme(theme.id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            false
        }
        synchronized(lock) {
            // A failed platform commit can still change its process-local cache.
            lastCommitFailed = !saved
            val snapshot = if (saved) SettingsState(AppSettings(theme), SettingsSource.Stored) else current.value
            current.value = snapshot.copy(
                pendingTheme = queuedTheme,
                saveFailed = !saved && queuedTheme == null,
            )
        }
    }

    private fun isConfirmed(theme: ThemeId): Boolean =
        !lastCommitFailed && current.value.source == SettingsSource.Stored && current.value.confirmed.theme == theme
}
