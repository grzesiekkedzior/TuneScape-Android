package io.github.grzesiekkedzior.tunescape.ui.settings

import io.github.grzesiekkedzior.tunescape.playback.SleepDeadline
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsState
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.model.StationInteraction
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType
import io.github.grzesiekkedzior.tunescape.ui.theme.UiVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeDivider
import io.github.grzesiekkedzior.tunescape.ui.theme.surfaceDetails

@Composable
@OptIn(ExperimentalComposeUiApi::class)
internal fun SettingsScreen(
    settings: SettingsState,
    onSelect: ((ThemeId) -> Unit)?,
    onInteraction: ((StationInteraction) -> Unit)?,
    artwork: StationArtworkStore? = null,
    onArtwork: ((Boolean) -> Unit)? = null,
    sleepDeadline: SleepDeadline? = null,
    openTimer: () -> Unit = {},
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var interactionExpanded by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val settingsScroll = rememberScrollState()
    if (showAbout) {
        AboutScreen { showAbout = false }
        return
    }
    val selected = settings.selectedTheme
    val shownTheme = stringResource(selected.label)
    val themeValue = if (settings.pendingTheme != null) stringResource(R.string.theme_saving, shownTheme) else shownTheme
    val appearance = stringResource(if (UiColors.isDark) R.string.theme_dark else R.string.appearance_light)
    val expansion = stringResource(if (expanded) R.string.theme_expanded else R.string.theme_collapsed)
    Column(
        Modifier.fillMaxWidth().verticalScroll(settingsScroll).padding(horizontal = Metrics.margin)
            .testTag("settings-screen").semantics { testTagsAsResourceId = true },
    ) {
        ScreenSectionHeader(stringResource(R.string.settings))
        ScreenSectionHeader(stringResource(R.string.appearance))
        SettingsLine(stringResource(R.string.theme), themeValue, modifier = if (onSelect == null) Modifier else {
            Modifier.testTag("theme-selector").semantics(mergeDescendants = true) {
                stateDescription = expansion
            }.clickable(role = Role.Button) { expanded = !expanded }
        })
        if (selected == ThemeId.System) {
            Text(appearance, Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = Metrics.compact),
                style = UiType.technical, color = UiColors.secondary, textAlign = TextAlign.End)
        }
        if (settings.saveFailed) {
            Text(
                stringResource(R.string.theme_save_failed),
                Modifier.fillMaxWidth().padding(vertical = Metrics.gap)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = UiType.body, color = UiColors.error,
            )
        }
        if (expanded && onSelect != null) {
            Column(Modifier.selectableGroup()) {
                for (choice in ThemeId.entries) {
                    val checked = choice == selected
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Metrics.touch)
                            .background(if (checked) UiColors.activeChip else UiColors.background, UiVisuals.components.themeOption.shape)
                            .surfaceDetails(UiVisuals.components.themeOption, UiColors.divider)
                            .selectable(checked, role = Role.RadioButton) {
                                onSelect(choice)
                                expanded = false
                            }.testTag("theme-${choice.id}").padding(horizontal = Metrics.gap),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
                    ) {
                        RadioButton(selected = checked, onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = UiColors.selectedControlIndicator))
                        Text(stringResource(choice.label), style = UiType.body,
                            color = if (checked) UiColors.selectedControlText else UiColors.text)
                    }
                }
            }
            ThemeDivider()
        }
        Spacer(Modifier.height(12.dp))
        ScreenSectionHeader(stringResource(R.string.playback_settings))
        SettingsLine(
            stringResource(R.string.sleep_timer), remainingTime(sleepDeadline),
            Modifier.testTag("sleep-timer").clickable(role = Role.Button, onClick = openTimer),
        )
        val mode = settings.selectedInteraction
        val modeLabel = stringResource(mode.label)
        SettingsLine(
            stringResource(R.string.station_interaction),
            if (settings.pendingInteraction != null) stringResource(R.string.theme_saving, modeLabel) else modeLabel,
            modifier = if (onInteraction == null) Modifier else {
                Modifier.testTag("station-interaction-selector").clickable(role = Role.Button) {
                    interactionExpanded = !interactionExpanded
                }
            },
        )
        if (settings.interactionSaveFailed) {
            Text(stringResource(R.string.station_interaction_save_failed),
                Modifier.fillMaxWidth().padding(vertical = Metrics.gap)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = UiType.body, color = UiColors.error)
        }
        if (interactionExpanded && onInteraction != null) {
            Column(Modifier.selectableGroup()) {
                for (choice in StationInteraction.entries) {
                    val checked = choice == mode
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Metrics.touch)
                            .background(if (checked) UiColors.activeChip else UiColors.background, UiVisuals.components.themeOption.shape)
                            .surfaceDetails(UiVisuals.components.themeOption, UiColors.divider)
                            .selectable(checked, role = Role.RadioButton) {
                                onInteraction(choice)
                                interactionExpanded = false
                            }.testTag("interaction-${choice.id}").padding(horizontal = Metrics.gap),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
                    ) {
                        RadioButton(selected = checked, onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = UiColors.selectedControlIndicator))
                        Text(stringResource(choice.label), style = UiType.body,
                            color = if (checked) UiColors.selectedControlText else UiColors.text)
                    }
                }
            }
            ThemeDivider()
        }
        Spacer(Modifier.height(12.dp))
        if (artwork != null && onArtwork != null) {
            ArtworkSettings(settings, artwork, onArtwork)
            Spacer(Modifier.height(12.dp))
        }
        SettingsLine(stringResource(R.string.about), stringResource(R.string.app_name),
            Modifier.clickable(role = Role.Button) { showAbout = true })
        SettingsLine(stringResource(R.string.license), stringResource(R.string.license_value))
        SettingsLine(stringResource(R.string.station_directory), stringResource(R.string.station_directory_value))
        SettingsLine(stringResource(R.string.privacy), stringResource(R.string.no_tracking))
        Text(stringResource(R.string.open_source_summary),
            Modifier.fillMaxWidth().padding(top = 52.dp, bottom = Metrics.sectionGap),
            style = UiType.body, color = UiColors.secondary, textAlign = TextAlign.Center)
    }
}

@get:StringRes
private val StationInteraction.label: Int
    get() = when (this) {
        StationInteraction.EntireRow -> R.string.interaction_entire_row
        StationInteraction.PlayButtonOnly -> R.string.interaction_play_button
    }

@get:StringRes
internal val ThemeId.label: Int
    get() = when (this) {
        ThemeId.System -> R.string.theme_system
        ThemeId.Dark -> R.string.theme_dark
        ThemeId.Classic -> R.string.theme_classic
        ThemeId.Cyberpunk -> R.string.theme_cyberpunk
        ThemeId.Nordic -> R.string.theme_nordic
        ThemeId.Graphite -> R.string.theme_graphite
        ThemeId.Ivory -> R.string.theme_ivory
        ThemeId.Obsidian -> R.string.theme_obsidian
        ThemeId.LastSignal -> R.string.theme_last_signal
        ThemeId.Odyssey -> R.string.theme_odyssey
        ThemeId.Phosphor -> R.string.theme_phosphor
        ThemeId.Amber -> R.string.theme_amber
    }

@Composable
internal fun SettingsLine(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Metrics.lineRow)
            .surfaceDetails(UiVisuals.components.settingsRow, UiColors.divider).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = UiType.body, color = UiColors.text)
        Text(value, Modifier.weight(1f), style = UiType.technical,
            color = UiColors.secondary, textAlign = TextAlign.End)
    }
    ThemeDivider()
}
