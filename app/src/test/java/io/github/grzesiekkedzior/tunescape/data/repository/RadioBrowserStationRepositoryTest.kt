package io.github.grzesiekkedzior.tunescape.data.repository

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserRemoteDataSource
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserServerDiscovery
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserStationRepositoryTest {
    @Test
    fun constructsWithoutFetchingAndReusesTheInjectedClientAndItsDiscoveryCache() = runBlocking {
        val resolutions = AtomicInteger()
        val requests = AtomicInteger()
        val discovery = RadioBrowserServerDiscovery(
            nanoTime = { 0L },
            resolve = {
                resolutions.incrementAndGet()
                listOf("unit.api.radio-browser.info")
            },
            executor = Executor { it.run() },
        )
        val calls = OkHttpClient.Builder()
            .addInterceptor { chain ->
                // Reply before any socket or target DNS lookup can occur.
                val request = chain.request()
                requests.incrementAndGet()
                assertEquals("https", request.url.scheme)
                assertEquals("TuneScape/9.8-test", request.header("User-Agent"))
                val response = when (request.url.encodedPath) {
                    COUNTRIES_PATH -> """[{"name":"DE"}]"""
                    STATIONS_PATH -> "[" + stationJson() + "]"
                    else -> error("Unexpected catalog endpoint")
                }
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(response.toResponseBody()).build()
            }
            .build()

        try {
            val api = RadioBrowserApiClient("9.8-test", nanoTime = { 0L }, discovery = discovery, calls = calls)
            val repository: StationRepository = RadioBrowserStationRepository(RadioBrowserRemoteDataSource(api))
            assertEquals(0, resolutions.get())
            assertEquals(0, requests.get())

            assertEquals(FIRST_STATION, repository.getPopularStations().single().id)
            assertEquals(Country("DE", "Germany"), repository.getCountries().single())
            assertEquals(FIRST_STATION, repository.searchStations("radio").single().id)
            assertEquals(1, resolutions.get())
            assertEquals(3, requests.get())
        } finally {
            calls.dispatcher.executorService.shutdown()
            calls.connectionPool.evictAll()
        }
    }

    @Test
    fun passesDefaultAndExplicitPaginationAndPreservesStationIdsAcrossPages() = runBlocking {
        val transport = CatalogTransport { stationPayload() }
        val first = transport.repository.getPopularStations()
        val second = transport.repository.getPopularStations(limit = 9, offset = 50)
        assertEquals(listOf(FIRST_STATION), first.map { it.id })
        assertEquals(listOf(FIRST_STATION), second.map { it.id })
        assertEquals(listOf(
            CatalogRequest(STATIONS_PATH, stationsQuery("clickcount", "true", 50, 0), 4 * 1024 * 1024),
            CatalogRequest(STATIONS_PATH, stationsQuery("clickcount", "true", 9, 50), 4 * 1024 * 1024),
        ), transport.requests)
    }

    @Test
    fun delegatesTrimmedUnicodeSearchAndLeavesEncodingToTheTransport() = runBlocking {
        val transport = CatalogTransport { stationPayload(name = "Found") }
        val query = "Łódź 🎵 +&/%"
        val result = transport.repository.searchStations("\u2003 $query \n", limit = 7, offset = 14)
        assertEquals("Found", result.single().name)
        val params = stationsQuery("name", "false", 7, 14) + mapOf("name" to query, "nameExact" to "false")
        assertEquals(CatalogRequest(STATIONS_PATH, params, 4 * 1024 * 1024), transport.requests.single())
    }

    @Test
    fun validatesEveryPaginatedOperationIncludingBlankSearchBeforeTransport() = runBlocking {
        val transport = CatalogTransport { error("Invalid or blank query reached the transport") }
        val repository = transport.repository
        assertTrue(repository.searchStations("\t \u2003 \n").isEmpty())
        for ((limit, offset) in listOf(0 to 0, -1 to 0, 5 to -1)) {
            repositoryFailure<IllegalArgumentException> { repository.getPopularStations(limit, offset) }
            repositoryFailure<IllegalArgumentException> { repository.searchStations("   ", limit, offset) }
            repositoryFailure<IllegalArgumentException> { repository.searchStations("radio", limit, offset) }
            repositoryFailure<IllegalArgumentException> {
                repository.getStationsByCountry(Country("PL", "Poland"), limit, offset)
            }
        }
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun delegatesOnlyTheCountryCodeAndKeepsStationsWithMissingOptionalCountry() = runBlocking {
        val transport = CatalogTransport { stationPayload() }
        val country = Country("PL", "External display name")
        val result = transport.repository.getStationsByCountry(country, limit = 13, offset = 26)
        assertEquals(FIRST_STATION, result.single().id)
        assertNull(result.single().country)
        assertEquals(Country("PL", "External display name"), country)
        val params = stationsQuery("name", "false", 13, 26) + ("countrycode" to "PL")
        assertEquals(CatalogRequest(STATIONS_PATH, params, 4 * 1024 * 1024), transport.requests.single())
    }

    @Test
    fun delegatesCountryCatalogWithItsEstablishedParametersAndSizeLimit() = runBlocking {
        val transport = CatalogTransport { """[{"name":"PL","stationcount":null}]""".encodeToByteArray() }
        assertEquals(listOf(Country("PL", "Poland")), transport.repository.getCountries())
        assertEquals(
            CatalogRequest(COUNTRIES_PATH, stationsQuery("name", "false", 1000, 0), 1024 * 1024),
            transport.requests.single(),
        )
    }

    @Test
    fun propagatesNetworkFailuresWithTheirStructuredDetailsAndWithoutRetries() = runBlocking {
        val errors = listOf(
            RadioBrowserNetworkException(Kind.DISCOVERY),
            RadioBrowserNetworkException(Kind.CONNECTION),
            RadioBrowserNetworkException(Kind.TIMEOUT, retryable = true),
            RadioBrowserNetworkException(Kind.DEADLINE),
            RadioBrowserNetworkException(Kind.TLS),
            RadioBrowserNetworkException(Kind.HTTP, statusCode = 503, retryAfter = 2.seconds, retryable = true),
            RadioBrowserNetworkException(Kind.RATE_LIMITED, statusCode = 429, retryAfter = 3.seconds),
            RadioBrowserNetworkException(Kind.RESPONSE_TOO_LARGE),
        )
        for (error in errors) {
            val transport = CatalogTransport { throw error }
            val propagated = repositoryFailure<RadioBrowserNetworkException> { transport.repository.searchStations("radio") }
            assertSame(error, propagated)
            assertEquals(1, transport.requests.size)
        }
    }

    @Test
    fun propagatesInvalidUtf8RootAndSizeFailureWithoutRetrying() = runBlocking {
        val inputs = listOf(
            byteArrayOf('['.code.toByte(), 0xc0.toByte(), 0xaf.toByte(), ']'.code.toByte()) to
                RadioBrowserDecodingException.Kind.INVALID_UTF8,
            """{"name":"PL"}""".encodeToByteArray() to RadioBrowserDecodingException.Kind.INVALID_ROOT,
            ByteArray(1024 * 1024 + 1) to RadioBrowserDecodingException.Kind.INVALID_SIZE,
        )
        for ((payload, kind) in inputs) {
            val transport = CatalogTransport { payload }
            val failure = repositoryFailure<RadioBrowserDecodingException> { transport.repository.getCountries() }
            assertEquals(kind, failure.kind)
            assertNull(failure.cause)
            assertEquals(1, transport.requests.size)
        }
    }

    @Test
    fun returnsIndependentImmutableSnapshotsAndProtectedTags() = runBlocking {
        val shared = stationPayload()
        val transport = CatalogTransport { shared }
        val first = transport.repository.getPopularStations()
        val second = transport.repository.getPopularStations()
        assertNotSame(first, second)
        assertNotSame(first.single().tags, second.single().tags)
        assertEquals(first, second)

        assertThrows(UnsupportedOperationException::class.java) { (first as MutableList<RadioStation>).clear() }
        assertThrows(UnsupportedOperationException::class.java) { (first.single().tags as MutableList<String>).clear() }
        shared.fill(0)
        assertEquals(listOf("rock"), second.single().tags)
    }

    private fun stationsQuery(order: String, reverse: String, limit: Int, offset: Int) = mapOf(
        "order" to order,
        "reverse" to reverse,
        "hidebroken" to "true",
        "limit" to limit.toString(),
        "offset" to offset.toString(),
    )
}
