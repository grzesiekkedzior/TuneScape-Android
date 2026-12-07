package io.github.grzesiekkedzior.tunescape.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType

@Composable
internal fun SettingsScreen() {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Metrics.margin)
            .testTag("settings-screen"),
    ) {
        ScreenSectionHeader(stringResource(R.string.settings))
        SettingsLine(stringResource(R.string.appearance), stringResource(R.string.dark_appearance), emphasized = true)
        SettingsLine(stringResource(R.string.theme), stringResource(R.string.app_name))
        Spacer(Modifier.height(12.dp))
        ScreenSectionHeader(stringResource(R.string.about))
        SettingsLine(stringResource(R.string.license), stringResource(R.string.license_value))
        SettingsLine(stringResource(R.string.station_directory), stringResource(R.string.station_directory_value))
        SettingsLine(stringResource(R.string.privacy), stringResource(R.string.no_tracking))
        Text(stringResource(R.string.open_source_summary),
            Modifier.fillMaxWidth().padding(top = 52.dp, bottom = Metrics.sectionGap),
            style = UiType.body, color = UiColors.inactiveNavigation, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SettingsLine(label: String, value: String, emphasized: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Metrics.lineRow).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = UiType.body, color = UiColors.text)
        Text(value, Modifier.weight(1f), style = if (emphasized) UiType.body else UiType.technical,
            color = if (emphasized) UiColors.accent else UiColors.secondary, textAlign = TextAlign.End)
    }
    HorizontalDivider(color = UiColors.divider)
}
