package io.github.grzesiekkedzior.tunescape.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.model.Country
import java.util.Locale
import io.github.grzesiekkedzior.tunescape.ui.navigation.Category
import io.github.grzesiekkedzior.tunescape.ui.navigation.Genre
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.contrastingInk
import io.github.grzesiekkedzior.tunescape.ui.theme.mix
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType
import io.github.grzesiekkedzior.tunescape.ui.theme.UiVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeDivider
import io.github.grzesiekkedzior.tunescape.ui.theme.surfaceDetails
import io.github.grzesiekkedzior.tunescape.ui.theme.displayLabel
import io.github.grzesiekkedzior.tunescape.ui.theme.labelSemantics

@Composable
internal fun StationSearchField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
    onClear: (() -> Unit)? = null,
) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    val surface = UiVisuals.components.search
    val clearAction = onClear?.takeIf { value.isNotEmpty() }
    Box(Modifier.fillMaxWidth()) {
        BasicTextField(
            value, onValueChange, singleLine = true,
            modifier = modifier.fillMaxWidth().heightIn(min = Metrics.touch)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = placeholder },
            textStyle = UiType.body.copy(color = if (focused) UiColors.text else UiColors.secondary),
            cursorBrush = SolidColor(UiColors.action),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                onSearch()
                keyboard?.hide()
                focus.clearFocus()
            }),
            decorationBox = { input ->
                Box(contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Metrics.search)
                            .clip(surface.shape).background(UiColors.elevated)
                            .surfaceDetails(surface, if (focused) UiColors.action else UiColors.divider,
                                if (focused) UiVisuals.focusWidth else surface.outlineWidth)
                            .padding(start = 13.dp, end = if (clearAction != null) Metrics.touch else 13.dp,
                                top = Metrics.compact, bottom = Metrics.compact),
                        horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UiIcon(Glyph.Search, UiColors.secondary, size = Metrics.smallIcon)
                        Box(Modifier.weight(1f)) {
                            if (value.isEmpty()) Text(placeholder, style = UiType.body, color = UiColors.secondary, maxLines = 1)
                            input()
                        }
                    }
                }
            },
        )
        if (clearAction != null) {
            IconAction(Glyph.Close, stringResource(R.string.clear_station_search), UiColors.secondary,
                {
                    keyboard?.hide()
                    focus.clearFocus()
                    clearAction()
                }, Modifier.align(Alignment.CenterEnd), iconSize = Metrics.smallIcon)
        }
    }
}

@Composable
internal fun DiscoverCategorySelector(selected: Category, onSelect: (Category) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Metrics.compact)) {
        for (category in Category.entries) {
            Pill(stringResource(category.title), selected == category, { onSelect(category) }, Modifier.weight(1f), tab = true)
        }
    }
}

@Composable
internal fun Pill(
    label: String,
    selected: Boolean?,
    action: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tab: Boolean = false,
    maxLines: Int = 2,
) {
    var focused by remember { mutableStateOf(false) }
    val surface = UiVisuals.components.pill
    Box(
        modifier.heightIn(min = Metrics.touch).clip(surface.shape).onFocusChanged { focused = it.isFocused }
            .then(when {
                action == null -> Modifier
                selected == null -> Modifier.clickable(role = Role.Button, onClick = action)
                else -> Modifier.selectable(selected, role = if (tab) Role.Tab else Role.RadioButton, onClick = action)
            }),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            (if (tab) Modifier.fillMaxWidth() else Modifier).clip(surface.shape)
                .background(if (selected == true) UiColors.activeChip else UiColors.elevated)
                .surfaceDetails(surface, if (focused || selected == true) UiColors.action else UiColors.divider,
                    when {
                        focused -> UiVisuals.focusWidth
                        selected == true -> maxOf(surface.outlineWidth, UiVisuals.dividerWidth)
                        else -> surface.outlineWidth
                    })
                .padding(horizontal = if (tab) Metrics.compact else 13.dp, vertical = Metrics.gap),
            contentAlignment = Alignment.Center,
        ) {
            val displayed = if (tab) UiVisuals.displayLabel(label) else label
            Text(displayed, Modifier.labelSemantics(label, displayed), style = UiType.chip,
                color = if (selected == true) UiColors.selectedControlText else UiColors.text,
                maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ScreenSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    bottomPadding: Dp = 12.dp,
    trailingColor: Color = UiColors.action,
) {
    Row(
        modifier.fillMaxWidth().surfaceDetails(UiVisuals.components.sectionHeader, UiColors.divider)
            .padding(top = 12.dp, bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val displayed = UiVisuals.displayLabel(title)
        Text(displayed, Modifier.weight(1f).labelSemantics(title, displayed, isHeading = true),
            color = UiColors.text, style = UiType.heading)
        if (trailing != null) Text(trailing, color = trailingColor, style = UiType.technical)
    }
}

@Composable
internal fun DetailHeader(title: String, onBack: (() -> Unit)?, backLabel: Int = R.string.back) {
    val surface = UiVisuals.components.detailHeader
    Row(Modifier.fillMaxWidth().then(surface.fill?.let { Modifier.clip(surface.shape).background(it) } ?: Modifier)
        .surfaceDetails(surface, UiColors.divider),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconAction(Glyph.Back, stringResource(backLabel), UiColors.text, onBack, iconSize = Metrics.smallIcon)
        val displayed = UiVisuals.displayLabel(title)
        Text(displayed, Modifier.weight(1f)
            .then(if (onBack == null) Modifier.padding(vertical = Metrics.gap,
                horizontal = maxOf(Metrics.gap, surface.frameInset)) else Modifier)
            .labelSemantics(title, displayed, isHeading = true),
            style = UiType.detail, color = UiColors.text,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun GenreTile(genre: Genre, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val surface = UiVisuals.components.genreTile
    val genreStyle = UiVisuals.genre
    val ringWidth = UiVisuals.dividerWidth
    val tile = mix(UiColors.elevated, Color(genre.color), genreStyle.swatchBlend)
    val ink = if (genreStyle.useThemeInk) UiColors.text else contrastingInk(tile)
    Column(
        modifier.heightIn(min = Metrics.tile).clip(surface.shape).background(tile)
            .drawBehind {
                if (genreStyle.showRing) drawCircle(ink.copy(alpha = .09f), 52.dp.toPx(),
                    Offset(size.width - 11.dp.toPx(), 14.dp.toPx()), style = Stroke(ringWidth.toPx()))
            }
            .surfaceDetails(surface, if (focused) ink else UiColors.divider,
                if (focused) UiVisuals.focusWidth else surface.outlineWidth)
            .onFocusChanged { focused = it.isFocused }.clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(Metrics.gap, Alignment.Bottom),
    ) {
        val icon = when (genre) {
            Genre.Electronic, Genre.Ambient, Genre.Metal -> Glyph.Wave
            Genre.AllTags -> Glyph.Tag
            else -> Glyph.Music
        }
        UiIcon(icon, ink, size = 25.dp)
        Text(stringResource(genre.title), style = UiType.tile, color = ink,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun CountryListItem(country: Country, onClick: () -> Unit) {
    val flag = remember(country.code) {
        val regional = buildString { country.code.forEach { appendCodePoint(0x1F1E6 + (it - 'A')) } }
        if (country.code in flagRegions && android.graphics.Paint().hasGlyph(regional)) regional else country.code
    }
    ListLine(country.name, onClick, Metrics.countryRow, flag, country.stationCount)
}

private val flagRegions = Locale.getISOCountries().toSet()

@Composable
internal fun TagListItem(tag: String, stationCount: Int? = null, onClick: () -> Unit) =
    ListLine(tag, onClick, Metrics.lineRow, stationCount = stationCount)

@Composable
private fun ListLine(label: String, onClick: () -> Unit, height: Dp, badge: String? = null, stationCount: Int? = null) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = height - UiVisuals.dividerWidth)
                .surfaceDetails(UiVisuals.components.directoryRow, UiColors.divider)
                .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (badge != null) Text(badge, style = UiType.heading,
                modifier = Modifier.clearAndSetSemantics { })
            Text(label, Modifier.weight(1f), style = UiType.body, color = UiColors.text,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (stationCount != null) {
                Text(pluralStringResource(R.plurals.station_count, stationCount, stationCount),
                    modifier = Modifier.weight(0.55f, fill = false),
                    style = UiType.technical, color = UiColors.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            UiIcon(Glyph.Forward, UiColors.text, size = 14.dp)
        }
        ThemeDivider()
    }
}

@Composable
internal fun EmptyState(message: String) {
    val panel = UiVisuals.components.statePanel
    Text(message, Modifier.fillMaxWidth().surfaceDetails(panel, UiColors.divider)
        .padding(horizontal = panel.frameInset, vertical = Metrics.sectionGap).testTag("empty-state"),
        color = UiColors.secondary, style = UiType.body)
}

@Composable
internal fun LoadingState(message: String) {
    val panel = UiVisuals.components.statePanel
    Row(Modifier.surfaceDetails(panel, UiColors.divider).padding(panel.frameInset),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Metrics.gap)) {
        CircularProgressIndicator()
        Text(message, color = UiColors.secondary, style = UiType.body)
    }
}

@Composable
internal fun ErrorState(message: String, onRetry: () -> Unit) {
    val panel = UiVisuals.components.statePanel
    Column(Modifier.surfaceDetails(panel, UiColors.error).padding(panel.frameInset)) {
        Text(message, color = UiColors.error, style = UiType.body)
        TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}
