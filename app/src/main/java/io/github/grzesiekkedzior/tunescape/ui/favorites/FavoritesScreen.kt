package io.github.grzesiekkedzior.tunescape.ui.favorites

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.ui.components.EmptyState
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors

@Composable
internal fun FavoritesScreen(stations: List<RadioStation>, stationRow: @Composable (RadioStation) -> Unit) {
    LazyColumn(Modifier.padding(horizontal = Metrics.margin).testTag("favorites-screen")) {
        item {
            ScreenSectionHeader(stringResource(R.string.favorites),
                trailing = pluralStringResource(R.plurals.station_count, stations.size, stations.size),
                trailingColor = UiColors.secondary)
        }
        if (stations.isEmpty()) item { EmptyState(stringResource(R.string.empty_favorites)) }
        items(stations, key = { it.id }) { stationRow(it) }
    }
}
