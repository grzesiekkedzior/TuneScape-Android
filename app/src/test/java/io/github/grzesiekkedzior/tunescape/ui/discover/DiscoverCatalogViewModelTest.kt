package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.repository.fixtureStationPage
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.Category
import io.github.grzesiekkedzior.tunescape.ui.navigation.Detail
import io.github.grzesiekkedzior.tunescape.ui.navigation.Genre
import io.github.grzesiekkedzior.tunescape.ui.navigation.Primary
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class DiscoverCatalogViewModelTest {
    @Test
    fun directoriesLoadOnDemandSortAndRetainValidData() = controlled {
        val release = CompletableDeferred<Unit>()
        countryDirectory = {
            release.await()
            listOf(Country("PL", "Poland", 3), Country("AT", "Austria"), Country("PL", "Repeated"))
        }
        tagDirectory = { listOf(StationTag("Électro", 2), StationTag("ambient"), StationTag("AMBIENT", 7)) }
        assertEquals(BrowseSnapshot(), model.state.value)
        model.activate(null)
        assertTrue(calls.isEmpty())
        model.activate(BrowseRoute.Countries)
        assertEquals(BrowsePhase.Loading, model.state.value.phase)
        repeat(5) { model.activate(BrowseRoute.Countries) }
        release.complete(Unit)
        assertEquals(listOf("AT", "PL"), (settled() as BrowsePhase.Countries).values.map(Country::code))
        model.activate(BrowseRoute.Tags)
        assertEquals(listOf("ambient", "Électro"), (settled() as BrowsePhase.Tags).values.map(StationTag::name))
        model.activate(null)
        model.activate(BrowseRoute.Countries)
        assertTrue(model.state.value.phase is BrowsePhase.Countries)
        model.activate(BrowseRoute.Tags)
        assertTrue(model.state.value.phase is BrowsePhase.Tags)
        assertEquals(listOf("countries", "tags"), calls)
    }

    @Test
    fun retriesOnlyTheCurrentErrorAndRetainsSuccessfulEmptyPages() = controlled {
        var fail = true
        countryDirectory = {
            if (fail) throw RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.DISCOVERY)
            emptyList()
        }
        model.activate(BrowseRoute.Countries)
        assertEquals(BrowsePhase.Error(CatalogError.Directory), settled())
        val countryError = model.state.value
        val tag = BrowseRoute.TagPage("empty")
        model.activate(tag)
        model.retry(countryError)
        assertEquals(BrowsePhase.Empty, settled())
        model.activate(BrowseRoute.Countries)
        assertEquals(BrowsePhase.Error(CatalogError.Directory), settled())
        val fresh = model.state.value
        fail = false
        model.retry(countryError)
        repeat(5) { model.retry(fresh) }
        assertEquals(BrowsePhase.Empty, settled())
        model.activate(tag)
        assertEquals(BrowsePhase.Empty, model.state.value.phase)
        assertEquals(listOf("countries", "tag:empty", "countries", "countries"), calls)
    }

    @Test
    fun ignoresLateCountryResultsAndCancelsNextWorkWhenDestroyed() = controlled {
        val old = CompletableDeferred<Continuation<List<RadioStation>>>()
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        stationPage = { key ->
            when (key) {
                "country:PL" -> suspendCoroutine { old.complete(it) }
                "country:DE" -> listOf(station("fresh"))
                else -> try {
                    started.complete(Unit)
                    kotlinx.coroutines.awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            }
        }
        val poland = BrowseRoute.CountryPage(Country("PL", "Poland"))
        val germany = BrowseRoute.CountryPage(Country("DE", "Germany"))
        model.activate(poland)
        val continuation = old.await()
        try {
            model.activate(germany)
            assertEquals(BrowsePhase.Stations(listOf(station("fresh"))), settled())
        } finally {
            continuation.resume(listOf(station("stale")))
        }
        yield()
        assertEquals(germany, model.state.value.route)
        assertEquals(BrowsePhase.Stations(listOf(station("fresh"))), model.state.value.phase)
        model.activate(BrowseRoute.TagPage("pending"))
        started.await()
        store.clear()
        cancelled.await()
    }

    @Test
    fun sharedExactCriteriaUseOnePageAndOldLeastUsedEntriesAreEvicted() = controlled {
        stationPage = { key -> listOf(station(key), station(key)) }
        val jazz = BrowseRoute.GenrePage(Genre.Jazz, null, "jazz")
        model.activate(jazz)
        assertEquals(1, (settled() as BrowsePhase.Stations).values.size)
        model.activate(BrowseRoute.TagPage("jazz"))
        assertTrue(model.state.value.phase is BrowsePhase.Stations)
        assertEquals(listOf("tag:jazz"), calls)
        repeat(RETAINED_BROWSE_PAGES) { index ->
            model.activate(BrowseRoute.TagPage("later-$index"))
            settled()
        }
        model.activate(jazz)
        settled()
        assertEquals(2, calls.count { it == "tag:jazz" })
    }

    @Test
    fun keepsBoundedInactiveStationRowsAndRestoresContinuationAcrossRoutes() = controlled {
        window = { query, limit, offset ->
            val name = (query as StationQuery.ByTag).name
            calls += "$name:$offset"
            fixtureStationPage(List(limit) { station("$name-${offset + it}") }, limit, offset)
        }
        val jazz = BrowseRoute.GenrePage(Genre.Jazz, null, "jazz")
        val subgenre = BrowseRoute.GenrePage(Genre.Jazz, R.string.smooth_jazz, "smooth jazz")
        val rockTag = BrowseRoute.TagPage("rock")
        model.activate(jazz)
        settled()
        repeat(8) { advance() }
        assertEquals(450, (model.state.value.phase as BrowsePhase.Stations).values.size)
        model.activate(subgenre)
        settled()
        repeat(8) { advance() }
        model.activate(rockTag)
        settled()
        model.activate(subgenre)
        assertEquals(450, (model.state.value.phase as BrowsePhase.Stations).values.size)
        assertEquals(1, calls.count { it == "smooth jazz:0" })
        advance()
        assertEquals("smooth jazz:450", calls.last())
        model.activate(jazz)
        settled()
        assertEquals(2, calls.count { it == "jazz:0" })
    }

    @Test
    fun curatedAliasesAreUniqueAndGlobalSearchRestoresNestedRoutes() {
        val all = Genre.entries.flatMap { listOfNotNull(it.stationTag) + it.subgenres.values }
        assertEquals(all.size, all.toSet().size)
        assertEquals("hip-hop", Genre.HipHop.exactTag(null))
        assertEquals("indie", Genre.Rock.exactTag(R.string.indie))
        assertEquals("smooth jazz", Genre.Jazz.exactTag(R.string.smooth_jazz))
        assertNull(Genre.Jazz.exactTag(R.string.indie))
        assertNull(Genre.AllTags.exactTag(null))

        val nav = AppViewModel()
        nav.query("jazz")
        assertTrue(nav.state.value.isSearchActive)
        nav.back()
        assertTrue(nav.state.value.isPopular)
        nav.category(Category.Countries)
        nav.query("jazz")
        assertTrue(nav.state.value.isSearchActive)
        assertNull(nav.state.value.browseRoute)
        nav.back()
        assertEquals(BrowseRoute.Countries, nav.state.value.browseRoute)
        nav.open(Detail.CountryStations(Country("PL", "Poland")))
        val country = nav.state.value.browseRoute
        nav.query("jazz")
        assertTrue(nav.state.value.isSearchActive)
        assertNull(nav.state.value.browseRoute)
        nav.back()
        assertEquals(country, nav.state.value.browseRoute)
        nav.primary(Primary.Settings)
        assertNull(nav.state.value.browseRoute)
        nav.primary(Primary.Discover)
        assertEquals(country, nav.state.value.browseRoute)

        nav.query("jazz")
        nav.category(Category.Genres)
        assertFalse(nav.state.value.isSearchActive)
        assertNull(nav.state.value.detail)
        nav.query("jazz")
        assertTrue(nav.state.value.isSearchActive)
        nav.query("")
        assertEquals(Category.Genres, nav.state.value.category)
        assertNull(nav.state.value.detail)
        nav.open(Detail.GenreStations(Genre.Jazz))
        assertEquals("jazz", (nav.state.value.browseRoute as BrowseRoute.GenrePage).tag)
        nav.filter(R.string.smooth_jazz)
        val subgenre = nav.state.value.browseRoute
        nav.query("jazz")
        nav.query("")
        assertEquals(subgenre, nav.state.value.browseRoute)
        nav.filter(null)
        assertEquals("jazz", (nav.state.value.browseRoute as BrowseRoute.GenrePage).tag)
        nav.back()
        nav.open(Detail.Tags)
        nav.tagQuery("rock")
        nav.query("BBC")
        assertTrue(nav.state.value.isSearchActive)
        assertNull(nav.state.value.browseRoute)
        nav.back()
        assertEquals(BrowseRoute.Tags, nav.state.value.browseRoute)
        assertEquals("rock", nav.state.value.tagQuery)
        nav.open(Detail.TagStations("classic rock"))
        nav.primary(Primary.Favorites)
        assertNull(nav.state.value.browseRoute)
        nav.primary(Primary.Discover)
        assertEquals(BrowseRoute.TagPage("classic rock"), nav.state.value.browseRoute)
        nav.query("BBC")
        nav.query("")
        assertEquals(BrowseRoute.TagPage("classic rock"), nav.state.value.browseRoute)
        nav.back()
        assertEquals(BrowseRoute.Tags, nav.state.value.browseRoute)
        assertEquals("rock", nav.state.value.tagQuery)
    }

    private fun controlled(block: suspend Fixture.() -> Unit) = runBlocking {
        val fixture = Fixture(this)
        try {
            withTimeout(6_000) { fixture.block() }
        } finally {
            fixture.store.clear()
        }
    }

    private class Fixture(caller: CoroutineScope) : FixtureStationRepository {
        val store = ViewModelStore()
        val calls = mutableListOf<String>()
        var countryDirectory: suspend () -> List<Country> = { emptyList() }
        var tagDirectory: suspend () -> List<StationTag> = { emptyList() }
        var stationPage: suspend (String) -> List<RadioStation> = { emptyList() }
        var window: (suspend (StationQuery, Int, Int) -> StationPage)? = null
        val model = ViewModelProvider.create(store, viewModelFactory {
            initializer {
                DiscoverCatalogViewModel(this@Fixture, CoroutineScope(caller.coroutineContext + SupervisorJob(caller.coroutineContext[Job])))
            }
        })[DiscoverCatalogViewModel::class]

        suspend fun settled() = model.state.first { it.phase !in listOf(BrowsePhase.NotRequested, BrowsePhase.Loading) }.phase

        suspend fun advance() {
            val snapshot = model.state.value
            val route = checkNotNull(snapshot.route)
            val phase = snapshot.phase as BrowsePhase.Stations
            val cursor = (phase.rows.tail as PageTail.Ready).cursor
            model.more(route, snapshot.generation, PageIntent(cursor, automatic = true))
            model.state.first { (it.phase as? BrowsePhase.Stations)?.rows?.tail != PageTail.Loading }
        }

        override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int) =
            window?.invoke(query, limit, offset) ?: super.getStationPage(query, limit, offset)

        override suspend fun getCountries(): List<Country> {
            calls += "countries"
            return countryDirectory()
        }

        override suspend fun getTags(): List<StationTag> {
            calls += "tags"
            return tagDirectory()
        }

        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = load("country:${country.code}", limit, offset)
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = load("tag:$tag", limit, offset)
        override suspend fun getPopularStations(limit: Int, offset: Int) = error("Unexpected Popular")
        override suspend fun searchStations(query: String, limit: Int, offset: Int) = error("Unexpected Search")

        private suspend fun load(key: String, limit: Int, offset: Int): List<RadioStation> {
            assertEquals(50 to 0, limit to offset)
            calls += key
            return stationPage(key)
        }
    }

    private companion object {
        fun station(id: String) = RadioStation(id, id, "https://fixture.invalid/live")
    }
}
