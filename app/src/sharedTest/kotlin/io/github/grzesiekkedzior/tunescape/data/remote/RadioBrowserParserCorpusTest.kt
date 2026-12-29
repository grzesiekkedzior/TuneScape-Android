package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient.Companion.COUNTRY_RESPONSE_LIMIT
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient.Companion.STATION_RESPONSE_LIMIT
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException.Kind
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserCountryDto
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserStationDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Production regressions adapted from StrictGsonCorpus, run on the JVM and on Android. */
class RadioBrowserParserCorpusTest {
    private val decoder = RadioBrowserJsonDecoder()

    @Test
    fun rejectsMalformedScalarsInKnownAndUnknownFields() = runBlocking<Unit> {
        val malformed = listOf(
            "garbage", "NaN", "Infinity", "-Infinity", "01", "+1", ".1", "1.",
            "-.1", "1e", "1e+", "1e-", "/*x*/1", "TRUE", "nullx",
        )
        for (field in listOf("name", "unknown")) {
            for (value in malformed) {
                rejects("[{\"$field\":$value}]")
            }
        }
    }

    @Test
    fun rejectsLiteralControlsInNamesAndValuesEvenWhenDiscarded() = runBlocking<Unit> {
        for (control in listOf('\n', '\r', '\u0000', '\t', '\u000c', '\u001f')) {
            rejects("[{\"name\":\"before#after\"}]".replace('#', control))
            rejects("[{\"unknown\":{\"before#after\":0}}]".replace('#', control))
            rejects("[{\"unknown\":{\"nested\":\"before#after\"}}]".replace('#', control))
        }
    }

    @Test
    fun rejectsMalformedDelimitersEscapesAndIncompleteDocuments() = runBlocking<Unit> {
        val malformed = listOf(
            "[/*x*/{}]", "[{name:1}]", "[{\"name\":'x'}]", "[{},]", "[{\"a\":1,}]",
            "[1 2]", "[{\"a\" 1}]", "[\"\\q\"]", "[\"\\u12x4\"]", "[\"abc", "[{\"a\":1", "[1",
            "[{\"unknown\":[1,+1]}]", "[[\"a\nb\"],{}]", "[NaN,{}]", " \r\n\t",
            "[{\"bitrate\":{\"bad\":\"a\nb\"},\"name\":\"later\"}]",
        )
        for (document in malformed) rejects(document)
    }

    @Test
    fun validatesTheCompleteDocumentAndDistinguishesRootAndSizeFailure() = runBlocking<Unit> {
        for (document in listOf("[] []", "[] xyz", "[{}]{}", "{} garbage", "{\"x\":NaN}", "[]\uFEFF")) {
            rejects(document)
        }
        for (document in listOf("{}", "\"root\"", "3", "true", "null")) {
            rejects(document, Kind.INVALID_ROOT)
        }
        rejects("", Kind.INVALID_SIZE)
        assertEquals(DecodedBatch<RadioBrowserStationDto>(emptyList(), 0, 0, 0), stations(" \n [] \t\r "))
        assertTrue(decoder.decodeCountries("[]".encodeToByteArray()).records.isEmpty())
    }

    @Test
    fun rejectsMalformedUtf8AndPreservesUnicodeAndBomPolicy() = runBlocking<Unit> {
        val malformed = listOf(
            intArrayOf(0xc2, 0x20), intArrayOf(0xc0, 0xaf), intArrayOf(0xe2, 0x82),
            intArrayOf(0xed, 0xa0, 0x80), intArrayOf(0xf4, 0x90, 0x80, 0x80), intArrayOf(0x80),
        )
        for ((index, combination) in malformed.withIndex()) {
            val suffix = if (index == 2) byteArrayOf() else "\"}]".encodeToByteArray()
            val document = "[{\"name\":\"".encodeToByteArray() + combination.map(Int::toByte).toByteArray() + suffix
            expectDecodingFailure(Kind.INVALID_UTF8) { decoder.decodeStations(document) }
        }
        val unicode = "\u0141\u00f3\u0064\u017a \u6771\u4eac \u0627\u0644\u0639\u0631\u0628\u064a\u0629 \ud83c\udfb5"
        val firstBom = "\uFEFF[{\"name\":\"$unicode\"}, {\"name\":\"\\uD83C\\uDFB5\"}, {\"name\":\"\uFEFF\"}]"
        assertEquals(listOf(unicode, "\ud83c\udfb5", "\uFEFF"), stations(firstBom).records.map { it.name })
        for (document in listOf("\uFEFF\uFEFF[]", " \uFEFF[]", "[\uFEFF{}]")) rejects(document)
        for (document in listOf(
            "[{\"name\":\"\\uD800\"}]", "[{\"unknown\":\"\\uDC00\"}]", "[{\"\\uD800\":1}]",
            "[{\"unknown\":{\"\\uDC00\":1}}]",
        )) {
            rejects(document)
        }
    }

    @Test
    fun acceptsValidUnknownValuesAndUnescapesKnownStrings() = runBlocking<Unit> {
        val json = """[{"unknown":[{"y":{},"z":[1,2]},null,[]],"string":"x","bool":true,"null":null,
            "number":[-17,0,-0,12.34,-0.5,1.0,1e2,1E+2,1e-2,1e307,2147483648],
            "name":"\r\n\t\b\f\u0000\"\\\/"}]"""
        assertEquals("\r\n\t\b\u000c\u0000\"\\/", stations(json).records.single().name)
    }

    @Test
    fun enforcesDepthIncludingRootOnKnownUnknownAndDiscardedValues() = runBlocking<Unit> {
        for (depth in listOf(31, 32, 33)) {
            val documents = listOf(
                """[{"unknown":""" + nested(depth - 2, shape = 0) + "}]",
                """[{"unknown":""" + nested(depth - 2, shape = 1) + "}]",
                """[{"unknown":""" + nested(depth - 2, shape = 2) + "}]",
                """[{"name":""" + nested(depth - 2, shape = 2) + "}]",
                "[" + nested(depth - 1, shape = 0) + ",{}]",
            )
            for (document in documents) {
                if (depth <= 32) assertEquals(1, stations(document).records.size) else rejects(document)
            }
        }
        rejects("[" + nested(29_999, shape = 2) + ",{}]")
    }

    @Test
    fun checksBothByteCapsAndValidatesLargeDiscardedStrings() = runBlocking<Unit> {
        for (isStation in listOf(true, false)) {
            val cap = if (isStation) STATION_RESPONSE_LIMIT else COUNTRY_RESPONSE_LIMIT
            suspend fun decode(bytes: ByteArray): DecodedBatch<*> =
                if (isStation) decoder.decodeStations(bytes) else decoder.decodeCountries(bytes)

            for (size in listOf(cap - 1, cap)) assertEquals(1, decode(largeString(size)).records.size)
            expectDecodingFailure(Kind.INVALID_SIZE) { decode(largeString(cap + 1)) }
            val malformed = largeString(cap).apply { this[cap - 10] = '\n'.code.toByte() }
            expectDecodingFailure(Kind.INVALID_JSON) { decode(malformed) }
        }
    }

    @Test
    fun exposesTheGsonNumericTokenBoundaryWithoutDoubleConversion() = runBlocking<Unit> {
        val longest = "1".repeat(1023)
        val accepted = stations("""[{"unknown":$longest,"bitrate":$longest,"name":"after"}]""")
        assertNull(accepted.records.single().bitrate)
        assertEquals("after", accepted.records.single().name)
        val tooLong = "1".repeat(1024)
        rejects("""[{"unknown":$tooLong}]""")
        rejects("""[{"bitrate":$tooLong}]""")
    }

    @Test
    fun mapsCompleteDtosAndPreservesIncompleteRecords() = runBlocking<Unit> {
        val station = """{"stationuuid":"not-normalized","name":" Local ","url":"http://example.invalid/a",
            "url_resolved":"https://example.invalid/b","favicon":"a path","country":"Polska",
            "countrycode":"pl","tags":"a, b","codec":"MP3","bitrate":-128}"""
        val allNull = RadioBrowserStationDto(null, null, null, null, null, null, null, null, null, null)
        val result = stations("[$station,{}, {\"name\":null,\"bitrate\":null}]")
        assertEquals(listOf(
            RadioBrowserStationDto(
                "not-normalized", " Local ", "http://example.invalid/a", "https://example.invalid/b",
                "a path", "Polska", "pl", "a, b", "MP3", -128,
            ),
            allNull,
            allNull,
        ), result.records)
        val countries = """[{"name":"pl","stationcount":7},{"name":"DE","stationcount":"2"},{}]"""
        assertEquals(
            listOf(RadioBrowserCountryDto("pl", 7), RadioBrowserCountryDto("DE", null), RadioBrowserCountryDto(null, null)),
            decoder.decodeCountries(countries.encodeToByteArray()).records,
        )
    }

    @Test
    fun rejectsCoercionsAndKeepsFieldAlignmentForBothDtoTypes() = runBlocking<Unit> {
        val cases = listOf(
            "\"123\"" to null, "true" to null, "false" to null, "{}" to null, "[]" to null,
            "null" to null, "1.5" to null, "1.0" to null, "1e2" to null,
            "2147483648" to null, "-2147483649" to null, "0" to 0, "-0" to 0, "-7" to -7,
            "-2147483648" to Int.MIN_VALUE, "2147483647" to Int.MAX_VALUE, "128" to 128,
        )
        for ((number, expected) in cases) {
            val station = stations("""[{"bitrate":$number,"stationuuid":123,"name":"123","url":false,
                "url_resolved":{},"country":[],"codec":"tail"}]""").records.single()
            assertEquals(number, expected, station.bitrate)
            assertEquals(listOf(null, "123", null, null, null, "tail"),
                listOf(station.stationUuid, station.name, station.url, station.urlResolved, station.country, station.codec))
            val country = """[{"stationcount":$number,"name":"DE"}]"""
            val record = decoder.decodeCountries(country.encodeToByteArray()).records.single()
            assertEquals(number, RadioBrowserCountryDto("DE", expected), record)
        }
        val wrongCountryName = """[{"name":false,"stationcount":3}]"""
        assertEquals(RadioBrowserCountryDto(null, 3),
            decoder.decodeCountries(wrongCountryName.encodeToByteArray()).records.single())
    }

    @Test
    fun rejectsEachDuplicateKnownFieldAndAcceptsUnknownRepeats() = runBlocking<Unit> {
        val fields = listOf("stationuuid", "name", "url", "url_resolved", "favicon",
            "country", "countrycode", "tags", "codec", "bitrate")
        for (field in fields) {
            val batch = stations("""[{"$field":0,"$field":1},{"name":"keep"}]""")
            assertEquals(field, 1, batch.duplicateFieldRejectedCount)
            assertEquals(field, "keep", batch.records.single().name)
        }
        val countryRepetitions = """[{"name":"PL","n\u0061me":"DE"},{"stationcount":0,"stationcount":1},{"name":"JP"}]"""
        val countries = decoder.decodeCountries(countryRepetitions.encodeToByteArray())
        assertEquals(2, countries.duplicateFieldRejectedCount)
        assertEquals(RadioBrowserCountryDto("JP", null), countries.records.single())
        val escaped = """[{"name":0,"n\u0061me":1},{"unknown":0,"unknown":1,"nested":{"name":0,"name":1}}]"""
        val stations = stations(escaped)
        assertEquals(1, stations.duplicateFieldRejectedCount)
        assertEquals(1, stations.records.size)
    }

    @Test
    fun validatesMalformedOccurrencesBeforeAndAfterRecordRejection() = runBlocking<Unit> {
        for (document in listOf(
            """[{"stationuuid":garbage,"stationuuid":"good"},{}]""",
            """[{"stationuuid":"good","stationuuid":garbage},{}]""",
            """[{"name":"a","name":"b","url":["\q"]},{}]""",
            "[{\"unknown\":\"a\nb\",\"unknown\":0}]",
            "[{\"name\":\"a\",\"name\":{\"bad\":\"x\ny\"}}]",
            """[{"name":"a","name":"b"},false]]""",
        )) rejects(document)
        expectDecodingFailure(Kind.INVALID_JSON) {
            decoder.decodeCountries("""[{"stationcount":0,"stationcount":{"bad":"\q"}},{}]""".encodeToByteArray())
        }
    }

    @Test
    fun preservesOrderAndUuidRepeatsWithConsistentBatchCounts() = runBlocking<Unit> {
        val mixed = """[null,{"stationuuid":"same","name":"one"},false,{"name":0,"name":1,"name":2},
            [],17,"text",{},{"stationuuid":"same","name":"two"}]"""
        val batch = stations(mixed)
        assertEquals(listOf("one", null, "two"), batch.records.map { it.name })
        assertEquals(listOf("same", null, "same"), batch.records.map { it.stationUuid })
        assertEquals(9, batch.originalCount)
        assertEquals(5, batch.structurallyRejectedCount)
        assertEquals(1, batch.duplicateFieldRejectedCount)
        assertEquals(batch.originalCount, batch.records.size + batch.structurallyRejectedCount + batch.duplicateFieldRejectedCount)
        rejects("[true,false,null]", Kind.INVALID_RECORDS)
        rejects("""[{"name":0,"name":1},[]]""", Kind.INVALID_RECORDS)
        expectDecodingFailure(Kind.INVALID_RECORDS) { decoder.decodeCountries("[null]".encodeToByteArray()) }
    }

    @Test
    fun retainsLargeCollectionsWithinTheStationByteCap() = runBlocking<Unit> {
        val count = 50_000
        val batch = stations("[" + "{},".repeat(count - 1) + "{}]")
        assertEquals(count, batch.originalCount)
        assertEquals(count, batch.records.size)
        assertEquals(0, batch.structurallyRejectedCount)
        assertEquals(0, batch.duplicateFieldRejectedCount)
    }

    private suspend fun stations(document: String) = decoder.decodeStations(document.encodeToByteArray())

    private suspend fun rejects(document: String, kind: Kind = Kind.INVALID_JSON) {
        expectDecodingFailure(kind) { stations(document) }
    }

    private fun nested(depth: Int, shape: Int) = buildString {
        val closing = CharArray(depth)
        repeat(depth) { index ->
            val isObject = shape == 1 || (shape == 2 && index % 2 == 1)
            append(if (isObject) """{"x":""" else "[")
            closing[depth - index - 1] = if (isObject) '}' else ']'
        }
        append('0')
        append(closing.concatToString())
    }

    private fun largeString(size: Int): ByteArray = ByteArray(size) { 'a'.code.toByte() }.apply {
        "[{\"unknown\":\"".encodeToByteArray().copyInto(this)
        val suffix = "\"}]".encodeToByteArray()
        suffix.copyInto(this, size - suffix.size)
    }
}

internal suspend fun expectDecodingFailure(
    kind: Kind,
    decode: suspend () -> Any,
): RadioBrowserDecodingException {
    try {
        decode()
    } catch (failure: RadioBrowserDecodingException) {
        assertEquals(kind, failure.kind)
        return failure
    }
    throw AssertionError("Expected decoding failure $kind.")
}
