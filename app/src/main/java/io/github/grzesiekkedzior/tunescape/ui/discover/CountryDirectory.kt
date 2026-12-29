package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.ui.components.CountryListItem
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType
import io.github.grzesiekkedzior.tunescape.ui.theme.UiVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.surfaceDetails

internal fun countrySections(countries: List<Country>): Map<Char, Int> = buildMap {
    countries.forEachIndexed { index, country ->
        putIfAbsent(country.name.first().uppercaseChar(), index + 1)
    }
}

@Composable
internal fun CountryDirectory(
    countries: List<Country>,
    list: LazyListState,
    open: (Country) -> Unit,
    status: LazyListScope.() -> Unit,
) {
    val sections = remember(countries) { countrySections(countries) }
    val letters = remember(sections) { sections.keys.toList() }
    var touched by remember(letters) { mutableStateOf<Char?>(null) }
    fun jump(letter: Char) { sections[letter]?.let { list.requestScrollToItem(it) } }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = list) {
                item { ScreenSectionHeader(stringResource(R.string.countries)) }
                status()
                items(countries, key = { it.code }) { country -> CountryListItem(country) { open(country) } }
            }
            if (letters.size > 1) {
                val label = stringResource(R.string.country_index)
                val actions = letters.map { letter ->
                    CustomAccessibilityAction(stringResource(R.string.country_index_jump, letter.toString())) {
                        jump(letter)
                        true
                    }
                }
                BoxWithConstraints(
                    Modifier.width(32.dp).heightIn(max = 520.dp).fillMaxHeight()
                        .testTag("country-index")
                        .clearAndSetSemantics {
                            contentDescription = label
                            customActions = actions
                        }
                        .pointerInput(sections, list) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                try {
                                    fun move(y: Float) {
                                        val index = (y / size.height * letters.size).toInt().coerceIn(letters.indices)
                                        val letter = letters[index]
                                        if (touched != letter) {
                                            touched = letter
                                            jump(letter)
                                        }
                                    }
                                    down.consume()
                                    move(down.position.y)
                                    do {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        if (change.isConsumed || !change.pressed) break
                                        move(change.position.y)
                                        change.consume()
                                    } while (true)
                                } finally {
                                    touched = null
                                }
                            }
                        },
                ) {
                    val slot = maxHeight.value / letters.size
                    val font = (slot * 0.8f / LocalDensity.current.fontScale).coerceAtMost(14f).sp
                    Column(Modifier.fillMaxSize()) {
                        for (letter in letters) {
                            Box(Modifier.weight(1f).width(32.dp), contentAlignment = Alignment.Center) {
                                Text(letter.toString(), color = UiColors.text, fontSize = font, lineHeight = font,
                                    maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
        touched?.let { letter ->
            Box(
                Modifier.align(Alignment.CenterEnd).padding(end = 44.dp)
                    .size(64.dp).background(UiColors.elevated, UiVisuals.components.directoryIndex.shape)
                    .surfaceDetails(UiVisuals.components.directoryIndex, UiColors.divider)
                    .testTag("country-index-preview"),
                contentAlignment = Alignment.Center,
            ) {
                Text(letter.toString(), style = UiType.heading, color = UiColors.text, maxLines = 1)
            }
        }
    }
}
