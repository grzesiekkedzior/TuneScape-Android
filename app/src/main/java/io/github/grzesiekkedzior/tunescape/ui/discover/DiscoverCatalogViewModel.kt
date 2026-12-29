package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.ui.navigation.Category
import io.github.grzesiekkedzior.tunescape.ui.navigation.Detail
import io.github.grzesiekkedzior.tunescape.ui.navigation.Genre
import io.github.grzesiekkedzior.tunescape.ui.navigation.NavigationState
import io.github.grzesiekkedzior.tunescape.ui.navigation.Primary
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface BrowseRoute {
    data object Countries : BrowseRoute
    data object Tags : BrowseRoute
    data class CountryPage(val country: Country) : BrowseRoute
    data class GenrePage(val genre: Genre, val filter: Int?, val tag: String) : BrowseRoute
    data class TagPage(val tag: String) : BrowseRoute
}

internal val NavigationState.browseRoute: BrowseRoute?
    get() {
        if (primary != Primary.Discover || isSearchActive) return null
        return when (val destination = detail) {
            Detail.Tags -> BrowseRoute.Tags
            is Detail.CountryStations -> BrowseRoute.CountryPage(destination.country)
            is Detail.GenreStations -> destination.genre.exactTag(destination.filter)?.let {
                BrowseRoute.GenrePage(destination.genre, destination.filter, it)
            }
            is Detail.TagStations -> BrowseRoute.TagPage(destination.tag)
            Detail.NowPlaying -> null
            null -> BrowseRoute.Countries.takeIf { category == Category.Countries }
        }
    }

internal sealed interface BrowsePhase {
    data object NotRequested : BrowsePhase
    data object Loading : BrowsePhase
    data object Empty : BrowsePhase
    data class Countries(val values: List<Country>) : BrowsePhase
    data class Tags(val values: List<StationTag>) : BrowsePhase
    data class Stations(val rows: StationRows) : BrowsePhase {
        constructor(values: List<RadioStation>) : this(StationRows(values))
        val values get() = rows.stations
    }
    data class Error(val reason: CatalogError) : BrowsePhase
}

internal data class BrowseSnapshot(
    val route: BrowseRoute? = null,
    val generation: Long = 0,
    val phase: BrowsePhase = BrowsePhase.NotRequested,
)

internal const val RETAINED_BROWSE_PAGES = 10
internal const val RETAINED_BROWSE_STATIONS = 800

/** Owns asynchronous browse results for the current route supplied by navigation. */
internal class DiscoverCatalogViewModel(
    private val repository: StationRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private sealed interface PageKey {
        data class Country(val code: String) : PageKey
        data class ExactTag(val name: String) : PageKey
    }

    private val snapshot = MutableStateFlow(BrowseSnapshot())
    val state = snapshot.asStateFlow()
    private var countries: BrowsePhase? = null
    private var tags: BrowsePhase? = null
    private val pages = LinkedHashMap<PageKey, BrowsePhase>(RETAINED_BROWSE_PAGES, 0.75f, true)
    private val pager = StationPager(repository, viewModelScope)
    private var request: Job? = null

    @MainThread
    fun activate(route: BrowseRoute?) {
        if (route == snapshot.value.route) return
        pager.cancelAppend()
        retainStationWindow(snapshot.value)
        request?.cancel()
        val next = BrowseSnapshot(route, snapshot.value.generation + 1, cached(route) ?: BrowsePhase.NotRequested)
        snapshot.value = next
        if (route != null && next.phase == BrowsePhase.NotRequested) load(route)
    }

    @MainThread
    fun retry(failed: BrowseSnapshot) {
        if (snapshot.value != failed || failed.phase !is BrowsePhase.Error) return
        failed.route?.let(::load)
    }

    @MainThread
    fun more(route: BrowseRoute, generation: Long, intent: PageIntent) {
        val current = snapshot.value
        if (current.route != route || current.generation != generation) return
        val rows = (current.phase as? BrowsePhase.Stations)?.rows ?: return
        pager.append(route.stationQuery(), rows, intent) {
            snapshot.value = current.copy(phase = stationResults(it))
        }
    }

    private fun load(route: BrowseRoute) {
        if (!viewModelScope.isActive) return
        val loading = BrowseSnapshot(route, snapshot.value.generation + 1, BrowsePhase.Loading)
        val operation = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = fetch(route)
                currentCoroutineContext().ensureActive()
                if (snapshot.value == loading) {
                    when (route) {
                        BrowseRoute.Countries -> countries = result
                        BrowseRoute.Tags -> tags = result
                        else -> Unit
                    }
                    snapshot.value = loading.copy(phase = result)
                }
            } catch (cancelled: CancellationException) {
                if (currentCoroutineContext().isActive && snapshot.value == loading) {
                    snapshot.value = loading.copy(phase = BrowsePhase.NotRequested)
                }
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                if (snapshot.value == loading) snapshot.value = loading.copy(phase = BrowsePhase.Error(failure.toCatalogError()))
            }
        }
        request = operation
        snapshot.value = loading
        operation.start()
    }

    private suspend fun fetch(route: BrowseRoute): BrowsePhase = when (route) {
        BrowseRoute.Countries -> result(
            repository.getCountries().let { rows ->
                withContext(Dispatchers.Default) {
                    rows.distinctBy(Country::code).sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, Country::code))
                }
            }, { BrowsePhase.Countries(it) },
        )
        BrowseRoute.Tags -> result(
            repository.getTags().let { rows ->
                withContext(Dispatchers.Default) { rows.distinctBy(StationTag::key).sortedBy(StationTag::key) }
            }, { BrowsePhase.Tags(it) },
        )
        else -> stationResults(pager.first(route.stationQuery()))
    }

    private fun stationResults(rows: StationRows): BrowsePhase =
        if (rows.stations.isEmpty() && rows.tail == PageTail.End) BrowsePhase.Empty else BrowsePhase.Stations(rows)

    private fun <T> result(rows: List<T>, content: (List<T>) -> BrowsePhase): BrowsePhase =
        if (rows.isEmpty()) BrowsePhase.Empty else content(rows)

    private fun cached(route: BrowseRoute?): BrowsePhase? = when (route) {
        BrowseRoute.Countries -> countries
        BrowseRoute.Tags -> tags
        null -> null
        else -> pages.remove(route.pageKey())
    }

    private fun retainStationWindow(current: BrowseSnapshot) {
        val route = current.route ?: return
        if (route == BrowseRoute.Countries || route == BrowseRoute.Tags) return
        val phase = current.phase
        if (phase != BrowsePhase.Empty && phase !is BrowsePhase.Stations) return
        pages[route.pageKey()] = phase
        while (pages.size > RETAINED_BROWSE_PAGES ||
            pages.values.sumOf { (it as? BrowsePhase.Stations)?.values?.size ?: 0 } > RETAINED_BROWSE_STATIONS
        ) {
            pages.remove(pages.keys.first())
        }
    }

    private fun BrowseRoute.stationQuery(): StationQuery = when (this) {
        is BrowseRoute.CountryPage -> StationQuery.ByCountry(country)
        is BrowseRoute.GenrePage -> StationQuery.ByTag(tag)
        is BrowseRoute.TagPage -> StationQuery.ByTag(tag)
        BrowseRoute.Countries, BrowseRoute.Tags -> error("Directories do not contain station windows.")
    }

    private fun BrowseRoute.pageKey(): PageKey = when (this) {
        is BrowseRoute.CountryPage -> PageKey.Country(country.code)
        is BrowseRoute.GenrePage -> PageKey.ExactTag(tag)
        is BrowseRoute.TagPage -> PageKey.ExactTag(tag)
        BrowseRoute.Countries, BrowseRoute.Tags -> error("Directories have independent retention.")
    }
}
