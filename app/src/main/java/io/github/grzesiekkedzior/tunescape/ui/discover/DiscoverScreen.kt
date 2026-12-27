package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.ui.components.DetailHeader
import io.github.grzesiekkedzior.tunescape.ui.components.DiscoverCategorySelector
import io.github.grzesiekkedzior.tunescape.ui.components.EmptyState
import io.github.grzesiekkedzior.tunescape.ui.components.ErrorState
import io.github.grzesiekkedzior.tunescape.ui.components.GenreTile
import io.github.grzesiekkedzior.tunescape.ui.components.LoadingState
import io.github.grzesiekkedzior.tunescape.ui.components.Pill
import io.github.grzesiekkedzior.tunescape.ui.components.ScreenSectionHeader
import io.github.grzesiekkedzior.tunescape.ui.components.StationSearchField
import io.github.grzesiekkedzior.tunescape.ui.components.TagListItem
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppContent
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.Category
import io.github.grzesiekkedzior.tunescape.ui.navigation.Detail
import io.github.grzesiekkedzior.tunescape.ui.navigation.Genre
import io.github.grzesiekkedzior.tunescape.ui.navigation.NavigationState
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType
import io.github.grzesiekkedzior.tunescape.ui.theme.UiVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.surfaceDetails
import kotlinx.coroutines.flow.first

@Composable
internal fun DiscoverScreen(
    state: NavigationState,
    navigation: AppViewModel,
    content: AppContent,
    stationRow: @Composable (RadioStation) -> Unit,
    popular: PopularUiState? = null,
    onPopularRetry: () -> Unit = {},
    catalogRow: @Composable (RadioStation, Boolean) -> Unit = { station, _ -> stationRow(station) },
    search: SearchUiState? = null,
    onSearchSubmit: (SearchQuery) -> Unit = {},
    onSearchRetry: (SearchQuery) -> Unit = {},
    browse: BrowseSnapshot? = null,
    onBrowseRetry: (BrowseSnapshot) -> Unit = {},
    onStationPage: (StationListTarget, PageIntent) -> Unit = { _, _ -> },
    compactHeight: Boolean = false,
    genreColumns: Int = 2,
) {
    val popularList = rememberLazyListState()
    val countriesList = rememberLazyListState()
    val genresList = rememberLazyListState()
    val tagList = rememberLazyListState()
    val detailList = key(state.detail) { rememberLazyListState() }
    Column(Modifier.fillMaxWidth().padding(horizontal = Metrics.margin).testTag("discover-screen")) {
        Spacer(Modifier.height(Metrics.gap))
        val focus = LocalFocusManager.current
        val searchField: @Composable () -> Unit = {
            StationSearchField(state.query, stringResource(R.string.search_stations), navigation::query,
                Modifier.testTag("station-search"), onSearch = { state.searchQuery?.let(onSearchSubmit) },
                onClear = { navigation.query("") })
        }
        val categories: @Composable () -> Unit = {
            DiscoverCategorySelector(state.category) { focus.clearFocus(); navigation.category(it) }
        }
        if (compactHeight) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { searchField() }
                Box(Modifier.weight(1f)) { categories() }
            }
        } else {
            searchField()
            categories()
        }
        val detail = state.detail
        val query = state.searchQuery
        val route = state.browseRoute
        key(state.category, detail?.javaClass) {
            when {
                state.pendingExternal && state.isSearchActive -> EmptyState(stringResource(R.string.confirm_station_search))
                search != null && state.isSearchActive && query != null -> key(query.revision) {
                    SearchResults(query, search, onSearchRetry, catalogRow) {
                        onStationPage(StationListTarget.Search(query), it)
                    }
                }
                search == null && state.isSearchActive -> StationResults(stringResource(R.string.search_results), content,
                    content.stations.filter { it.name.contains(state.query.trim(), ignoreCase = true) ||
                        it.tags.any { tag -> tag.contains(state.query.trim(), ignoreCase = true) } },
                    stationRow = stationRow)
                browse != null && route != null -> BrowseScreen(
                    route, browse, state.tagQuery, navigation,
                    when (route) {
                        BrowseRoute.Countries -> countriesList
                        BrowseRoute.Tags -> tagList
                        else -> detailList
                    }, onBrowseRetry, catalogRow,
                    { onStationPage(StationListTarget.Browse(route, browse.generation), it) },
                )
                detail == Detail.Tags -> Tags(content.tags, state.tagQuery, navigation)
                detail is Detail.GenreStations -> GenreStations(detail, content, navigation, stationRow)
                detail is Detail.CountryStations -> StationResults(detail.country.name, content,
                    content.stations.filter { it.country?.code == detail.country.code }, navigation::backFromCatalog, stationRow)
                detail is Detail.TagStations -> StationResults(detail.tag, content,
                    content.stations.filter { station -> station.tags.any { it.equals(detail.tag, ignoreCase = true) } },
                    navigation::backFromCatalog, stationRow)
                state.category == Category.Genres -> Genres(genresList, genreColumns) { genre ->
                    navigation.openCatalog(if (genre == Genre.AllTags) Detail.Tags else Detail.GenreStations(genre))
                }
                state.category == Category.Countries -> CountryDirectory(
                    content.countries, countriesList, { navigation.openCatalog(Detail.CountryStations(it)) },
                ) {
                    if (content.countries.isEmpty()) item { EmptyState(stringResource(R.string.catalog_unavailable)) }
                }
                popular != null -> PopularStations(popular, onPopularRetry, catalogRow, popularList) {
                    onStationPage(StationListTarget.Popular, it)
                }
                else -> StationResults(
                    stringResource(R.string.popular_stations), content, content.stations, stationRow = stationRow,
                )
            }
        }
    }
}

@Composable
private fun PopularStations(
    state: PopularUiState,
    onRetry: () -> Unit,
    stationRow: @Composable (RadioStation, Boolean) -> Unit,
    list: LazyListState,
    onMore: (PageIntent) -> Unit,
) {
    val rows = (state as? PopularUiState.Content)?.rows
    CatalogStationList(rows, stationRow, list, { ScreenSectionHeader(stringResource(R.string.popular_stations)) }, onMore) {
        when (state) {
            PopularUiState.NotRequested, is PopularUiState.Content -> Unit
            PopularUiState.Loading -> item { LoadingState(stringResource(R.string.loading_popular_stations)) }
            PopularUiState.Empty -> item {
                EmptyState(stringResource(R.string.empty_popular_stations))
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
            is PopularUiState.Error -> item {
                ErrorState(stringResource(state.reason.message), onRetry)
            }
        }
    }
}

@Composable
private fun SearchResults(
    query: SearchQuery,
    state: SearchUiState,
    onRetry: (SearchQuery) -> Unit,
    stationRow: @Composable (RadioStation, Boolean) -> Unit,
    onMore: (PageIntent) -> Unit,
) {
    val current = (state as? SearchUiState.ForQuery)?.takeIf { it.query == query }
    val rows = (current as? SearchUiState.Content)?.rows
    CatalogStationList(rows, stationRow, rememberLazyListState(),
        { ScreenSectionHeader(stringResource(R.string.search_results)) }, onMore) {
        when (current) {
            is SearchUiState.Content -> Unit
            is SearchUiState.Empty -> item {
                EmptyState(stringResource(R.string.empty_station_search))
            }
            is SearchUiState.Error -> item { ErrorState(stringResource(current.reason.message)) { onRetry(query) } }
            else -> item {
                if (query.eligible) LoadingState(stringResource(R.string.loading_station_search))
                else EmptyState(stringResource(R.string.short_station_search))
            }
        }
    }
}

@Composable
internal fun CatalogStationList(
    rows: StationRows?,
    stationRow: @Composable (RadioStation, Boolean) -> Unit,
    list: LazyListState,
    heading: @Composable () -> Unit,
    onMore: (PageIntent) -> Unit,
    status: LazyListScope.() -> Unit,
) {
    val visibleKeys by remember(list) {
        derivedStateOf { visibleStationKeys(list) }
    }
    val stations = rows?.stations.orEmpty()
    if (rows != null) ObserveStationContinuation(list, rows, onMore)
    LazyColumn(state = list) {
        item { heading() }
        status()
        items(stations, key = { it.id }) { stationRow(it, it.id in visibleKeys) }
        when (val tail = rows?.tail) {
            PageTail.Loading -> item(key = "catalog-footer") {
                Row(
                    Modifier.surfaceDetails(UiVisuals.components.statePanel, UiColors.divider).padding(vertical = Metrics.gap),
                    horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.loading_more_stations), color = UiColors.secondary, style = UiType.body)
                }
            }
            PageTail.OffsetLimit -> item(key = "catalog-footer") { EmptyState(stringResource(R.string.catalog_offset_limit)) }
            is PageTail.Failed -> item(key = "catalog-footer") {
                val message = if (tail.reason == CatalogError.Unexpected) stringResource(R.string.append_station_unexpected)
                else stringResource(R.string.append_station_error, stringResource(tail.reason.message))
                ErrorState(message) {
                    onMore(PageIntent(tail.cursor, automatic = false))
                }
            }
            is PageTail.Paused -> item(key = "catalog-footer") {
                CatalogContinuation(R.string.catalog_sparse_pages, tail.cursor, onMore)
            }
            is PageTail.WindowLimit -> item(key = "catalog-footer") {
                CatalogContinuation(R.string.catalog_window_limit, tail.cursor, onMore)
            }
            else -> Unit
        }
    }
}

@Composable
private fun ObserveStationContinuation(list: LazyListState, rows: StationRows, onMore: (PageIntent) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val send by rememberUpdatedState(onMore)
    var windowStart by rememberSaveable { mutableIntStateOf(rows.windowStart) }
    LaunchedEffect(list, rows.windowStart) {
        if (windowStart != rows.windowStart) {
            list.scrollToItem(0)
            windowStart = rows.windowStart
        }
    }
    val ready = rows.tail as? PageTail.Ready ?: return
    val threshold = remember(rows.stations) { rows.stations.takeLast(STATION_PREFETCH_ROWS).map(RadioStation::id).toSet() }
    LaunchedEffect(lifecycle, list, ready.cursor) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow { threshold.isEmpty() || visibleStationKeys(list).any { it in threshold } }.first { it }
            send(PageIntent(ready.cursor, automatic = true))
        }
    }
}

private fun visibleStationKeys(list: LazyListState): Set<Any> {
    val layout = list.layoutInfo
    return layout.visibleItemsInfo.filter {
        it.offset < layout.viewportEndOffset && it.offset + it.size > layout.viewportStartOffset
    }.mapTo(mutableSetOf()) { it.key }
}

@Composable
private fun CatalogContinuation(message: Int, cursor: PageCursor, onMore: (PageIntent) -> Unit) {
    Column {
        EmptyState(stringResource(message))
        TextButton(onClick = { onMore(PageIntent(cursor, automatic = false)) }) {
            Text(stringResource(R.string.continue_loading_stations))
        }
    }
}

internal val CatalogError.message: Int get() = when (this) {
    CatalogError.Directory -> R.string.catalog_directory_error
    CatalogError.Timeout -> R.string.catalog_timeout
    CatalogError.SecureConnection -> R.string.catalog_secure_connection_error
    CatalogError.Server -> R.string.catalog_server_error
    CatalogError.InvalidResponse -> R.string.catalog_invalid_response
    CatalogError.Unexpected -> R.string.catalog_unexpected_error
}

@Composable
private fun Genres(list: LazyListState, columns: Int, open: (Genre) -> Unit) {
    LazyColumn(
        state = list,
        modifier = Modifier.testTag("genre-grid"),
        verticalArrangement = Arrangement.spacedBy(Metrics.gridGap),
    ) {
        item { ScreenSectionHeader(stringResource(R.string.browse_genres), bottomPadding = 4.dp) }
        items(Genre.entries.chunked(columns), key = { it.first().name }) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Metrics.gridGap)) {
                for (genre in row) GenreTile(genre, { open(genre) }, Modifier.weight(1f))
            }
        }
        item { Spacer(Modifier.height(Metrics.compact)) }
    }
}

@Composable
private fun GenreStations(
    route: Detail.GenreStations,
    content: AppContent,
    navigation: AppViewModel,
    stationRow: @Composable (RadioStation) -> Unit,
) {
    val genreLabel = stringResource(route.genre.title)
    val filter = route.filter?.let { stringResource(it) } ?: genreLabel
    LazyColumn {
        item { DetailHeader(genreLabel, navigation::backFromCatalog) }
        if (route.genre.subgenres.isNotEmpty()) item { GenreFilters(route.genre, route.filter, navigation::filter) }
        val matches = content.stations.filter { station -> station.tags.any { it.equals(filter, ignoreCase = true) } }
        if (matches.isEmpty()) item { EmptyState(emptyMessage(content)) }
        items(matches, key = { it.id }) { stationRow(it) }
    }
}

@Composable
internal fun GenreFilters(genre: Genre, selected: Int?, select: (Int?) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Metrics.compact),
    ) {
        Pill(stringResource(R.string.all), selected == null, { select(null) })
        for (id in genre.subgenres.keys) {
            Pill(stringResource(id), selected == id, { select(id) })
        }
    }
}

@Composable
private fun Tags(tags: List<String>, query: String, navigation: AppViewModel) {
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxWidth().testTag("all-tags-screen")) {
        DetailHeader(stringResource(R.string.all_tags), navigation::backFromCatalog)
        StationSearchField(query, stringResource(R.string.find_tag), navigation::tagQuery, Modifier.testTag("tag-search"))
        Spacer(Modifier.height(Metrics.gap))
        val matches = tags.filter { it.contains(query.trim(), ignoreCase = true) }
        LazyColumn {
            if (matches.isEmpty()) item { EmptyState(stringResource(R.string.no_tags)) }
            items(matches, key = { it }) { tag ->
                TagListItem(tag) { focus.clearFocus(); navigation.openCatalog(Detail.TagStations(tag)) }
            }
        }
    }
}

@Composable
private fun StationResults(
    title: String,
    content: AppContent,
    stations: List<RadioStation>,
    onBack: (() -> Unit)? = null,
    stationRow: @Composable (RadioStation) -> Unit,
) {
    LazyColumn {
        item {
            if (onBack == null) ScreenSectionHeader(title)
            else DetailHeader(title, onBack)
        }
        if (stations.isEmpty()) item { EmptyState(emptyMessage(content)) }
        items(stations, key = { it.id }) { stationRow(it) }
    }
}

@Composable
private fun emptyMessage(content: AppContent) = stringResource(
    if (content.stations.isEmpty()) R.string.catalog_unavailable else R.string.no_search_results,
)
