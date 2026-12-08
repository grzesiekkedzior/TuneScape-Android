package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserMappingException
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.model.TAG_DIRECTORY_LIMIT
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BrowseRepositoryTest {
    @Test
    fun aggregatesKeepFirstValidIdentityAndRetainOnlyKnownCounts() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            val repository = fixture.repository(fixture.api(MIRROR_A))
            server.enqueueJson("""[
                {"name":" pl ","stationcount":73},{"name":"PL","stationcount":42},
                {"name":"XK","stationcount":3},{"name":"AU","stationcount":0},
                {"name":"DE","stationcount":-1},{"name":"XX"},{}
            ]""")
            assertEquals(
                listOf(Country("PL", "Poland", 73), Country("AU", "Australia", 0), Country("DE", "Germany")),
                repository.getCountries(),
            )
            val directory = server.recorded().url
            assertEquals("/json/countrycodes", directory.encodedPath)
            assertEquals("true", directory.queryParameter("hidebroken"))

            server.enqueueJson("""[
                {"name":"  Électro 東京 & FM  ","stationcount":19},
                {"name":"électro 東京 & fm","stationcount":75},
                {"name":"other","stationcount":-1},{"name":"broken,token"},{"name":""},
                {"name":"repeat","name":"duplicate"},{"name":"control\u0000"}
            ]""")
            assertEquals(listOf(StationTag("Électro 東京 & FM", 19), StationTag("other")), repository.getTags())
            val tags = server.recorded().url
            assertEquals("/json/tags", tags.encodedPath)
            assertEquals(TAG_DIRECTORY_LIMIT.toString(), tags.queryParameter("limit"))
            assertEquals("stationcount", tags.queryParameter("order"))
            assertEquals("true", tags.queryParameter("reverse"))
            assertEquals("0", tags.queryParameter("offset"))
        }
    }

    @Test
    fun exactTagAndCountryUseTheFixedStationEndpointAndSeparateQueryValues() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            val repository = fixture.repository(fixture.api(MIRROR_A))
            server.enqueueJson()
            val tag = "Électro / 東京 & FM +?#%"
            assertTrue(repository.getStationsByTag(" $tag ", 12, 4).isEmpty())
            val exact = server.recorded().url
            assertEquals(STATIONS, exact.encodedPath)
            assertTrue(exact.isHttps)
            assertEquals(tag, exact.queryParameter("tag"))
            assertEquals("true", exact.queryParameter("tagExact"))
            assertNull(exact.queryParameter("tagList"))
            assertEquals("12", exact.queryParameter("limit"))
            assertEquals("4", exact.queryParameter("offset"))
            assertEquals("true", exact.queryParameter("hidebroken"))

            server.enqueueJson()
            assertTrue(repository.getStationsByCountry(Country("PL", "Localized display")).isEmpty())
            val country = server.recorded().url
            assertEquals(STATIONS, country.encodedPath)
            assertEquals("PL", country.queryParameter("countrycode"))
            assertNull(country.queryParameter("tag"))
            assertEquals("50", country.queryParameter("limit"))
            assertEquals("0", country.queryParameter("offset"))

            assertTrue(runCatching { repository.getStationsByTag("pop,rock") }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching { repository.getStationsByTag("rock", 0) }.exceptionOrNull() is IllegalArgumentException)
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun rejectsOversizedMalformedAndEntirelyInvalidTagDirectoriesSeparatelyFromEmpty() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            val repository = fixture.repository(fixture.api(MIRROR_A))
            server.enqueueJson()
            assertTrue(repository.getTags().isEmpty())
            server.enqueueJson("""[{"name":" "},{"name":"bad,tag"}]""")
            assertTrue(runCatching { repository.getTags() }.exceptionOrNull() is RadioBrowserMappingException)
            server.enqueueJson("""[{"name":"rock",]""")
            val invalid = runCatching { repository.getTags() }.exceptionOrNull() as RadioBrowserDecodingException
            assertEquals(RadioBrowserDecodingException.Kind.INVALID_JSON, invalid.kind)
            server.enqueueJson((0..TAG_DIRECTORY_LIMIT).joinToString(",", "[", "]") { """{"name":"tag-$it"}""" })
            val oversized = runCatching { repository.getTags() }.exceptionOrNull() as RadioBrowserDecodingException
            assertEquals(RadioBrowserDecodingException.Kind.INVALID_SIZE, oversized.kind)
        }
    }
}
