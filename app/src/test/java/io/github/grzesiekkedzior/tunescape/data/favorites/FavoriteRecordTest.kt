package io.github.grzesiekkedzior.tunescape.data.favorites

import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import org.junit.Assert.*
import org.junit.Test

class FavoriteRecordTest {
    private val station = RadioStation("stable-id", "Żółć 東京", "https://radio.example.org/live?quality=128")

    @Test
    fun snapshotPreservesThePublicAddressAndOnlyBoundedStationFields() {
        val source = station.copy(
            country = Country("PL", "Poland", stationCount = 99),
            faviconUrl = "http://radio.example.org/logo.png",
            tags = listOf("classical", "classical", "東京", "x".repeat(49), "quote \" test"),
            codec = "MP3",
            bitrate = 128,
        )
        val record = requireNotNull(FavoriteRecord.normalize(source))
        assertEquals(station.streamUrl, record.station.streamUrl)
        assertEquals(Country("PL", "Poland"), record.station.country)
        assertNull(record.station.faviconUrl)
        assertEquals(listOf("classical", "東京", "quote \" test"), record.station.tags)
        assertEquals(record.station.tags, FavoriteRecord.decodeTags(record.tagsJson))
        assertTrue(record.payloadBytes > record.tagsJson.length)
    }

    @Test
    fun rejectsCredentialQueriesPrivateEndpointsAndUnusableRequiredFields() {
        for (url in listOf(
            "https://user:secret@radio.example.org/live",
            "https://radio.example.org/live?%61ccess_token=fixture",
            "http://192.168.1.2/live",
            "http://radio.example.org/" + "x".repeat(8192),
        )) assertNull(FavoriteRecord.normalize(station.copy(streamUrl = url)))
        assertNull(FavoriteRecord.normalize(station.copy(id = "x".repeat(257))))
        assertNull(FavoriteRecord.normalize(station.copy(name = "unsafe\uD800")))
        val optional = station.copy(faviconUrl = "https://radio.example.org/logo?signature=fixture")
        assertNull(requireNotNull(FavoriteRecord.normalize(optional)).station.faviconUrl)
    }

    @Test
    fun boundedTagReaderRejectsDuplicatesMalformedTypesAndTrailingData() {
        for (tags in listOf("[\"x\",\"x\"]", "[42]", "[\"x\"] {}", "['wrong']", "[\"x\\n\"]",
            List(13) { "\"$it\"" }.joinToString(",", "[", "]"),
        )) assertNull(FavoriteRecord.decodeTags(tags))
        assertEquals(emptyList<String>(), FavoriteRecord.decodeTags("[]"))
    }
}
