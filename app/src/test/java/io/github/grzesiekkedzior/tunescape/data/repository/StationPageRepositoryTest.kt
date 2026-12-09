package io.github.grzesiekkedzior.tunescape.data.repository

import io.github.grzesiekkedzior.tunescape.data.remote.CatalogSocketFixture
import io.github.grzesiekkedzior.tunescape.data.remote.MIRROR_A
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.remote.enqueueJson
import io.github.grzesiekkedzior.tunescape.data.remote.recorded
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import org.junit.Assert.*
import org.junit.Test

class StationPageRepositoryTest {
    @Test
    fun usesRawCountsForContinuationAndShortOrEmptyWindowsForEnd() = runBlocking {
        val source = CatalogTransport { request ->
            when (request.query["offset"]) {
                "0" -> """[null,{"name":"unusable"},
                    {"name":"one","name":"two"},
                    ${stationJson(FIRST_STATION, "First")},
                    ${stationJson(FIRST_STATION, "Duplicate")}]"""
                "5" -> "[${stationJson(SECOND_STATION)}]"
                else -> "[]"
            }.encodeToByteArray()
        }
        val first = source.repository.getStationPage(StationQuery.Popular, limit = 5)
        assertEquals(5, first.rawRecordCount)
        assertEquals(3, first.rejectedRecordCount)
        assertEquals(1, first.duplicateRecordCount)
        assertEquals(listOf("First"), first.stations.map { it.name })
        assertEquals(5, first.nextOffset)
        assertFalse(first.endReached)
        val last = source.repository.getStationPage(StationQuery.Popular, limit = 5, offset = 5)
        assertEquals(1, last.rawRecordCount)
        assertTrue(last.endReached)
        assertNull(last.nextOffset)
        val empty = source.repository.getStationPage(StationQuery.Popular, limit = 5, offset = 10)
        assertEquals(0, empty.rawRecordCount)
        assertTrue(empty.endReached)
    }

    @Test
    fun fullyRejectedWindowKeepsItsOffsetAndMalformedOrOversizedResponsesFail() = runBlocking {
        val rejected = CatalogTransport { """[null,{"name":"No UUID"}]""".encodeToByteArray() }
        val page = rejected.repository.getStationPage(StationQuery.Popular, limit = 2, offset = 100)
        assertTrue(page.stations.isEmpty())
        assertEquals(2, page.rejectedRecordCount)
        assertEquals(102, page.nextOffset)
        assertFalse(page.endReached)
        val failed = CatalogTransport { """[null,{"unknown":"\q"}]""".encodeToByteArray() }
        assertEquals(RadioBrowserDecodingException.Kind.INVALID_JSON,
            repositoryFailure<RadioBrowserDecodingException> {
                failed.repository.getStationPage(StationQuery.Popular, limit = 2)
            }.kind)
        assertEquals(RadioBrowserDecodingException.Kind.INVALID_SIZE,
            repositoryFailure<RadioBrowserDecodingException> {
                rejected.repository.getStationPage(StationQuery.Popular, limit = 1)
            }.kind)
    }

    @Test
    fun rejectsInvalidArgumentsAndWindowCountsWithoutOffsetOverflow() = runBlocking {
        val source = CatalogTransport { error("Validation must precede I/O") }
        for ((limit, offset) in listOf(0 to 0, -1 to 0, 50 to -1)) {
            repositoryFailure<IllegalArgumentException> { source.repository.getStationPage(StationQuery.ByName(" "), limit, offset) }
        }
        assertTrue(source.requests.isEmpty())
        val lastAddress = StationPage(emptyList(), Int.MAX_VALUE - 1, 1, 1, 1, 0)
        assertEquals(Int.MAX_VALUE, lastAddress.nextOffset)
        val overflow = lastAddress.copy(requestedOffset = Int.MAX_VALUE)
        assertNull(overflow.nextOffset)
        assertFalse(overflow.endReached)
        assertThrows(IllegalArgumentException::class.java) { overflow.copy(duplicateRecordCount = 1) }
        assertThrows(IllegalArgumentException::class.java) { overflow.copy(rawRecordCount = 2) }
        Unit
    }

    @Test
    fun usesFixedHttpsEndpointAndPreservesAllQueryParametersOnContinuation() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            val repository = fixture.repository(fixture.api(MIRROR_A))
            val cases = listOf(
                StationQuery.Popular to mapOf("order" to "clickcount", "reverse" to "true"),
                StationQuery.ByName(" 東京 & + ") to mapOf("name" to "東京 & +", "nameExact" to "false"),
                StationQuery.ByCountry(Country("PL", "Poland")) to mapOf("countrycode" to "PL"),
                StationQuery.ByTag("Łódź & +") to mapOf("tag" to "Łódź & +", "tagExact" to "true"),
            )
            for ((query, parameters) in cases) {
                server.enqueueJson()
                assertTrue(repository.getStationPage(query, limit = 50, offset = 100).endReached)
                val url = server.recorded().url
                assertTrue(url.isHttps)
                assertEquals(STATIONS_PATH, url.encodedPath)
                assertEquals("50", url.queryParameter("limit"))
                assertEquals("100", url.queryParameter("offset"))
                assertEquals("true", url.queryParameter("hidebroken"))
                for ((name, value) in parameters) assertEquals(value, url.queryParameter(name))
                if (query != StationQuery.Popular) {
                    assertEquals("name", url.queryParameter("order"))
                    assertEquals("false", url.queryParameter("reverse"))
                }
            }
            server.enqueue(MockResponse.Builder().code(404).build())
            val failure = repositoryFailure<RadioBrowserNetworkException> {
                repository.getStationPage(StationQuery.Popular, offset = 50)
            }
            assertEquals(RadioBrowserNetworkException.Kind.HTTP, failure.kind)
        }
    }

    @Test
    fun propagatesTimeoutAndCallerCancellationForAnAppend() = runBlocking {
        val timeout = RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.TIMEOUT)
        val failed = CatalogTransport { throw timeout }
        assertSame(timeout, repositoryFailure<RadioBrowserNetworkException> {
            failed.repository.getStationPage(StationQuery.Popular, offset = 50)
        })
        withTimeout(5_000) {
            val entered = CompletableDeferred<Unit>()
            val cancelled = CatalogTransport { entered.complete(Unit); awaitCancellation() }
            val pending = async { cancelled.repository.getStationPage(StationQuery.Popular, offset = 100) }
            entered.await()
            pending.cancel()
            repositoryFailure<CancellationException> { pending.await() }
            assertEquals("100", cancelled.requests.single().query["offset"])
        }
    }
}
