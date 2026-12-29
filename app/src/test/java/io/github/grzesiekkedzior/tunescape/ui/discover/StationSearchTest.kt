package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.Category
import io.github.grzesiekkedzior.tunescape.ui.navigation.Primary
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class StationSearchTest {
    @Test
    fun keepsInputAndNavigationSeparateFromNormalizedIdentity() {
        val navigation = AppViewModel()
        assertNull(navigation.state.value.searchQuery)
        navigation.query(" \t\u2003 ")
        assertNull(navigation.state.value.searchQuery)
        assertTrue(navigation.state.value.isPopular)
        navigation.category(Category.Genres)
        navigation.query("  Żółć  東京 & FM?  ")
        val first = navigation.state.value.searchQuery
        assertEquals("Żółć  東京 & FM?", first?.name)
        assertEquals("  Żółć  東京 & FM?  ", navigation.state.value.query)
        assertTrue(navigation.state.value.isSearchActive)
        navigation.query("Żółć  東京 & FM?")
        assertEquals(first, navigation.state.value.searchQuery)
        navigation.primary(Primary.Settings)
        assertFalse(navigation.state.value.isSearchActive)
        navigation.back()
        assertEquals(first, navigation.state.value.searchQuery)
        navigation.back()
        assertNull(navigation.state.value.searchQuery)
        assertEquals(Category.Genres, navigation.state.value.category)
        navigation.query("Żółć  東京 & FM?")
        assertNotEquals(first, navigation.state.value.searchQuery)
        navigation.category(Category.Countries)
        assertEquals("", navigation.state.value.query)
    }

    @Test
    fun lengthLimitRetainsFullUnicodeCodePoints() {
        val emoji = "🎵"
        val input = "a".repeat(127) + emoji
        assertEquals(input, boundSearchInput(input + "z"))
        assertTrue(SearchQuery(emoji.repeat(2), 1).eligible)
        assertFalse(SearchQuery(emoji, 2).eligible)
    }

    @Test
    fun idleAndShortQueriesNeverStartARequest() = controlled {
        assertEquals(SearchUiState.Idle, model.searchState.value)
        val short = SearchQuery("é", 1)
        model.setSearchRoute(short, true)
        model.submitSearch(short)
        model.retrySearch(short)
        assertEquals(SearchUiState.TooShort(short), model.searchState.value)
        assertTrue(gates.tryReceive().isFailure)
        assertTrue(requests.tryReceive().isFailure)
        model.setSearchRoute(null, false)
        assertEquals(SearchUiState.Idle, model.searchState.value)
    }

    @Test
    fun rapidTypingDebouncesOnceAndRetainsServerOrder() = controlled {
        val first = SearchQuery("ja", 1)
        model.setSearchRoute(first, true)
        val initial = gates.receive()
        val final = SearchQuery("jazz", 2)
        model.setSearchRoute(final, true)
        val gate = gates.receive()
        model.setSearchRoute(final, true)
        assertEquals(400L, gate.millis)
        assertEquals(SearchUiState.Debouncing(final), model.searchState.value)
        initial.release.complete(Unit)
        assertTrue(requests.tryReceive().isFailure)
        assertTrue(gates.tryReceive().isFailure)
        gate.release.complete(Unit)
        val request = requests.receive()
        assertEquals(Triple("jazz", 50, 0), request.arguments)
        assertEquals(SearchUiState.Loading(final), model.searchState.value)
        request.result.complete(listOf(station("z"), station("a"), station("z")))
        val completed = model.searchState.first { it is SearchUiState.Content }
        assertEquals(SearchUiState.Content(final, listOf(station("z"), station("a"))), completed)
        model.setSearchRoute(final, false)
        model.setSearchRoute(final, true)
        assertEquals(completed, model.searchState.value)
        assertTrue(gates.tryReceive().isFailure)
    }

    @Test
    fun imeBypassesDebounceAndRetryOnlyAcceptsCurrentError() = controlled {
        val query = SearchQuery("BBC", 1)
        model.setSearchRoute(query, true)
        val pending = gates.receive()
        repeat(2) { model.submitSearch(query) }
        val call = requests.receive()
        pending.release.complete(Unit)
        assertTrue(requests.tryReceive().isFailure)
        call.result.completeExceptionally(RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.TLS))
        assertEquals(SearchUiState.Error(query, CatalogError.SecureConnection),
            model.searchState.first { it is SearchUiState.Error })
        model.retrySearch(query.copy(revision = 0))
        assertTrue(requests.tryReceive().isFailure)
        repeat(4) { model.retrySearch(query) }
        requests.receive().result.complete(emptyList())
        assertEquals(SearchUiState.Empty(query), model.searchState.first { it is SearchUiState.Empty })
        assertTrue(requests.tryReceive().isFailure)
    }

    @Test
    fun replacementClearingAndDepartureCancelActiveSearchAndRetainPopular() = controlled {
        model.setPopularActive(true)
        val popular = model.state.first { it is PopularUiState.Content }
        model.setPopularActive(false)
        val old = start(SearchQuery("old", 1))
        val query = SearchQuery("new", 2)
        val latest = start(query)
        old.finished.await()
        model.setSearchRoute(query, false)
        latest.finished.await()
        assertEquals(SearchUiState.Idle, model.searchState.value)
        val resumed = start(query)
        model.setSearchRoute(null, false)
        resumed.finished.await()
        assertEquals(SearchUiState.Idle, model.searchState.value)
        model.setPopularActive(true)
        assertEquals(popular, model.state.value)
        assertEquals(1, popularLoads)
    }

    @Test
    fun clearingViewModelStoreCancelsTheOperation() = controlled {
        val active = start(SearchQuery("open", 1))
        store.clear()
        active.finished.await()
        assertFalse(model.searchState.value is SearchUiState.Error)
    }

    @Test
    fun nonCooperativeCompletionCannotPublishAfterClearingAndResubmittingSameName() = controlled {
        val retired = CompletableDeferred<Continuation<List<RadioStation>>>()
        searchOverride = { _, _, _ -> suspendCoroutine { retired.complete(it) } }
        val old = SearchQuery("jazz", 1)
        model.setSearchRoute(old, true)
        model.submitSearch(old)
        val continuation = retired.await()
        try {
            model.setSearchRoute(null, false)
            searchOverride = null
            val new = SearchQuery("jazz", 3)
            start(new).result.complete(listOf(station("fresh")))
            assertEquals(SearchUiState.Content(new, listOf(station("fresh"))),
                model.searchState.first { it is SearchUiState.Content })
        } finally {
            continuation.resume(listOf(station("stale")))
        }
        yield()
        assertEquals("fresh", (model.searchState.value as SearchUiState.Content).stations.single().id)
    }

    @Test
    fun externalDraftSurvivesReentryAndEditsUntilExplicitSubmission() = controlled {
        val navigation = AppViewModel()
        fun route() {
            val state = navigation.state.value
            model.setSearchRoute(state.searchQuery, state.isSearchActive && !state.pendingExternal)
        }
        navigation.prefill("Test Radio")
        val original = requireNotNull(navigation.state.value.searchQuery)
        route()
        navigation.primary(Primary.Settings)
        route()
        navigation.back()
        route()
        navigation.query("Test Radio FM")
        route()
        navigation.query(" Test Radio ")
        navigation.confirmSearch(original)
        route()
        yield()
        assertTrue(gates.tryReceive().isFailure)
        assertTrue(requests.tryReceive().isFailure)
        val submitted = requireNotNull(navigation.state.value.searchQuery)
        navigation.confirmSearch(submitted)
        route()
        model.submitSearch(submitted)
        model.submitSearch(submitted)
        assertEquals("Test Radio", requests.receive().arguments.first)
        assertTrue(requests.tryReceive().isFailure)
        navigation.prefill("Test Radio")
        route()
        navigation.query("")
        navigation.query("Jazz")
        route()
        gates.receive().release.complete(Unit)
        assertEquals("Jazz", requests.receive().arguments.first)
        model.setSearchRoute(null, false)
    }

    private fun controlled(block: suspend Fixture.() -> Unit) = runBlocking {
        val fixture = Fixture(this)
        try {
            withTimeout(5_000) { fixture.block() }
        } finally {
            fixture.store.clear()
        }
    }

    private class Fixture(caller: CoroutineScope) : FixtureStationRepository {
        val store = ViewModelStore()
        val gates = Channel<Gate>(Channel.UNLIMITED)
        val requests = Channel<Request>(Channel.UNLIMITED)
        var popularLoads = 0
        var searchOverride: (suspend (String, Int, Int) -> List<RadioStation>)? = null
        val model = ViewModelProvider.create(store, viewModelFactory {
            initializer {
                DiscoverViewModel(this@Fixture, CoroutineScope(caller.coroutineContext + SupervisorJob(caller.coroutineContext[Job]))) {
                    val gate = Gate(it)
                    gates.send(gate)
                    gate.release.await()
                }
            }
        })[DiscoverViewModel::class]

        suspend fun start(query: SearchQuery): Request {
            model.setSearchRoute(query, true)
            model.submitSearch(query)
            return requests.receive()
        }

        override suspend fun getPopularStations(limit: Int, offset: Int): List<RadioStation> {
            popularLoads++
            return listOf(station("popular"))
        }

        override suspend fun searchStations(query: String, limit: Int, offset: Int): List<RadioStation> {
            searchOverride?.let { return it(query, limit, offset) }
            val call = Request(Triple(query, limit, offset))
            requests.send(call)
            try {
                return call.result.await()
            } finally {
                call.finished.complete(Unit)
            }
        }

        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = error("Unexpected country")
        override suspend fun getCountries() = error("Unexpected countries")
        override suspend fun getTags() = error("Unexpected tags")
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = error("Unexpected tag stations")
    }

    private data class Gate(val millis: Long, val release: CompletableDeferred<Unit> = CompletableDeferred())
    private data class Request(
        val arguments: Triple<String, Int, Int>,
        val result: CompletableDeferred<List<RadioStation>> = CompletableDeferred(),
        val finished: CompletableDeferred<Unit> = CompletableDeferred(),
    )

    private companion object {
        fun station(id: String) = RadioStation(id, id, "https://fixture.invalid/live")
    }
}
