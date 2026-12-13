package io.github.grzesiekkedzior.tunescape.data.settings

import io.github.grzesiekkedzior.tunescape.model.AppSettings
import io.github.grzesiekkedzior.tunescape.model.StationInteraction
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
    val interactionSource: SettingsSource = SettingsSource.Loading,
    val pendingInteraction: StationInteraction? = null,
    val interactionSaveFailed: Boolean = false,
) {
    val selectedTheme: ThemeId get() = pendingTheme ?: confirmed.theme
    val selectedInteraction: StationInteraction get() = pendingInteraction ?: confirmed.stationInteraction
    val isRestored: Boolean get() = source != SettingsSource.Loading
}

/** Blocking operations used only by the repository's IO worker. */
internal interface SettingsStorage {
    fun readThemeValue(): Any?
    fun commitTheme(id: String): Boolean
    fun readInteractionValue(): Any?
    fun commitInteraction(id: String): Boolean
}

/** Owns confirmed settings and serializes the latest requested preview into platform storage. */
internal class SettingsRepository(private val storage: SettingsStorage, scope: CoroutineScope) {
    private val lock = Any()
    private val wakeups = Channel<Unit>(Channel.CONFLATED)
    private var queuedTheme: ThemeId? = null
    private var queuedInteraction: StationInteraction? = null
    private var themeCommitFailed = false
    private var interactionCommitFailed = false
    private val current = MutableStateFlow(SettingsState())
    val state = current.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            val (theme, themeSource) = restore(ThemeId.Dark, storage::readThemeValue) { id ->
                ThemeId.entries.firstOrNull { it.id == id }
            }
            val (interaction, interactionSource) = restore(StationInteraction.EntireRow, storage::readInteractionValue) { id ->
                StationInteraction.entries.firstOrNull { it.id == id }
            }
            synchronized(lock) {
                current.value = current.value.copy(
                    confirmed = AppSettings(theme, interaction),
                    source = themeSource,
                    interactionSource = interactionSource,
                )
            }
            for (signal in wakeups) {
                saveTheme()
                saveInteraction()
            }
        }
    }

    fun selectTheme(theme: ThemeId) {
        synchronized(lock) {
            val snapshot = current.value
            if (theme == snapshot.pendingTheme) return
            if (snapshot.pendingTheme == null && isThemeConfirmed(theme)) return
            queuedTheme = theme
            current.value = snapshot.copy(pendingTheme = theme, saveFailed = false)
            wakeups.trySend(Unit)
        }
    }

    fun selectStationInteraction(mode: StationInteraction) {
        synchronized(lock) {
            val snapshot = current.value
            if (mode == snapshot.pendingInteraction) return
            if (snapshot.pendingInteraction == null && isInteractionConfirmed(mode)) return
            queuedInteraction = mode
            current.value = snapshot.copy(pendingInteraction = mode, interactionSaveFailed = false)
            wakeups.trySend(Unit)
        }
    }

    private fun <T> restore(default: T, read: () -> Any?, decode: (String) -> T?): Pair<T, SettingsSource> = try {
        val raw = read()
        val stored = (raw as? String)?.let(decode)
        when {
            stored != null -> stored to SettingsSource.Stored
            raw == null -> default to SettingsSource.Default
            else -> default to SettingsSource.Invalid
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: RuntimeException) {
        default to SettingsSource.Unavailable
    }

    private fun saveTheme() {
        val theme = synchronized(lock) {
            val latest = queuedTheme ?: return
            queuedTheme = null
            if (isThemeConfirmed(latest)) {
                current.value = current.value.copy(pendingTheme = null)
                return
            }
            latest
        }
        val saved = commit { storage.commitTheme(theme.id) }
        synchronized(lock) {
            themeCommitFailed = !saved
            val snapshot = current.value
            current.value = snapshot.copy(
                confirmed = if (saved) snapshot.confirmed.copy(theme = theme) else snapshot.confirmed,
                source = if (saved) SettingsSource.Stored else snapshot.source,
                pendingTheme = queuedTheme,
                saveFailed = !saved && queuedTheme == null,
            )
        }
    }

    private fun saveInteraction() {
        val mode = synchronized(lock) {
            val latest = queuedInteraction ?: return
            queuedInteraction = null
            if (isInteractionConfirmed(latest)) {
                current.value = current.value.copy(pendingInteraction = null)
                return
            }
            latest
        }
        val saved = commit { storage.commitInteraction(mode.id) }
        synchronized(lock) {
            interactionCommitFailed = !saved
            val snapshot = current.value
            current.value = snapshot.copy(
                confirmed = if (saved) snapshot.confirmed.copy(stationInteraction = mode) else snapshot.confirmed,
                interactionSource = if (saved) SettingsSource.Stored else snapshot.interactionSource,
                pendingInteraction = queuedInteraction,
                interactionSaveFailed = !saved && queuedInteraction == null,
            )
        }
    }

    private fun commit(write: () -> Boolean): Boolean = try {
        write()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: RuntimeException) {
        false
    }

    private fun isThemeConfirmed(theme: ThemeId): Boolean =
        !themeCommitFailed && current.value.source == SettingsSource.Stored && current.value.confirmed.theme == theme

    private fun isInteractionConfirmed(mode: StationInteraction): Boolean =
        !interactionCommitFailed && current.value.interactionSource == SettingsSource.Stored &&
            current.value.confirmed.stationInteraction == mode
}
