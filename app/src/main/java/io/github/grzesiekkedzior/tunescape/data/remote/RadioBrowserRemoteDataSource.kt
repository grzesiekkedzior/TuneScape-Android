package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient.Companion.COUNTRY_RESPONSE_LIMIT
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient.Companion.STATION_RESPONSE_LIMIT
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient.Companion.TAG_RESPONSE_LIMIT
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserCountryDto
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserStationDto
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserTagDto
import io.github.grzesiekkedzior.tunescape.model.TAG_DIRECTORY_LIMIT
import io.github.grzesiekkedzior.tunescape.model.validatedTagName
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Reads catalog pages on demand. The transport deadline covers HTTP and DNS. Decoding runs
 * afterwards, so decoding errors cannot trigger transport retries.
 */
internal class RadioBrowserRemoteDataSource(
    private val get: suspend (String, List<Pair<String, String>>, Int) -> ByteArray,
    private val decoder: RadioBrowserJsonDecoder = RadioBrowserJsonDecoder(),
) {
    constructor(
        client: RadioBrowserApiClient,
        decoder: RadioBrowserJsonDecoder = RadioBrowserJsonDecoder(),
    ) : this(client::get, decoder)

    suspend fun getPopularStations(limit: Int, offset: Int, paginated: Boolean = false): DecodedBatch<RadioBrowserStationDto> {
        validatePagination(limit, offset)
        return getStations(page("clickcount", reverse = true, limit, offset), limit.takeIf { paginated })
    }

    suspend fun searchStations(query: String, limit: Int, offset: Int, paginated: Boolean = false): DecodedBatch<RadioBrowserStationDto> {
        validatePagination(limit, offset)
        currentCoroutineContext().ensureActive()
        val name = query.trim()
        if (name.isEmpty()) return DecodedBatch(emptyList(), 0, 0, 0)
        return getStations(listOf("name" to name, "nameExact" to "false") + page("name", false, limit, offset),
            limit.takeIf { paginated })
    }

    suspend fun getStationsByCountry(
        countryCode: String,
        limit: Int,
        offset: Int,
        paginated: Boolean = false,
    ): DecodedBatch<RadioBrowserStationDto> {
        validatePagination(limit, offset)
        require(countryCode.length == 2 && countryCode.all { it in 'A'..'Z' }) {
            "Country code must contain two uppercase ASCII letters."
        }
        return getStations(listOf("countrycode" to countryCode) + page("name", false, limit, offset),
            limit.takeIf { paginated })
    }

    suspend fun getCountries(): DecodedBatch<RadioBrowserCountryDto> =
        decoder.decodeCountries(get("/json/countrycodes", page("name", false, 1000, 0), COUNTRY_RESPONSE_LIMIT))

    suspend fun getTags(): DecodedBatch<RadioBrowserTagDto> = decoder.decodeTags(
        get("/json/tags", page("stationcount", true, TAG_DIRECTORY_LIMIT, 0), TAG_RESPONSE_LIMIT),
        TAG_DIRECTORY_LIMIT,
    )

    suspend fun getStationsByTag(tag: String, limit: Int, offset: Int, paginated: Boolean = false): DecodedBatch<RadioBrowserStationDto> {
        validatePagination(limit, offset)
        val name = requireNotNull(validatedTagName(tag)) { "A tag must be a single valid catalog name." }
        return getStations(listOf("tag" to name, "tagExact" to "true") + page("name", false, limit, offset),
            limit.takeIf { paginated })
    }

    private suspend fun getStations(query: List<Pair<String, String>>, rawLimit: Int?): DecodedBatch<RadioBrowserStationDto> {
        val bytes = get("/json/stations/search", query, STATION_RESPONSE_LIMIT)
        return if (rawLimit == null) decoder.decodeStations(bytes) else decoder.decodeStationPage(bytes, rawLimit)
    }

    private fun validatePagination(limit: Int, offset: Int) {
        require(limit > 0) { "Station page limit must be positive." }
        require(offset >= 0) { "Station page offset must be nonnegative." }
    }

    private fun page(order: String, reverse: Boolean, limit: Int, offset: Int): List<Pair<String, String>> = listOf(
        "order" to order,
        "reverse" to reverse.toString(),
        "hidebroken" to "true",
        "limit" to limit.toString(),
        "offset" to offset.toString(),
    )
}
