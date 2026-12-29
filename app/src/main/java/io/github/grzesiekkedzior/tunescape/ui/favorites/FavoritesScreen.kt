package io.github.grzesiekkedzior.tunescape.ui.favorites

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesAvailability
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.ui.components.EmptyState
import io.github.grzesiekkedzior.tunescape.ui.components.ErrorState
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors

@Composable
internal fun SavedStationsScreen(
    stations: List<PlaybackStation>,
    availability: FavoritesAvailability,
    onRetry: () -> Unit,
    clearHistory: (() -> Unit)? = null,
    stationRow: @Composable (PlaybackStation, Boolean) -> Unit,
) {
    val list = rememberLazyListState()
    val history = clearHistory != null
    var confirming by rememberSaveable { mutableStateOf(false) }
    if (confirming && clearHistory != null) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            containerColor = UiColors.navigation,
            title = { Text(stringResource(R.string.confirm_history), color = UiColors.text) },
            text = { Text(stringResource(R.string.history_detail), color = UiColors.secondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    clearHistory()
                }) { Text(stringResource(R.string.clear_history), color = UiColors.action) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) {
                    Text(stringResource(R.string.history_cancel), color = UiColors.text)
                }
            },
        )
    }
    val tag = if (history) "history-screen" else "favorites-screen"
    LazyColumn(Modifier.padding(horizontal = Metrics.margin).testTag(tag), state = list) {
        item {
            ScreenSectionHeader(stringResource(if (history) R.string.recently_played else R.string.favorites),
                trailing = if (availability == FavoritesAvailability.Ready || stations.isNotEmpty())
                    pluralStringResource(R.plurals.station_count, stations.size, stations.size) else null,
                trailingColor = UiColors.secondary)
        }
        if (history && stations.isNotEmpty()) item {
            TextButton(onClick = { confirming = true }) {
                Text(stringResource(R.string.clear_history), color = UiColors.action)
            }
        }
        when (availability) {
            FavoritesAvailability.Loading -> item { EmptyState(stringResource(if (history) R.string.history_loading else R.string.favorites_loading)) }
            FavoritesAvailability.Unavailable -> item {
                ErrorState(stringResource(if (history) R.string.history_unavailable else R.string.favorites_unavailable), onRetry)
            }
            FavoritesAvailability.Ready -> if (stations.isEmpty()) item {
                if (history) EmptyState(stringResource(R.string.empty_history)) else {
                    EmptyState(stringResource(R.string.empty_favorites))
                    EmptyState(stringResource(R.string.favorites_empty_hint))
                }
            }
        }
        items(stations, key = { it.id }) { station ->
            val visible by remember(list, station.id) {
                derivedStateOf {
                    val layout = list.layoutInfo
                    layout.visibleItemsInfo.any {
                        it.key == station.id && it.offset < layout.viewportEndOffset &&
                            it.offset + it.size > layout.viewportStartOffset
                    }
                }
            }
            stationRow(station, visible)
        }
    }
}
