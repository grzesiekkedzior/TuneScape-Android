package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException.Kind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserRemoteDataSourceTest {
    @Test
    fun requestsPopularStationsWithExactQueryAndLimit() = runBlocking {
        val transport = RecordingTransport("""[{"name":"popular"}]""")
        val batch = transport.source.getPopularStations(12, 4)
        assertEquals("popular", batch.records.single().name)
        assertEquals(Request("/json/stations/search", listOf(
            "order" to "clickcount", "reverse" to "true", "hidebroken" to "true",
            "limit" to "12", "offset" to "4",
        ), 4 * 1024 * 1024), transport.requests.single())
    }

    @Test
    fun passesTrimmedUnicodeQueryThroughTheExistingUrlEncoder() = runBlocking {
        val transport = RecordingTransport("[{}]")
        val query = "\u0141\u00f3d\u017a \ud83c\udfb5 +&/%"
        transport.source.searchStations("\t $query \n", 50, 0)
        val sent = transport.requests.single()
        assertEquals(Request("/json/stations/search", listOf(
            "name" to query, "nameExact" to "false",
            "order" to "name", "reverse" to "false", "hidebroken" to "true",
            "limit" to "50", "offset" to "0",
        ), 4 * 1024 * 1024), sent)
        val url = buildRequest("de1.api.radio-browser.info", sent.endpoint, sent.query, "TuneScape/1.0").url
        assertEquals(query, url.queryParameter("name"))
    }

    @Test
    fun requestsStationsByCountryWithExactQueryAndLimit() = runBlocking {
        val transport = RecordingTransport("[{}]")
        transport.source.getStationsByCountry("PL", 7, Int.MAX_VALUE)
        assertEquals(Request("/json/stations/search", listOf(
            "countrycode" to "PL", "order" to "name", "reverse" to "false", "hidebroken" to "true",
            "limit" to "7", "offset" to Int.MAX_VALUE.toString(),
        ), 4 * 1024 * 1024), transport.requests.single())
    }

    @Test
    fun requestsCountriesWithItsOwnEndpointAndResponseCap() = runBlocking {
        val transport = RecordingTransport("""[{"name":"PL","stationcount":9}]""")
        assertEquals(9, transport.source.getCountries().records.single().stationCount)
        assertEquals(Request("/json/countrycodes", listOf(
            "order" to "name", "reverse" to "false", "hidebroken" to "true",
            "limit" to "1000", "offset" to "0",
        ), 1024 * 1024), transport.requests.single())
    }

    @Test
    fun validatesArgumentsBeforeTransportIncludingBlankSearchPagination() = runBlocking {
        val transport = RecordingTransport("[]")
        for ((limit, offset) in listOf(0 to 0, -1 to 0, 1 to -1)) {
            rejectsArgument { transport.source.getPopularStations(limit, offset) }
            rejectsArgument { transport.source.searchStations("   ", limit, offset) }
            rejectsArgument { transport.source.getStationsByCountry("PL", limit, offset) }
        }
        for (code in listOf("", "P", "pl", "PL ", "PLX", "P1", "P\u0141")) {
            rejectsArgument { transport.source.getStationsByCountry(code, 1, 0) }
        }
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun constructionAndBlankSearchHaveNoTransportSideEffects() = runBlocking {
        val transport = RecordingTransport("[]")
        assertTrue(transport.requests.isEmpty())
        val batch = transport.source.searchStations(" \t\u2003\n ", 1, 0)
        assertEquals(DecodedBatch<Nothing>(emptyList(), 0, 0, 0), batch)
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun propagatesTransportExceptionUnchangedWithoutDecoding() = runBlocking {
        val failure = RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.DISCOVERY)
        val source = RadioBrowserRemoteDataSource(
            get = { _, _, _ -> throw failure },
            decoder = RadioBrowserJsonDecoder { error("Attempted to decode a transport failure") },
        )
        try {
            source.getCountries()
            throw AssertionError("Expected the transport failure")
        } catch (caught: RadioBrowserNetworkException) {
            assertSame(failure, caught)
        }
    }

    @Test
    fun propagatesDecodingFailureWithoutRetry() = runBlocking {
        val transport = RecordingTransport("""[{"unknown":NaN}]""")
        expectDecodingFailure(Kind.INVALID_JSON) { transport.source.getPopularStations(1, 0) }
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun preservesTransportCancellationWithoutDecodingOrRetry() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        var attempts = 0
        val source = RadioBrowserRemoteDataSource(
            get = { _, _, _ ->
                attempts++
                entered.complete(Unit)
                awaitCancellation()
            },
            decoder = RadioBrowserJsonDecoder { error("Attempted to decode a cancelled request") },
        )
        val observed = CompletableDeferred<CancellationException>()
        val request = launch {
            try {
                source.getCountries()
                throw AssertionError("Expected cancellation")
            } catch (failure: CancellationException) {
                observed.complete(failure)
                throw failure
            }
        }
        entered.await()
        request.cancelAndJoin()
        assertTrue(observed.isCompleted)
        assertTrue(request.isCancelled)
        assertEquals(1, attempts)
    }

    private suspend fun rejectsArgument(call: suspend () -> Any) {
        try {
            call()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected invalid catalog arguments")
    }

    private data class Request(val endpoint: String, val query: List<Pair<String, String>>, val byteLimit: Int)

    private class RecordingTransport(response: String) {
        val requests = mutableListOf<Request>()
        val source = RadioBrowserRemoteDataSource(get = { endpoint, query, byteLimit ->
            requests += Request(endpoint, query, byteLimit)
            response.encodeToByteArray()
        })
    }
}
