package io.github.grzesiekkedzior.tunescape.data.mapper

import io.github.grzesiekkedzior.tunescape.data.remote.DecodedBatch
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserCountryDto
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserStationDto
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same production mapping expectations run on the JVM and on Android. */
class RadioBrowserMapperPlatformTest {
    @Test
    fun constructsTheExistingDomainModelAndPreservesSignedUrlText() = runBlocking {
        val signed = "HTTPS://station.invalid:443/a/../live?token=A%2Fb+%3D&k=1&k=2#player"
        val dto = stationFixture().copy(
            stationUuid = " 550E8400-E29B-41D4-A716-446655440000 ",
            name = "  Łódź – 東京  🎵 / News!  ",
            urlResolved = signed,
            favicon = "https://images.invalid/icon.png?v=2",
            country = "ignored catalog text",
            countryCode = " pl ",
            tags = " Rock, POP, rock, classic rock, , Jazz, POP ",
            codec = " mp3 ",
            bitrate = 128,
        )
        val result = RadioBrowserStationMapper.map(decoded(listOf(dto))).records.single()
        assertEquals(
            RadioStation(
                id = STATION_ID,
                name = "Łódź – 東京  🎵 / News!",
                streamUrl = signed,
                country = Country("PL", "Poland"),
                faviconUrl = "https://images.invalid/icon.png?v=2",
                tags = listOf("rock", "pop", "classic rock", "jazz"),
                codec = "MP3",
                bitrate = 128,
            ),
            result,
        )
    }

    @Test
    fun acceptsDnsIpv4Ipv6AndInternationalizedHostsWithoutRewriting() {
        val addresses = listOf(
            "http://localhost:1/live",
            "https://station.invalid.:65535/",
            "http://192.0.2.1:8000/radio",
            "https://[2001:db8::1]:8443/live",
            "http://[::ffff:192.0.2.1]/stream",
            "https://bücher.invalid/stream",
            "https://xn--bcher-kva.invalid/stream",
        )
        for (address in addresses) assertEquals(address, validatedCatalogUrl(address))
    }

    @Test
    fun rejectsMalformedUrlsWithoutRepairingTheAuthority() {
        val invalid = listOf(
            "", "/live", "//station.invalid/live", "http:station.invalid", "http:/station.invalid",
            "http:///station.invalid", "https:////station.invalid", "https://",
            "file:///audio", "content://media/audio", "javascript:void(0)", "data:audio/aac,abc",
            "ftp://station.invalid/live", "https://bad_host.invalid", "https://-bad.invalid",
            "https://bad..invalid", "https://station.invalid:/", "https://station.invalid:0/",
            "https://station.invalid:65536/", "https://station.invalid:+80/", "https://station.invalid:-1/",
            "https://station.invalid:port/", "https://station.invalid:80:81/",
            "https://user@station.invalid/live", "https://user:pass@station.invalid/live",
            "https://@station.invalid/live", "http://station.invalid%40other.invalid/live",
            " https://station.invalid/live", "https://station.invalid/live ",
            "https://station.invalid/a b", "https://station.invalid/a\u00A0b",
            "https://station.invalid/a\nb", "https://station.invalid/a\u0000b",
            "https://station.invalid/a\u0085b", "https://station.invalid/a%2",
            "https://station.invalid/live?k=%GG", "https://station.invalid#x%",
            "https:\\station.invalid\\live", "https://station.invalid\\@other.invalid/live",
            "https://[2001:db8::1]extra/", "https://[2001:::1]/", "https://[fe80::1%25wlan0]/",
            "http://[::ffff:192.000.2.1]/live",
            "http://192.0.2.256/live", "http://192.000.2.1/live", "http://192.1/live",
            "http://0xc0000201/live", "http://3221225985/live", "http://192.0.2.1./live",
            "https://station\u3002invalid/live", "https://ｓtation.invalid/live",
        )
        for (address in invalid) assertNull("Unexpectedly accepted synthetic URL $address", validatedCatalogUrl(address))
    }

    @Test
    fun usesTheOriginalUrlWhenTheResolvedUrlIsMissingOrInvalid() = runBlocking {
        val original = stationFixture()
        for (resolved in listOf(null, "https://user@station.invalid", "http:///broken")) {
            val result = RadioBrowserStationMapper.map(decoded(listOf(original.copy(urlResolved = resolved))))
            assertEquals(original.url, result.records.single().streamUrl)
        }
    }

    @Test
    fun resolvesEnglishNamesAndUsesOneCountryPolicyForBothEndpoints() = runBlocking {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val countries = RadioBrowserCountryMapper.map(decoded(listOf(
                RadioBrowserCountryDto(" pl ", null),
                RadioBrowserCountryDto("DE", -1),
                RadioBrowserCountryDto("us", 10),
            ))).records
            assertEquals(Country("PL", "Poland"), countries[0])
            assertEquals(Country("DE", "Germany"), countries[1])
            assertEquals("US", countries[2].code)
            assertTrue(countries[2].name.startsWith("United States"))
            val station = RadioBrowserStationMapper.map(decoded(listOf(
                stationFixture().copy(countryCode = "pl", country = "wrong"),
            ))).records.single()
            assertEquals(countries[0], station.country)
            assertEquals("ID", RadioBrowserCountryMapper.resolve("id")?.code)
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun rejectsUnknownAndExceptionalCountryCodesWithoutRejectingTheStation() = runBlocking {
        for (code in listOf(null, "", "  ", "P", "POL", "P1", "ＰL", "PŁ", "ıD", "ZZ", "XK")) {
            assertNull(RadioBrowserCountryMapper.resolve(code))
            val station = RadioBrowserStationMapper.map(decoded(listOf(stationFixture().copy(
                countryCode = code, country = "Poland",
            )))).records.single()
            assertNull(station.country)
        }
    }

    @Test
    fun normalizesUnicodeTagsAndCodecIndependentlyOfDefaultLocale() = runBlocking {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val station = RadioBrowserStationMapper.map(decoded(listOf(stationFixture().copy(
                tags = " INDIE, Indie, ÀÉ, àé, classic  rock, rock, News, 80s, Türkçe, 🎧, bad\tname, \rNo ",
                codec = " indie-aac ",
            )))).records.single()
            assertEquals(listOf("indie", "àé", "classic  rock", "rock", "news", "80s", "türkçe", "🎧"), station.tags)
            assertEquals("INDIE-AAC", station.codec)
        } finally {
            Locale.setDefault(saved)
        }
    }
}

internal const val STATION_ID = "550e8400-e29b-41d4-a716-446655440000"

internal fun stationFixture() = RadioBrowserStationDto(
    stationUuid = STATION_ID,
    name = "Station",
    url = "http://station.invalid:8000/live",
    urlResolved = null,
    favicon = null,
    country = null,
    countryCode = null,
    tags = null,
    codec = null,
    bitrate = null,
)

internal fun <T> decoded(
    records: List<T>,
    structural: Int = 0,
    duplicateFields: Int = 0,
) = DecodedBatch(records, records.size + structural + duplicateFields, structural, duplicateFields)
