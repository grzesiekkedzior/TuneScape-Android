package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.model.Country
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okhttp3.Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSocketConcurrentRepositoryTest {
    @Test
    fun overlapsPopularAndCountryCatalogWithoutSerializingOrPollutingResults() = runBlocking {
        CatalogSocketFixture(protocols = listOf(Protocol.HTTP_2, Protocol.HTTP_1_1)).use { fixture ->
            val server = fixture.server(MIRROR_A)
            val repository = fixture.repository(fixture.api(MIRROR_A))
            server.enqueue(MockResponse.Builder().body("[" + " ".repeat(24_000) + "]")
                .onResponseBody(SocketEffect.Stall).build())
            val popular = async { repository.getPopularStations() }
            val waiting = withContext(Dispatchers.IO) { server.recorded() }
            assertEquals("clickcount", waiting.url.queryParameter("order"))
            checkNotNull(withContext(Dispatchers.IO) { fixture.responseHeaders.poll(5, TimeUnit.SECONDS) })

            server.enqueueJson("""[{"name":"DE"}]""")
            assertEquals(Country("DE", "Germany"), repository.getCountries().single())
            val fast = server.recorded()
            assertEquals(COUNTRIES, fast.url.encodedPath)
            assertEquals(waiting.connectionIndex, fast.connectionIndex)
            assertTrue(popular.isActive)
            popular.cancel()
            catalogFailure<CancellationException> { popular.await() }
            assertEquals(2, fixture.calls.size)
        }
    }

    @Test
    fun overlappingSearchAndCountryStationsHaveIndependentQueriesAndResults() = runBlocking {
        CatalogSocketFixture(protocols = listOf(Protocol.HTTP_2, Protocol.HTTP_1_1)).use { fixture ->
            val server = fixture.server(MIRROR_A)
            val repository = fixture.repository(fixture.api(MIRROR_A))
            server.enqueue(MockResponse.Builder().body(station("Radio from DE"))
                .bodyDelay(450, TimeUnit.MILLISECONDS).build())
            val country = async { repository.getStationsByCountry(Country("DE", "Germany")) }
            val waiting = withContext(Dispatchers.IO) { server.recorded() }
            assertEquals("DE", waiting.url.queryParameter("countrycode"))

            server.enqueueJson(station("Japanese radio"))
            assertEquals("Japanese radio", repository.searchStations(" 東京 ").single().name)
            val fast = server.recorded()
            assertEquals("東京", fast.url.queryParameter("name"))
            assertEquals(waiting.connectionIndex, fast.connectionIndex)
            assertEquals("Radio from DE", country.await().single().name)
            assertEquals(2, fixture.calls.size)
        }
    }

    private fun station(name: String): String =
        """[{"stationuuid":"550e8400-e29b-41d4-a716-446655440000","name":"$name","url":"https://station.invalid/live"}]"""
}
