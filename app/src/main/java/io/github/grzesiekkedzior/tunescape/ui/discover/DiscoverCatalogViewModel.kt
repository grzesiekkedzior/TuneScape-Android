package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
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
    data class Stations(val values: List<RadioStation>) : BrowsePhase
    data class Error(val reason: CatalogError) : BrowsePhase
}

internal data class BrowseSnapshot(
    val route: BrowseRoute? = null,
    val generation: Long = 0,
    val phase: BrowsePhase = BrowsePhase.NotRequested,
)

internal const val RETAINED_BROWSE_PAGES = 12
private const val BROWSE_PAGE_SIZE = 50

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
    private var request: Job? = null

    @MainThread
    fun activate(route: BrowseRoute?) {
        if (route == snapshot.value.route) return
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

    private fun load(route: BrowseRoute) {
        if (!viewModelScope.isActive) return
        val loading = BrowseSnapshot(route, snapshot.value.generation + 1, BrowsePhase.Loading)
        val operation = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = fetch(route)
                currentCoroutineContext().ensureActive()
                if (snapshot.value == loading) {
                    retain(route, result)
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
        is BrowseRoute.CountryPage -> stationResults(repository.getStationsByCountry(route.country, BROWSE_PAGE_SIZE, 0))
        is BrowseRoute.GenrePage -> stationResults(repository.getStationsByTag(route.tag, BROWSE_PAGE_SIZE, 0))
        is BrowseRoute.TagPage -> stationResults(repository.getStationsByTag(route.tag, BROWSE_PAGE_SIZE, 0))
    }

    private fun stationResults(stations: List<RadioStation>) =
        result(stations.asSequence().distinctBy(RadioStation::id).take(BROWSE_PAGE_SIZE).toList()) {
            BrowsePhase.Stations(it)
        }

    private fun <T> result(rows: List<T>, content: (List<T>) -> BrowsePhase): BrowsePhase =
        if (rows.isEmpty()) BrowsePhase.Empty else content(rows)

    private fun cached(route: BrowseRoute?): BrowsePhase? = when (route) {
        BrowseRoute.Countries -> countries
        BrowseRoute.Tags -> tags
        null -> null
        else -> pages[route.pageKey()]
    }

    private fun retain(route: BrowseRoute, result: BrowsePhase) {
        when (route) {
            BrowseRoute.Countries -> countries = result
            BrowseRoute.Tags -> tags = result
            else -> {
                pages[route.pageKey()] = result
                if (pages.size > RETAINED_BROWSE_PAGES) pages.remove(pages.keys.first())
            }
        }
    }

    private fun BrowseRoute.pageKey(): PageKey = when (this) {
        is BrowseRoute.CountryPage -> PageKey.Country(country.code)
        is BrowseRoute.GenrePage -> PageKey.ExactTag(tag)
        is BrowseRoute.TagPage -> PageKey.ExactTag(tag)
        BrowseRoute.Countries, BrowseRoute.Tags -> error("Directories have independent retention.")
    }
}
