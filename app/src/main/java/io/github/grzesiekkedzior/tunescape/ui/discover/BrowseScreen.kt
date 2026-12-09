package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.TAG_DIRECTORY_LIMIT
import io.github.grzesiekkedzior.tunescape.ui.components.CountryListItem
import io.github.grzesiekkedzior.tunescape.ui.components.DetailHeader
import io.github.grzesiekkedzior.tunescape.ui.components.EmptyState
import io.github.grzesiekkedzior.tunescape.ui.components.ErrorState
import io.github.grzesiekkedzior.tunescape.ui.components.LoadingState
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.components.StationSearchField
import io.github.grzesiekkedzior.tunescape.ui.components.TagListItem
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.Detail
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType

@Composable
internal fun BrowseScreen(
    route: BrowseRoute,
    snapshot: BrowseSnapshot,
    tagQuery: String,
    navigation: AppViewModel,
    list: LazyListState,
    onRetry: (BrowseSnapshot) -> Unit,
    stationRow: @Composable (RadioStation, Boolean) -> Unit,
    onMore: (PageIntent) -> Unit,
) {
    val phase = snapshot.takeIf { it.route == route }?.phase ?: BrowsePhase.NotRequested
    val retry = { onRetry(snapshot) }
    when (route) {
        BrowseRoute.Countries -> LazyColumn(state = list) {
            item { ScreenSectionHeader(stringResource(R.string.countries)) }
            browseStatus(phase, R.string.loading_countries, R.string.empty_countries, retry)
            items((phase as? BrowsePhase.Countries)?.values.orEmpty(), key = { it.code }) { country ->
                CountryListItem(country) { navigation.open(Detail.CountryStations(country)) }
            }
        }
        BrowseRoute.Tags -> TagDirectory(phase, tagQuery, navigation, list, retry)
        else -> {
            val title = when (route) {
                is BrowseRoute.CountryPage -> route.country.name
                is BrowseRoute.GenrePage -> stringResource(route.genre.title)
                is BrowseRoute.TagPage -> route.tag
            }
            CatalogStationList(
                (phase as? BrowsePhase.Stations)?.rows, stationRow, list,
                heading = { DetailHeader(title, navigation::back) },
                onMore = onMore,
            ) {
                if (route is BrowseRoute.GenrePage && route.genre.subgenres.isNotEmpty()) {
                    item { GenreFilters(route.genre, route.filter, navigation::filter) }
                }
                browseStatus(phase, R.string.loading_browse_stations, R.string.no_search_results, retry)
            }
        }
    }
}

@Composable
private fun TagDirectory(
    phase: BrowsePhase,
    query: String,
    navigation: AppViewModel,
    list: LazyListState,
    retry: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val tags = (phase as? BrowsePhase.Tags)?.values.orEmpty()
    val matches = remember(tags, query) { tags.filter { it.name.contains(query.trim(), ignoreCase = true) } }
    Column(Modifier.fillMaxWidth().testTag("all-tags-screen")) {
        DetailHeader(stringResource(R.string.all_tags), navigation::back)
        StationSearchField(query, stringResource(R.string.find_tag), navigation::tagQuery,
            Modifier.testTag("tag-search"))
        Spacer(Modifier.height(Metrics.gap))
        Text(stringResource(R.string.tag_directory_scope, TAG_DIRECTORY_LIMIT), style = UiType.technical,
            color = UiColors.secondary)
        LazyColumn(state = list) {
            browseStatus(phase, R.string.loading_tags, R.string.no_tags, retry)
            if (phase is BrowsePhase.Tags && matches.isEmpty()) item { EmptyState(stringResource(R.string.no_tags)) }
            items(matches, key = { it.key }) { tag ->
                TagListItem(tag.name, tag.stationCount) {
                    focus.clearFocus()
                    navigation.open(Detail.TagStations(tag.name))
                }
            }
        }
    }
}

private fun LazyListScope.browseStatus(phase: BrowsePhase, loading: Int, empty: Int, retry: () -> Unit) {
    when (phase) {
        BrowsePhase.NotRequested, BrowsePhase.Loading -> item { LoadingState(stringResource(loading)) }
        BrowsePhase.Empty -> item { EmptyState(stringResource(empty)) }
        is BrowsePhase.Error -> item { ErrorState(stringResource(phase.reason.message), retry) }
        else -> Unit
    }
}
