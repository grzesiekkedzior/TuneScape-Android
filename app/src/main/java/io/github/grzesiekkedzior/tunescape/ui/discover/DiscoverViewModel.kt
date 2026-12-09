package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserMappingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal sealed interface PopularUiState {
    data object NotRequested : PopularUiState
    data object Loading : PopularUiState
    data class Content(val rows: StationRows) : PopularUiState {
        constructor(stations: List<RadioStation>) : this(StationRows(stations))
    }
    data object Empty : PopularUiState
    data class Error(val reason: CatalogError) : PopularUiState
}

internal enum class CatalogError { Directory, Timeout, SecureConnection, Server, InvalidResponse, Unexpected }

/** Owns independent windows for Popular and station-name search. */
internal class DiscoverViewModel(
    private val repository: StationRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val waitForSearch: suspend (Long) -> Unit = { delay(it) },
) : ViewModel(scope) {
    private val snapshot = MutableStateFlow<PopularUiState>(PopularUiState.NotRequested)
    val state = snapshot.asStateFlow()
    private var popularActive = false
    private var request: Job? = null
    private val searchSnapshot = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState = searchSnapshot.asStateFlow()
    private var searchQuery: SearchQuery? = null
    private var searchActive = false
    private var searchRequest: Job? = null
    private val popularPager = StationPager(repository, viewModelScope)
    private val searchPager = StationPager(repository, viewModelScope)

    @MainThread
    fun setSearchRoute(query: SearchQuery?, active: Boolean) {
        if (searchQuery != query) {
            searchPager.cancelAppend()
            searchRequest?.cancel()
            searchRequest = null
            searchSnapshot.value = SearchUiState.Idle
            searchQuery = query
        }
        searchActive = active && query != null
        if (!searchActive) {
            searchPager.cancelAppend()
            if (searchSnapshot.value is SearchUiState.Loading || searchSnapshot.value is SearchUiState.Debouncing) {
                searchRequest?.cancel()
                searchRequest = null
                searchSnapshot.value = SearchUiState.Idle
            }
        } else if (query != null && searchSnapshot.value == SearchUiState.Idle) {
            if (query.eligible) loadSearch(query, debounce = true)
            else searchSnapshot.value = SearchUiState.TooShort(query)
        }
    }

    @MainThread
    fun submitSearch(query: SearchQuery) {
        if (searchActive && searchQuery == query &&
            (searchSnapshot.value is SearchUiState.Debouncing || searchSnapshot.value == SearchUiState.Idle)
        ) loadSearch(query, debounce = false)
    }

    @MainThread
    fun retrySearch(query: SearchQuery) {
        if (searchActive && searchQuery == query && searchSnapshot.value is SearchUiState.Error) {
            loadSearch(query, debounce = false)
        }
    }

    private fun loadSearch(query: SearchQuery, debounce: Boolean) {
        if (!viewModelScope.isActive || !query.eligible) return
        searchRequest?.cancel()
        val operation = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                if (debounce) {
                    waitForSearch(SEARCH_DEBOUNCE_MS)
                    currentCoroutineContext().ensureActive()
                    searchSnapshot.value = SearchUiState.Loading(query)
                }
                val rows = searchPager.first(StationQuery.ByName(query.name))
                currentCoroutineContext().ensureActive()
                publishSearch(query, rows)
            } catch (cancelled: CancellationException) {
                if (currentCoroutineContext().isActive) searchSnapshot.value = SearchUiState.Idle
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                searchSnapshot.value = SearchUiState.Error(query, failure.toCatalogError())
            }
        }
        searchRequest = operation
        searchSnapshot.value = if (debounce) SearchUiState.Debouncing(query) else SearchUiState.Loading(query)
        operation.start()
    }

    @MainThread
    fun setPopularActive(active: Boolean) {
        if (popularActive == active) return
        popularActive = active
        if (!active) popularPager.cancelAppend()
        if (!active && snapshot.value == PopularUiState.Loading) {
            request?.cancel()
            request = null
            snapshot.value = PopularUiState.NotRequested
        } else if (active && snapshot.value == PopularUiState.NotRequested) {
            load()
        }
    }

    @MainThread
    fun pausePopularPagination() = popularPager.cancelAppend()

    @MainThread
    fun morePopular(intent: PageIntent) {
        if (!popularActive) return
        val rows = (snapshot.value as? PopularUiState.Content)?.rows ?: return
        popularPager.append(StationQuery.Popular, rows, intent, ::publishPopular)
    }

    @MainThread
    fun moreSearch(query: SearchQuery, intent: PageIntent) {
        if (!searchActive || searchQuery != query) return
        val rows = (searchSnapshot.value as? SearchUiState.Content)?.rows ?: return
        searchPager.append(StationQuery.ByName(query.name), rows, intent) { publishSearch(query, it) }
    }

    private fun publishPopular(rows: StationRows) {
        snapshot.value = if (rows.stations.isEmpty() && rows.tail == PageTail.End) PopularUiState.Empty
        else PopularUiState.Content(rows)
    }

    private fun publishSearch(query: SearchQuery, rows: StationRows) {
        searchSnapshot.value = if (rows.stations.isEmpty() && rows.tail == PageTail.End) SearchUiState.Empty(query)
        else SearchUiState.Content(query, rows)
    }

    @MainThread
    fun retry() {
        if (popularActive && (snapshot.value is PopularUiState.Error || snapshot.value == PopularUiState.Empty ||
                snapshot.value == PopularUiState.NotRequested)) {
            load()
        }
    }

    private fun load() {
        if (!viewModelScope.isActive) return
        val operation = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val rows = popularPager.first(StationQuery.Popular)
                currentCoroutineContext().ensureActive()
                publishPopular(rows)
            } catch (cancelled: CancellationException) {
                if (currentCoroutineContext().isActive) snapshot.value = PopularUiState.NotRequested
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                snapshot.value = PopularUiState.Error(failure.toCatalogError())
            }
        }
        request = operation
        // Publish Loading before a main-immediate repository can finish synchronously.
        snapshot.value = PopularUiState.Loading
        operation.start()
    }
}

internal fun Exception.toCatalogError(): CatalogError = when (this) {
    is RadioBrowserNetworkException -> when (kind) {
        Kind.DISCOVERY, Kind.CONNECTION -> CatalogError.Directory
        Kind.MIRRORS_EXHAUSTED -> (cause as? RadioBrowserNetworkException)
            ?.takeUnless { it.kind == Kind.MIRRORS_EXHAUSTED }?.toCatalogError() ?: CatalogError.Directory
        Kind.TIMEOUT, Kind.DEADLINE -> CatalogError.Timeout
        Kind.TLS -> CatalogError.SecureConnection
        Kind.HTTP, Kind.RATE_LIMITED -> CatalogError.Server
        Kind.RESPONSE_TOO_LARGE, Kind.INVALID_RESPONSE -> CatalogError.InvalidResponse
    }
    is RadioBrowserDecodingException, is RadioBrowserMappingException -> CatalogError.InvalidResponse
    else -> CatalogError.Unexpected
}
