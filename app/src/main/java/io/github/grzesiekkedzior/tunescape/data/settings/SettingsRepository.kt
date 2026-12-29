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
    val artworkSource: SettingsSource = SettingsSource.Loading,
    val pendingArtwork: Boolean? = null,
    val artworkSaveFailed: Boolean = false,
) {
    val selectedTheme: ThemeId get() = pendingTheme ?: confirmed.theme
    val selectedInteraction: StationInteraction get() = pendingInteraction ?: confirmed.stationInteraction
    val isRestored: Boolean get() = source != SettingsSource.Loading
    val selectedArtwork: Boolean get() = pendingArtwork ?: confirmed.artworkEnabled
}

/** Blocking operations used only by the repository's IO worker. */
internal interface SettingsStorage {
    fun readThemeValue(): Any?
    fun commitTheme(id: String): Boolean
    fun readInteractionValue(): Any?
    fun commitInteraction(id: String): Boolean
    fun readArtworkValue(): Any?
    fun commitArtwork(enabled: Boolean): Boolean
}

/** Owns confirmed settings and serializes the latest requested preview into platform storage. */
internal class SettingsRepository(
    private val storage: SettingsStorage,
    scope: CoroutineScope,
    private val setArtworkAdmission: (Boolean) -> Unit = {},
) {
    private val lock = Any()
    private val wakeups = Channel<Unit>(Channel.CONFLATED)
    private var queuedTheme: ThemeId? = null
    private var queuedInteraction: StationInteraction? = null
    private var queuedArtwork: Boolean? = null
    private var themeCommitFailed = false
    private var interactionCommitFailed = false
    private var artworkCommitFailed = false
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
            val (artwork, artworkSource) = restore(true, storage::readArtworkValue) { it as? Boolean }
            synchronized(lock) {
                publishArtwork(current.value.copy(
                    confirmed = AppSettings(theme, interaction, artwork),
                    source = themeSource,
                    interactionSource = interactionSource,
                    artworkSource = artworkSource,
                ))
            }
            for (signal in wakeups) {
                saveTheme()
                saveInteraction()
                saveArtwork()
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

    fun selectArtwork(enabled: Boolean) {
        synchronized(lock) {
            val snapshot = current.value
            if (enabled == snapshot.pendingArtwork) return
            if (snapshot.pendingArtwork == null && isArtworkConfirmed(enabled)) return
            queuedArtwork = enabled
            publishArtwork(snapshot.copy(pendingArtwork = enabled, artworkSaveFailed = false))
            wakeups.trySend(Unit)
        }
    }

    private fun publishArtwork(snapshot: SettingsState) {
        if (snapshot.artworkSource != SettingsSource.Loading) {
            setArtworkAdmission(snapshot.selectedArtwork)
        }
        current.value = snapshot
    }

    private fun <T> restore(default: T, read: () -> Any?, decode: (Any) -> T?): Pair<T, SettingsSource> = try {
        val raw = read()
        val stored = raw?.let(decode)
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

    private fun saveArtwork() {
        val enabled = synchronized(lock) {
            val latest = queuedArtwork ?: return
            queuedArtwork = null
            if (isArtworkConfirmed(latest)) {
                publishArtwork(current.value.copy(pendingArtwork = null))
                return
            }
            latest
        }
        val saved = commit { storage.commitArtwork(enabled) }
        synchronized(lock) {
            artworkCommitFailed = !saved
            val snapshot = current.value
            publishArtwork(snapshot.copy(
                confirmed = if (saved) snapshot.confirmed.copy(artworkEnabled = enabled) else snapshot.confirmed,
                artworkSource = if (saved) SettingsSource.Stored else snapshot.artworkSource,
                pendingArtwork = queuedArtwork,
                artworkSaveFailed = !saved && queuedArtwork == null,
            ))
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

    private fun isArtworkConfirmed(enabled: Boolean): Boolean =
        !artworkCommitFailed && current.value.artworkSource == SettingsSource.Stored &&
            current.value.confirmed.artworkEnabled == enabled
}
