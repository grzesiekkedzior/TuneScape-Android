package io.github.grzesiekkedzior.tunescape.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.data.artwork.ARTWORK_DISK_BUDGET
import io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkClearResult
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsState
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType
import io.github.grzesiekkedzior.tunescape.ui.theme.UiVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeDivider
import io.github.grzesiekkedzior.tunescape.ui.theme.surfaceDetails

@Composable
internal fun ArtworkSettings(settings: SettingsState, store: StationArtworkStore, onArtwork: (Boolean) -> Unit) {
    val state by store.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var confirm by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(store, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { store.observeDiskUsage() }
    }
    ScreenSectionHeader(stringResource(R.string.artwork_storage))
    Row(
        Modifier.fillMaxWidth().heightIn(min = Metrics.touch)
            .surfaceDetails(UiVisuals.components.settingsRow, UiColors.divider)
            .toggleable(settings.selectedArtwork, role = Role.Switch, onValueChange = onArtwork)
            .testTag("station-artwork-switch").padding(horizontal = 4.dp, vertical = Metrics.compact),
        horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.station_artwork), style = UiType.body, color = UiColors.text)
            Text(stringResource(R.string.station_artwork_description), style = UiType.technical, color = UiColors.secondary)
        }
        Switch(settings.selectedArtwork, onCheckedChange = null)
    }
    ThemeDivider()
    if (settings.pendingArtwork != null || settings.artworkSaveFailed) {
        val message = if (settings.artworkSaveFailed) R.string.artwork_save_failed else R.string.artwork_saving
        ArtworkStatus(stringResource(message), settings.artworkSaveFailed)
    }
    val limit = ARTWORK_DISK_BUDGET / MIB
    val usage = state.usage
    val usageLabel = when {
        usage != null && usage.bytes < MIB -> stringResource(R.string.artwork_usage_kib, usage.bytes / 1024.0, limit)
        usage != null -> stringResource(R.string.artwork_usage_mib, usage.bytes.toDouble() / MIB, limit)
        state.usageMeasured -> stringResource(R.string.artwork_usage_unavailable, limit)
        else -> stringResource(R.string.artwork_usage_loading, limit)
    }
    SettingsLine(stringResource(R.string.artwork_cache), usageLabel)
    Column(
        Modifier.fillMaxWidth().heightIn(min = Metrics.touch)
            .surfaceDetails(UiVisuals.components.settingsRow, UiColors.divider)
            .clickable(enabled = !state.clearing, role = Role.Button) { confirm = true }
            .testTag("clear-artwork-cache").padding(horizontal = 4.dp, vertical = Metrics.gap),
    ) {
        Text(stringResource(R.string.artwork_clear), style = UiType.body, color = UiColors.text)
        Text(stringResource(R.string.artwork_clear_description), style = UiType.technical, color = UiColors.secondary)
    }
    val message = when {
        state.clearing -> R.string.artwork_clearing
        state.clearResult == ArtworkClearResult.Cleared -> R.string.artwork_cleared
        state.clearResult == ArtworkClearResult.Incomplete -> R.string.artwork_clear_failed
        else -> null
    }
    if (message != null) ArtworkStatus(stringResource(message), state.clearResult == ArtworkClearResult.Incomplete)
    ThemeDivider()
    if (confirm && !state.clearing) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.artwork_clear_confirm), color = UiColors.text) },
            text = { Text(stringResource(R.string.artwork_clear_description), color = UiColors.secondary) },
            confirmButton = {
                TextButton(onClick = { confirm = false; store.clearCache() }) {
                    Text(stringResource(R.string.artwork_clear_action), color = UiColors.action)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.artwork_clear_cancel)) }
            },
            containerColor = UiColors.elevated,
        )
    }
}

@Composable
private fun ArtworkStatus(message: String, error: Boolean) {
    Text(message, Modifier.fillMaxWidth().padding(vertical = Metrics.compact)
        .semantics { liveRegion = LiveRegionMode.Polite }, style = UiType.body,
        color = if (error) UiColors.error else UiColors.secondary)
}

private const val MIB = 1024L * 1024
