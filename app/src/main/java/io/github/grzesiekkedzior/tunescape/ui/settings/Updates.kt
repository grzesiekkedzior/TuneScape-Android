package io.github.grzesiekkedzior.tunescape.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.grzesiekkedzior.tunescape.BuildConfig
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.TuneScapeApplication
import io.github.grzesiekkedzior.tunescape.data.updates.CheckResult
import io.github.grzesiekkedzior.tunescape.data.updates.UpdateCoordinator
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeDivider
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType

@Composable
internal fun UpdateSettings() {
    val updates = (LocalContext.current.applicationContext as TuneScapeApplication).updates
    val state by updates.state.collectAsStateWithLifecycle()
    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenSectionHeader(stringResource(R.string.updates))
        SettingsLine(stringResource(R.string.installed_version), BuildConfig.VERSION_NAME)
        Row(
            Modifier.fillMaxWidth().heightIn(min = Metrics.touch)
                .toggleable(state.automatic, enabled = !state.saving, role = Role.Switch,
                    onValueChange = updates::setAutomatic)
                .padding(horizontal = 4.dp, vertical = Metrics.gap),
            horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.automatic_updates), style = UiType.body, color = UiColors.text)
                Text(stringResource(R.string.automatic_details), style = UiType.technical, color = UiColors.secondary)
            }
            Switch(state.automatic, null, enabled = !state.saving)
        }
        ThemeDivider()
        state.unsavedAutomatic?.let { requested ->
            val message = if (state.confirmedAutomatic) R.string.update_disable_failed else R.string.update_enable_failed
            Text(stringResource(message), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = UiColors.error)
            TextButton(onClick = { updates.setAutomatic(requested) }) {
                Text(stringResource(R.string.retry_update_save), color = UiColors.action)
            }
        }
        if (state.saveFailed) Text(stringResource(R.string.update_save_failed), color = UiColors.error)
        val checking = state.result == CheckResult.Checking
        Text(
            stringResource(if (checking) R.string.checking_updates else R.string.check_updates),
            Modifier.fillMaxWidth().heightIn(min = Metrics.touch)
                .clickable(enabled = !checking, role = Role.Button, onClick = updates::manualCheck)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 4.dp, vertical = Metrics.gap),
            style = UiType.body, color = UiColors.action,
        )
        ThemeDivider()
    }
}

@Composable
internal fun UpdateDialog(updates: UpdateCoordinator) {
    val state by updates.state.collectAsStateWithLifecycle()
    val result = state.result ?: return
    if (result == CheckResult.Checking) return
    val context = LocalContext.current
    val title = when (result) {
        is CheckResult.Available -> R.string.update_available
        CheckResult.Current -> R.string.update_current
        else -> R.string.update_failed
    }
    AlertDialog(
        onDismissRequest = updates::dismiss,
        containerColor = UiColors.elevated,
        title = { Text(stringResource(title), color = UiColors.text) },
        text = if (result is CheckResult.Available) {
            {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SettingsLine(stringResource(R.string.installed_version), BuildConfig.VERSION_NAME)
                    SettingsLine(stringResource(R.string.latest_version), result.latest.toString())
                    ScreenSectionHeader(stringResource(R.string.update_notes))
                    Text(result.release.notes.ifBlank { stringResource(R.string.empty_notes) },
                        color = UiColors.text, style = UiType.body)
                }
            }
        } else null,
        confirmButton = {
            if (result is CheckResult.Available) {
                TextButton(onClick = {
                    if (context.openProjectPage(result.release.page)) updates.dismiss()
                }) {
                    Text(stringResource(R.string.update_download), color = UiColors.action)
                }
            } else {
                TextButton(onClick = updates::dismiss) {
                    Text(stringResource(R.string.update_close), color = UiColors.action)
                }
            }
        },
        dismissButton = {
            if (result is CheckResult.Available) {
                TextButton(onClick = updates::dismiss) {
                    Text(stringResource(R.string.update_later), color = UiColors.secondary)
                }
                TextButton(onClick = updates::skip) {
                    Text(stringResource(R.string.update_skip), color = UiColors.action)
                }
            }
        },
    )
}
