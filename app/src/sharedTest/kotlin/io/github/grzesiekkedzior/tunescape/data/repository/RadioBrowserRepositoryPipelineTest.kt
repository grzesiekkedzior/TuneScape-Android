package io.github.grzesiekkedzior.tunescape.data.repository

import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserMappingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException.Kind
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserRemoteDataSource
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same synthetic byte-to-domain cases run on the JVM and on Android. */
class RadioBrowserRepositoryPipelineTest {
    @Test
    fun mapsCompleteUnicodeStationAndRetainsNormalizedTags() = runBlocking {
        val body = """[{"stationuuid":" 550E8400-E29B-41D4-A716-446655440000 ","name":" Łódź – 東京 🎵 ",
            "url":"http://station.invalid/live","url_resolved":"https://station.invalid/preferred?token=A%2Fb",
            "favicon":"https://station.invalid/icon.png","countrycode":" pl ","country":"untrusted label",
            "tags":" Indie, INDIE, Árabe, 日本語, Jazz ","codec":" aac ","bitrate":192}]"""
        val transport = CatalogTransport { body.encodeToByteArray() }
        val model = transport.repository.getPopularStations().single()
        assertEquals(
            RadioStation(
                id = FIRST_STATION,
                name = "Łódź – 東京 🎵",
                streamUrl = "https://station.invalid/preferred?token=A%2Fb",
                country = Country("PL", "Poland"),
                faviconUrl = "https://station.invalid/icon.png",
                tags = listOf("indie", "árabe", "日本語", "jazz"),
                codec = "AAC",
                bitrate = 192,
            ),
            model,
        )
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun combinesDecoderAndMapperRejectionsWithoutBackfillingOrChangingOrder() = runBlocking {
        val transport = CatalogTransport {
            """[false,{"stationuuid":"$FIRST_STATION","name":""},
                {"stationuuid":"$SECOND_STATION","name":"Earlier","url":"https://station.invalid/b"},
                {"stationuuid":"$FIRST_STATION","name":"Later","url":"http://station.invalid/a",
                 "url_resolved":"ftp://station.invalid/bad","favicon":"file:///bad","countrycode":"ZZ",
                 "bitrate":-1,"codec":"\u0000","tags":" news, NEWS, \u0000broken, Indie "},
                {"stationuuid":"550E8400-E29B-41D4-A716-446655440000","name":"Duplicate","url":"https://station.invalid/c"},
                {"stationuuid":"$THIRD_STATION","name":"Ambiguous","n\u0061me":"Duplicate key",
                 "url":"https://station.invalid/rejected"}]""".encodeToByteArray()
        }
        val records = transport.repository.getPopularStations(limit = 6, offset = 12)
        assertEquals(listOf(SECOND_STATION, FIRST_STATION), records.map { it.id })
        assertEquals(listOf("Earlier", "Later"), records.map { it.name })
        val fallback = records.last()
        assertEquals("http://station.invalid/a", fallback.streamUrl)
        assertEquals(listOf("news", "indie"), fallback.tags)
        assertNull(fallback.country)
        assertNull(fallback.faviconUrl)
        assertNull(fallback.bitrate)
        assertNull(fallback.codec)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun mapsCountryCatalogInSourceOrderIgnoringCounts() = runBlocking {
        val transport = CatalogTransport {
            """[{"name":" de ","stationcount":"ignored"},{"name":"ZZ","stationcount":100},
                {"name":"PL","stationcount":-1},{"name":"DE","stationcount":2},
                {"name":"US"},{"name":"XK"}]""".encodeToByteArray()
        }
        val countries = transport.repository.getCountries()
        assertEquals(listOf("DE", "PL", "US"), countries.map { it.code })
        assertEquals(Country("DE", "Germany"), countries[0])
        assertEquals(Country("PL", "Poland"), countries[1])
        assertTrue(countries[2].name.startsWith("United States"))
        assertEquals(COUNTRIES_PATH, transport.requests.single().endpoint)
    }

    @Test
    fun preservesGenuinelyEmptyResultsForBothEndpoints() = runBlocking {
        val transport = CatalogTransport { "[]".encodeToByteArray() }
        assertTrue(transport.repository.getPopularStations().isEmpty())
        assertTrue(transport.repository.getCountries().isEmpty())
        assertEquals(listOf(STATIONS_PATH, COUNTRIES_PATH), transport.requests.map { it.endpoint })
    }

    @Test
    fun rejectsMalformedUnknownValuesEvenAfterAValidRecordAndDoesNotRetry() = runBlocking {
        val transport = CatalogTransport {
            val record = stationJson()
            """[$record,{"unknown":{"broken":"\q"}}]""".encodeToByteArray()
        }
        val failure = repositoryFailure<RadioBrowserDecodingException> { transport.repository.searchStations(" Łódź ") }
        assertEquals(Kind.INVALID_JSON, failure.kind)
        assertNull(failure.cause)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun distinguishesRejectedDecodedAndMappedBatchesWithoutAdditionalRequests() = runBlocking {
        val decodedFailure = CatalogTransport { """[null,{"name":"one","name":"two"}]""".encodeToByteArray() }
        val error = repositoryFailure<RadioBrowserDecodingException> { decodedFailure.repository.getPopularStations() }
        assertEquals(Kind.INVALID_RECORDS, error.kind)
        assertEquals(1, decodedFailure.requests.size)

        val invalidStations = CatalogTransport { """[{"name":"Missing UUID"}]""".encodeToByteArray() }
        val invalidCountries = CatalogTransport { """[{"name":"ZZ"}]""".encodeToByteArray() }
        val stationError = repositoryFailure<RadioBrowserMappingException> { invalidStations.repository.getPopularStations() }
        val countryError = repositoryFailure<RadioBrowserMappingException> { invalidCountries.repository.getCountries() }
        for (failure in listOf(stationError, countryError)) {
            assertEquals("The Radio Browser response contains no usable catalog records.", failure.message)
            assertNull(failure.cause)
        }
        assertEquals(1, invalidStations.requests.size)
        assertEquals(1, invalidCountries.requests.size)
    }

    @Test
    fun cancelsASuspendedRequestWithoutPublishingAResultOrRetrying() = runBlocking {
        withTimeout(5_000) {
            val entered = CompletableDeferred<Unit>()
            val transport = CatalogTransport {
                entered.complete(Unit)
                awaitCancellation()
            }
            val request = async { transport.repository.getPopularStations() }
            entered.await()
            request.cancel()
            repositoryFailure<CancellationException> { request.await() }
            assertTrue(request.isCancelled)
            assertEquals(1, transport.requests.size)
        }
    }
}

internal const val STATIONS_PATH = "/json/stations/search"
internal const val COUNTRIES_PATH = "/json/countrycodes"
internal const val FIRST_STATION = "550e8400-e29b-41d4-a716-446655440000"
internal const val SECOND_STATION = "12345678-9abc-def0-1234-56789abcdef0"
internal const val THIRD_STATION = "01234567-89ab-cdef-0123-456789abcdef"

internal fun stationJson(id: String = FIRST_STATION, name: String = "Station"): String =
    """{"stationuuid":"$id","name":"$name","url":"https://station.invalid/live","tags":" Rock, rock "}"""

internal fun stationPayload(id: String = FIRST_STATION, name: String = "Station"): ByteArray =
    ("[" + stationJson(id, name) + "]").encodeToByteArray()

internal data class CatalogRequest(val endpoint: String, val query: Map<String, String>, val maxResponseBytes: Int)

internal class CatalogTransport(respond: suspend (CatalogRequest) -> ByteArray) {
    val requests = mutableListOf<CatalogRequest>()

    val repository: StationRepository = RadioBrowserStationRepository(
        RadioBrowserRemoteDataSource(get = { endpoint, query, maxResponseBytes ->
            check(query.size == query.toMap().size) { "A catalog query parameter was repeated." }
            val request = CatalogRequest(endpoint, query.toMap(), maxResponseBytes)
            requests.add(request)
            respond(request)
        }),
    )
}

internal suspend inline fun <reified T : Exception> repositoryFailure(call: () -> Any): T {
    try {
        call()
    } catch (failure: Exception) {
        if (failure !is T) throw failure
        return failure
    }
    throw AssertionError("Expected repository operation to fail with " + T::class.java.simpleName)
}
