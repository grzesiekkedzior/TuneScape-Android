package io.github.grzesiekkedzior.tunescape.data.mapper

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserJsonDecoder
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserCountryDto
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserMapperTest {
    @Test
    fun mapsMinimalStationAndAcceptsCanonicalUuidWithoutVersionRestriction() = runBlocking {
        val minimal = stationFixture()
        assertEquals(RadioStation(STATION_ID, "Station", "http://station.invalid:8000/live"),
            RadioBrowserStationMapper.map(decoded(listOf(minimal))).records.single())
        val arbitraryVersion = "ffffffff-ffff-ffff-ffff-ffffffffffff"
        val alternate = minimal.copy(stationUuid = arbitraryVersion)
        assertEquals(arbitraryVersion, RadioBrowserStationMapper.map(decoded(listOf(alternate))).records.single().id)
    }

    @Test
    fun rejectsMissingNilAbbreviatedAndMalformedUuids() = runBlocking {
        val invalidIds = listOf(null, "", "   ", "00000000-0000-0000-0000-000000000000", "1-1-1-1-1",
            "550e8400_e29b-41d4-a716-446655440000", "550e8400-e29b-41d4-g716-446655440000",
            "{550e8400-e29b-41d4-a716-446655440000}")
        for (id in invalidIds) {
            assertMappingFailure { RadioBrowserStationMapper.map(decoded(listOf(stationFixture().copy(stationUuid = id)))) }
        }
    }

    @Test
    fun rejectsBlankOrControlledNamesAndStationsWithoutUsableUrls() = runBlocking {
        val valid = stationFixture()
        val invalid = listOf(
            valid.copy(name = null), valid.copy(name = " \u2002 "), valid.copy(name = "News\nNow"),
            valid.copy(name = " \tNews "), valid.copy(name = "Music\u007f"),
            valid.copy(url = null, urlResolved = null),
            valid.copy(url = "/relative", urlResolved = "ftp://station.invalid/stream"),
        )
        for (station in invalid) assertMappingFailure { RadioBrowserStationMapper.map(decoded(listOf(station))) }
    }

    @Test
    fun dropsMalformedOptionalMetadataWithoutDiscardingTheStation() = runBlocking {
        val valid = stationFixture()
        val variants = listOf(
            valid.copy(favicon = "data:image/svg+xml,test", codec = null, tags = null, bitrate = null),
            valid.copy(favicon = "https://user@station.invalid/icon", codec = " ", tags = "", bitrate = 0),
            valid.copy(favicon = "https://bad_host.invalid/icon", codec = "mp\u00803", tags = ",,\nbad,", bitrate = -1),
        )
        for (station in variants) {
            val batch = RadioBrowserStationMapper.map(decoded(listOf(station)))
            val record = batch.records.single()
            assertNull(record.faviconUrl)
            assertNull(record.codec)
            assertNull(record.bitrate)
            assertTrue(record.tags.isEmpty())
            assertEquals(0, batch.semanticallyRejectedCount)
        }
    }

    @Test
    fun preservesCodecIdentifiersAndAnyPositiveIntBitrate() = runBlocking {
        val valid = stationFixture()
        val cases = listOf(" aac " to "AAC", "ogg" to "OGG", "x-new_v2" to "X-NEW_V2")
        for ((inputCodec, expected) in cases) {
            val batch = RadioBrowserStationMapper.map(decoded(listOf(valid.copy(codec = inputCodec, bitrate = Int.MAX_VALUE))))
            assertEquals(expected, batch.records.single().codec)
            assertEquals(Int.MAX_VALUE, batch.records.single().bitrate)
        }
    }

    @Test
    fun deduplicatesValidStationsByUuidWithoutReorderingOrMerging() = runBlocking {
        val one = stationFixture()
        val two = one.copy(stationUuid = "12345678-9abc-def0-1234-56789abcdef0")
        val duplicate = one.copy(stationUuid = " 550E8400-E29B-41D4-A716-446655440000 ", name = "duplicate", bitrate = 96)
        val input = decoded(listOf(one.copy(name = null), one, duplicate, two), structural = 2, duplicateFields = 1)
        val mapped = RadioBrowserStationMapper.map(input)
        assertEquals(listOf(one.stationUuid, two.stationUuid), mapped.records.map { it.id })
        assertEquals(listOf(one.name, one.name), mapped.records.map { it.name })
        assertEquals(listOf(one.url, one.url), mapped.records.map { it.streamUrl })
        assertNull(mapped.records.first().bitrate)
        assertCounts(mapped, original = 7, structural = 2, duplicateFields = 1, semantic = 1, duplicates = 1)
    }

    @Test
    fun deduplicatesOnlyValidCountriesByCodeAndIgnoresStationCount() = runBlocking {
        val countries = listOf(
            RadioBrowserCountryDto("xx", 100), RadioBrowserCountryDto(" de ", -1), RadioBrowserCountryDto("PL", null),
            RadioBrowserCountryDto("DE", 800), RadioBrowserCountryDto(null, 7), RadioBrowserCountryDto(" us ", 0),
        )
        val mapped = RadioBrowserCountryMapper.map(decoded(countries, structural = 1, duplicateFields = 2))
        assertEquals(listOf("DE", "PL", "US"), mapped.records.map { it.code })
        assertCounts(mapped, original = 9, structural = 1, duplicateFields = 2, semantic = 2, duplicates = 1)
    }

    @Test
    fun retainsDecoderCountsAndMapsValidDtosFromTheProductionDecoder() = runBlocking {
        val decoder = RadioBrowserJsonDecoder()
        val stationJson = """[3,{"name":0,"name":1},{"stationuuid":"$STATION_ID","name":"Station",
            "url":"http://station.invalid/live","bitrate":"128"},{"stationuuid":"$STATION_ID","name":""}]"""
        val stations = RadioBrowserStationMapper.map(decoder.decodeStations(stationJson.encodeToByteArray()))
        assertCounts(stations, original = 4, structural = 1, duplicateFields = 1, semantic = 1, duplicates = 0)
        assertNull(stations.records.single().bitrate)
        val countriesJson = """[{"name":"PL","stationcount":"not a number"},{"name":"pl","stationcount":7}]"""
        val countries = RadioBrowserCountryMapper.map(decoder.decodeCountries(countriesJson.encodeToByteArray()))
        assertEquals(Country("PL", "Poland"), countries.records.single())
        assertCounts(countries, original = 2, structural = 0, duplicateFields = 0, semantic = 0, duplicates = 1)
    }

    @Test
    fun keepsEmptyResponsesAndReportsSanitizedAllInvalidFailures() = runBlocking {
        assertEquals(MappedBatch<RadioStation>(emptyList(), 0, 0, 0, 0, 0), RadioBrowserStationMapper.map(decoded(emptyList())))
        assertEquals(MappedBatch<Country>(emptyList(), 0, 0, 0, 0, 0), RadioBrowserCountryMapper.map(decoded(emptyList())))
        val invalid = stationFixture().copy(name = "sensitive-title", url = "file:///secret?query=private")
        val stationFailure = assertMappingFailure { RadioBrowserStationMapper.map(decoded(listOf(invalid), structural = 1)) }
        val countryFailure = assertMappingFailure {
            RadioBrowserCountryMapper.map(decoded(listOf(RadioBrowserCountryDto("private-code", 1))))
        }
        for (failure in listOf(stationFailure, countryFailure)) {
            assertEquals("The Radio Browser response contains no usable catalog records.", failure.message)
            assertNull(failure.cause)
            assertTrue(failure.suppressed.isEmpty())
        }
    }

    @Test
    fun mapsSingleTagAndLargeInputWithinStationResponseBounds() = runBlocking {
        val station = stationFixture()
        val single = RadioBrowserStationMapper.map(decoded(listOf(station.copy(tags = " Jazz ")))).records.single()
        assertEquals(listOf("jazz"), single.tags)
        val text = "  rock , ".repeat(120_000) + "live shows"
        val large = RadioBrowserStationMapper.map(decoded(listOf(station.copy(tags = text)))).records.single()
        assertEquals(listOf("rock", "live shows"), large.tags)
    }

    private fun assertCounts(batch: MappedBatch<*>, original: Int, structural: Int, duplicateFields: Int, semantic: Int, duplicates: Int) {
        assertEquals(original, batch.originalCount)
        assertEquals(structural, batch.structurallyRejectedCount)
        assertEquals(duplicateFields, batch.duplicateFieldRejectedCount)
        assertEquals(semantic, batch.semanticallyRejectedCount)
        assertEquals(duplicates, batch.duplicateRecordCount)
        assertEquals(original, batch.records.size + structural + duplicateFields + semantic + duplicates)
    }

    private suspend fun assertMappingFailure(block: suspend () -> Any): RadioBrowserMappingException {
        try {
            block()
        } catch (failure: RadioBrowserMappingException) {
            return failure
        }
        throw AssertionError("Expected the catalog mapping to fail.")
    }
}
