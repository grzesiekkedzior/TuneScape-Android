package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserMappingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import io.github.grzesiekkedzior.tunescape.model.Country
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okhttp3.Protocol
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSocketPipelineTest {
    @Test
    fun allOperationsUseProductionHttpsRequestsAndOnePersistentConnection() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            repeat(3) { server.enqueueJson(STATION_PAGE) }
            server.enqueueJson("""[{"name":" de ","stationcount":"ignored"},{"name":"PL"},{"name":"DE"},{"name":"XK"}]""")
            val repository = fixture.repository(fixture.api(MIRROR_A))
            val page = repository.getPopularStations(7, 14)
            val unicode = "Łódź 🎵 +&/%"
            assertEquals(page, repository.searchStations(" $unicode ", 3, 6))
            assertEquals(page, repository.getStationsByCountry(Country("PL", "Poland"), 4, 8))
            assertEquals(listOf(Country("DE", "Germany"), Country("PL", "Poland")), repository.getCountries())
            assertEquals(listOf(SECOND, FIRST), page.map { it.id })
            assertEquals("Łódź 🎵", page.last().name)
            assertEquals("https://station.invalid/live?a=%2F", page.last().streamUrl)
            assertEquals(listOf("rock", "日本語"), page.last().tags)
            assertNull(page.last().faviconUrl)
            assertNull(page.last().bitrate)

            val calls = List(4) { server.recorded() }
            assertEquals(listOf(STATIONS, STATIONS, STATIONS, COUNTRIES), calls.map { it.url.encodedPath })
            val pairs = listOf(
                mapOf("order" to "clickcount", "reverse" to "true", "hidebroken" to "true", "limit" to "7", "offset" to "14"),
                mapOf("name" to unicode, "nameExact" to "false", "order" to "name", "reverse" to "false",
                    "hidebroken" to "true", "limit" to "3", "offset" to "6"),
                mapOf("countrycode" to "PL", "order" to "name", "reverse" to "false",
                    "hidebroken" to "true", "limit" to "4", "offset" to "8"),
                mapOf("order" to "name", "reverse" to "false", "hidebroken" to "true", "limit" to "1000", "offset" to "0"),
            )
            calls.zip(pairs).forEach { (request, parameters) ->
                assertEquals(parameters.keys, request.url.queryParameterNames)
                parameters.forEach { (key, value) -> assertEquals(listOf(value), request.url.queryParameterValues(key)) }
                assertEquals("GET", request.method)
                assertEquals(MIRROR_A, request.url.host)
                assertEquals(MIRROR_A, request.headers["Host"])
                assertEquals("application/json", request.headers["Accept"])
                assertEquals("TuneScape/1c-test", request.headers["User-Agent"])
                for (header in listOf("Authorization", "Proxy-Authorization", "Cookie")) assertNull(request.headers[header])
                assertNotNull(request.handshake)
                assertEquals(listOf(MIRROR_A), request.handshakeServerNames)
            }
            assertEquals(listOf(0, 1, 2, 3), calls.map { it.exchangeIndex })
            assertEquals(1, calls.map { it.connectionIndex }.distinct().size)
            assertEquals(1, fixture.resolutions.get())
            assertEquals(4, fixture.calls.size)
            repeat(4) { assertNotNull(fixture.endedCalls.poll(5, TimeUnit.SECONDS)) }
            assertEquals(4, fixture.acquisitions.size)
            fixture.acquisitions.forEach { assertSame(fixture.acquisitions.first().connection, it.connection) }
        }
    }

    @Test
    fun rejectsUntrustedCertificateAndDoesNotTryAnotherMirror() = runBlocking {
        CatalogSocketFixture(trusted = false).use { fixture ->
            val first = fixture.server(MIRROR_A)
            val second = fixture.server(MIRROR_B)
            val api = fixture.api(MIRROR_A, MIRROR_B)
            assertEquals(Kind.TLS, catalogFailure<RadioBrowserNetworkException> { api.get(STATIONS, maxResponseBytes = 1024) }.kind)
            assertEquals(1, fixture.calls.size)
            assertEquals(0, first.requestCount)
            assertEquals(0, second.requestCount)
        }
    }

    @Test
    fun rejectsHostnameMismatchAndDoesNotTryAnotherMirror() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            fixture.server(MIRROR_A, certificateName = "other.invalid")
            val second = fixture.server(MIRROR_B)
            val api = fixture.api(MIRROR_A, MIRROR_B)
            assertEquals(Kind.TLS, catalogFailure<RadioBrowserNetworkException> { api.get(STATIONS, maxResponseBytes = 1024) }.kind)
            assertTrue(fixture.calls.single().request().url.host == MIRROR_A)
            assertEquals(0, second.requestCount)
        }
    }

    @Test
    fun preservesValidEmptyPagesAndRejectsDecoderAndMappingFailuresWithoutRetry() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val first = fixture.server(MIRROR_A)
            val second = fixture.server(MIRROR_B)
            val repository = fixture.repository(fixture.api(MIRROR_A, MIRROR_B))
            repeat(2) { first.enqueueJson() }
            assertTrue(repository.getPopularStations().isEmpty())
            assertTrue(repository.getCountries().isEmpty())

            val malformed = listOf(
                byteArrayOf(0xc0.toByte(), 0xaf.toByte()) to RadioBrowserDecodingException.Kind.INVALID_UTF8,
                """[{"unknown":{"name":"\q"}}]""".encodeToByteArray() to RadioBrowserDecodingException.Kind.INVALID_JSON,
                ("[".repeat(33) + "]".repeat(33)).encodeToByteArray() to RadioBrowserDecodingException.Kind.INVALID_JSON,
                "[null]".encodeToByteArray() to RadioBrowserDecodingException.Kind.INVALID_RECORDS,
            )
            for ((bytes, kind) in malformed) {
                first.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).build())
                assertEquals(kind, catalogFailure<RadioBrowserDecodingException> { repository.getPopularStations() }.kind)
            }
            first.enqueueJson("""[{"name":"missing required fields"}]""")
            catalogFailure<RadioBrowserMappingException> { repository.getPopularStations() }
            assertEquals(7, first.requestCount)
            assertEquals(0, second.requestCount)
        }
    }

    @Test
    fun enforcesDecodedGzipBoundsAndClosesEveryCall() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val first = fixture.server(MIRROR_A)
            val second = fixture.server(MIRROR_B)
            val api = fixture.api(MIRROR_A, MIRROR_B)
            val countryCap = RadioBrowserApiClient.COUNTRY_RESPONSE_LIMIT
            val stationCap = RadioBrowserApiClient.STATION_RESPONSE_LIMIT
            for ((path, cap) in listOf(COUNTRIES to countryCap, STATIONS to stationCap)) {
                for (size in listOf(cap - 1, cap, cap + 1)) {
                    first.enqueue(gzipJson("[]" + " ".repeat(size - 2)))
                    if (size <= cap) {
                        assertEquals(size, api.get(path, maxResponseBytes = cap).size)
                    } else {
                        assertEquals(Kind.RESPONSE_TOO_LARGE,
                            catalogFailure<RadioBrowserNetworkException> { api.get(path, maxResponseBytes = cap) }.kind)
                    }
                    assertNotNull(fixture.endedCalls.poll(5, TimeUnit.SECONDS))
                    assertEquals("gzip", first.recorded().headers["Accept-Encoding"])
                }
            }
            assertEquals(6, first.requestCount)
            assertEquals(0, second.requestCount)
        }
    }

    @Test
    fun cancelsAfterBodyStartsWithoutStoppingAnIndependentRequest() = runBlocking {
        CatalogSocketFixture(protocols = listOf(Protocol.HTTP_2, Protocol.HTTP_1_1)).use { fixture ->
            val server = fixture.server(MIRROR_A)
            val repository = fixture.repository(fixture.api(MIRROR_A))
            server.enqueue(MockResponse.Builder().body("[" + " ".repeat(24_000) + "]")
                .onResponseBody(SocketEffect.Stall).build())
            val pending = async { repository.searchStations("slow") }
            val first = withContext(Dispatchers.IO) { server.recorded() }
            assertEquals("slow", first.url.queryParameter("name"))
            val active = withContext(Dispatchers.IO) { fixture.responseHeaders.poll(5, TimeUnit.SECONDS) }
            assertNotNull(active)
            server.enqueueJson()
            assertTrue(repository.getCountries().isEmpty())
            val second = server.recorded()
            assertEquals(first.connectionIndex, second.connectionIndex)
            assertEquals(Protocol.HTTP_2, fixture.acquisitions.first().connection.protocol())
            pending.cancel()
            catalogFailure<CancellationException> { pending.await() }
            assertTrue(checkNotNull(active).isCanceled())
            val released = withContext(Dispatchers.IO) {
                List(2) { fixture.releasedCalls.poll(5, TimeUnit.SECONDS) }
            }
            assertTrue(active in released)
            assertEquals(2, server.requestCount)
            assertFalse(fixture.calls.last().isCanceled())
        }
    }

    @Test
    fun propagatesTerminalHttpStatusWithNoCookiesOrSecondaryRequest() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            val fallback = fixture.server(MIRROR_B)
            server.enqueue(MockResponse.Builder().code(429).addHeader("Retry-After", "3").build())
            val failure = catalogFailure<RadioBrowserNetworkException> {
                fixture.repository(fixture.api(MIRROR_A, MIRROR_B)).getCountries()
            }
            assertEquals(Kind.RATE_LIMITED, failure.kind)
            assertEquals(429, failure.statusCode)
            assertEquals(3L, failure.retryAfter?.inWholeSeconds)
            assertEquals(1, server.requestCount)
            assertEquals(0, fallback.requestCount)
        }
    }

    private companion object {
        const val FIRST = "550e8400-e29b-41d4-a716-446655440000"
        const val SECOND = "12345678-9abc-def0-1234-56789abcdef0"
        const val STATION_PAGE = """[null,{"stationuuid":"550e8400-e29b-41d4-a716-446655440000","name":""},
          {"stationuuid":"12345678-9abc-def0-1234-56789abcdef0","name":"Earlier","url":"https://station.invalid/live"},
          {"stationuuid":"550e8400-e29b-41d4-a716-446655440000","name":"Łódź 🎵",
           "url":"https://station.invalid/live?a=%2F","url_resolved":"ftp://station.invalid/a",
           "favicon":"file:///bad","bitrate":-1,"tags":" Rock, rock, 日本語 "},
          {"stationuuid":"550E8400-E29B-41D4-A716-446655440000","name":"Duplicate","url":"https://station.invalid/a"},
          {"name":"one","name":"two"}]"""
    }
}
