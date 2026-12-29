package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserMappingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class DiscoverViewModelTest {
    @Test
    fun loadsExactlyOneInitialPageAndRetainsItAcrossReentry() = withModel { model, calls, _ ->
        assertEquals(PopularUiState.NotRequested, model.state.value)
        model.setPopularActive(false)
        model.retry()
        assertTrue(calls.received.tryReceive().isFailure)

        model.setPopularActive(true)
        assertEquals(PopularUiState.Loading, model.state.value)
        val first = calls.next()
        assertEquals(50 to 0, first.window)
        model.setPopularActive(true)
        repeat(5) { model.retry() }
        assertTrue(calls.received.tryReceive().isFailure)

        val stations = listOf(station("a", "Żółć 東京"), station("b"), station("a", "Duplicate"))
        first.response.complete(stations)
        assertEquals(PopularUiState.Content(stations.take(2)), model.await { it is PopularUiState.Content })
        model.setPopularActive(false)
        model.setPopularActive(true)
        assertEquals(PopularUiState.Content(stations.take(2)), model.state.value)
        assertTrue(calls.received.tryReceive().isFailure)
    }

    @Test
    fun emptyResultIsRetainedAndCanBeExplicitlyRetried() = withModel { model, calls, _ ->
        model.setPopularActive(true)
        calls.next().response.complete(emptyList())
        assertEquals(PopularUiState.Empty, model.await { it == PopularUiState.Empty })
        model.setPopularActive(false)
        model.setPopularActive(true)
        assertTrue(calls.received.tryReceive().isFailure)
        model.retry()
        calls.next().response.complete(listOf(station("a")))
        assertEquals(PopularUiState.Content(listOf(station("a"))), model.await { it is PopularUiState.Content })
    }

    @Test
    fun mapsTypedAndUnexpectedFailuresToFixedReasons() = withModel { model, calls, _ ->
        val cases = listOf(
            RadioBrowserNetworkException(Kind.DISCOVERY) to CatalogError.Directory,
            RadioBrowserNetworkException(Kind.CONNECTION) to CatalogError.Directory,
            RadioBrowserNetworkException(Kind.MIRRORS_EXHAUSTED) to CatalogError.Directory,
            RadioBrowserNetworkException(Kind.MIRRORS_EXHAUSTED,
                cause = RadioBrowserNetworkException(Kind.TIMEOUT)) to CatalogError.Timeout,
            RadioBrowserNetworkException(Kind.TIMEOUT) to CatalogError.Timeout,
            RadioBrowserNetworkException(Kind.DEADLINE) to CatalogError.Timeout,
            RadioBrowserNetworkException(Kind.TLS) to CatalogError.SecureConnection,
            RadioBrowserNetworkException(Kind.HTTP, 503) to CatalogError.Server,
            RadioBrowserNetworkException(Kind.RATE_LIMITED) to CatalogError.Server,
            RadioBrowserNetworkException(Kind.RESPONSE_TOO_LARGE) to CatalogError.InvalidResponse,
            RadioBrowserNetworkException(Kind.INVALID_RESPONSE) to CatalogError.InvalidResponse,
            RadioBrowserDecodingException(RadioBrowserDecodingException.Kind.INVALID_JSON) to CatalogError.InvalidResponse,
            RadioBrowserMappingException() to CatalogError.InvalidResponse,
            IllegalStateException("Sensitive repository diagnostic") to CatalogError.Unexpected,
        )
        model.setPopularActive(true)
        for ((failure, reason) in cases) {
            calls.next().response.completeExceptionally(failure)
            assertEquals(PopularUiState.Error(reason), model.await { it is PopularUiState.Error })
            model.retry()
        }
        calls.next().response.complete(emptyList())
        assertEquals(PopularUiState.Empty, model.await { it == PopularUiState.Empty })
    }

    @Test
    fun reentryAfterErrorWaitsForOneExplicitRetry() = withModel { model, calls, _ ->
        model.setPopularActive(true)
        calls.next().response.completeExceptionally(RadioBrowserNetworkException(Kind.TLS))
        val error = model.await { it is PopularUiState.Error }
        model.setPopularActive(false)
        model.retry()
        model.setPopularActive(true)
        assertEquals(error, model.state.value)
        assertTrue(calls.received.tryReceive().isFailure)

        repeat(9) { model.retry() }
        val retry = calls.next()
        assertEquals(PopularUiState.Loading, model.state.value)
        assertTrue(calls.received.tryReceive().isFailure)
        retry.response.complete(listOf(station("recovered")))
        assertEquals(PopularUiState.Content(listOf(station("recovered"))), model.await { it is PopularUiState.Content })
    }

    @Test
    fun leavingCancelsTheRequestAndReturningCanStartANewPage() = withModel { model, calls, _ ->
        model.setPopularActive(true)
        val old = calls.next()
        model.setPopularActive(false)
        assertEquals(PopularUiState.NotRequested, model.state.value)
        withTimeout(5_000) { old.finished.await() }

        model.setPopularActive(true)
        calls.next().response.complete(emptyList())
        assertEquals(PopularUiState.Empty, model.await { it == PopularUiState.Empty })
    }

    @Test
    fun clearingViewModelStoreCancelsTheRequestWithoutPublishingAnError() = withModel { model, calls, store ->
        model.setPopularActive(true)
        val old = calls.next()
        store.clear()
        withTimeout(5_000) { old.finished.await() }
        model.setPopularActive(false)
        model.setPopularActive(true)
        assertEquals(PopularUiState.NotRequested, model.state.value)
        assertTrue(calls.received.tryReceive().isFailure)
    }

    @Test
    fun staleNonCooperativeResultCannotOverwriteTheNewPage() = runBlocking {
        val delayed = CompletableDeferred<Continuation<List<RadioStation>>>()
        var invocation = 0
        val repository = PopularOnly { _, _ ->
            if (++invocation == 1) suspendCoroutine { delayed.complete(it) }
            else listOf(station("new"))
        }
        val store = ViewModelStore()
        val model = model(store, coroutineContext[Job], this, repository)
        try {
            model.setPopularActive(true)
            val old = withTimeout(5_000) { delayed.await() }
            model.setPopularActive(false)
            model.setPopularActive(true)
            try {
                assertEquals(PopularUiState.Content(listOf(station("new"))), model.await { it is PopularUiState.Content })
            } finally {
                old.resume(listOf(station("old")))
            }
            // Yield to the late continuation on the same dispatcher.
            kotlinx.coroutines.yield()
            assertEquals(PopularUiState.Content(listOf(station("new"))), model.state.value)
        } finally {
            store.clear()
        }
    }

    private fun withModel(test: suspend (DiscoverViewModel, ControlledCalls, ViewModelStore) -> Unit) = runBlocking {
        val store = ViewModelStore()
        val calls = ControlledCalls()
        val model = model(store, coroutineContext[Job], this, calls.repository)
        try {
            withTimeout(10_000) { test(model, calls, store) }
        } finally {
            store.clear()
        }
    }

    private fun model(store: ViewModelStore, parent: Job?, caller: CoroutineScope, repository: StationRepository) =
        ViewModelProvider.create(store, viewModelFactory {
            initializer {
                DiscoverViewModel(repository, CoroutineScope(caller.coroutineContext + SupervisorJob(parent)))
            }
        })[DiscoverViewModel::class]

    private suspend fun DiscoverViewModel.await(predicate: (PopularUiState) -> Boolean) =
        withTimeout(5_000) { state.first(predicate) }

    private class ControlledCalls {
        val received = Channel<Operation>(Channel.UNLIMITED)
        val repository = PopularOnly { limit, offset ->
            val op = Operation(limit to offset)
            received.send(op)
            try {
                op.response.await()
            } finally {
                op.finished.complete(Unit)
            }
        }
        suspend fun next() = withTimeout(5_000) { received.receive() }
    }

    private data class Operation(val window: Pair<Int, Int>) {
        val response = CompletableDeferred<List<RadioStation>>()
        val finished = CompletableDeferred<Unit>()
    }

    private class PopularOnly(val load: suspend (Int, Int) -> List<RadioStation>) : FixtureStationRepository {
        override suspend fun getPopularStations(limit: Int, offset: Int) = load(limit, offset)
        override suspend fun searchStations(query: String, limit: Int, offset: Int) = error("Unexpected search")
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = error("Unexpected country")
        override suspend fun getCountries() = error("Unexpected countries")
        override suspend fun getTags() = error("Unexpected tags")
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = error("Unexpected tag stations")
    }

    private fun station(id: String, name: String = id) = RadioStation(id, name, "https://fixture.invalid/live")
}
