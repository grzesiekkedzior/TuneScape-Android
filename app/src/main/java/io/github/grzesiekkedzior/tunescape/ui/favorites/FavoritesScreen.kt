package io.github.grzesiekkedzior.tunescape.ui.favorites

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
internal fun FavoritesScreen(
    stations: List<PlaybackStation>,
    availability: FavoritesAvailability,
    onRetry: () -> Unit,
    stationRow: @Composable (PlaybackStation, Boolean) -> Unit,
) {
    val list = rememberLazyListState()
    LazyColumn(Modifier.padding(horizontal = Metrics.margin).testTag("favorites-screen"), state = list) {
        item {
            ScreenSectionHeader(stringResource(R.string.favorites),
                trailing = if (availability == FavoritesAvailability.Ready || stations.isNotEmpty())
                    pluralStringResource(R.plurals.station_count, stations.size, stations.size) else null,
                trailingColor = UiColors.secondary)
        }
        when (availability) {
            FavoritesAvailability.Loading -> item { EmptyState(stringResource(R.string.favorites_loading)) }
            FavoritesAvailability.Unavailable -> item {
                ErrorState(stringResource(R.string.favorites_unavailable), onRetry)
            }
            FavoritesAvailability.Ready -> if (stations.isEmpty()) item {
                EmptyState(stringResource(R.string.empty_favorites))
                EmptyState(stringResource(R.string.favorites_empty_hint))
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
