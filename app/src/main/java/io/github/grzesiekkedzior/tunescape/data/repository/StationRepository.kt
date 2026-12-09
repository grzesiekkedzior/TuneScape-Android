package io.github.grzesiekkedzior.tunescape.data.repository

import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag

/**
 * Provides one-time station discovery results. Implementations support coroutine cancellation
 * and can be called from the main thread. An empty list represents a successful result with
 * no entries. Retrieval failures and cancellation propagate as exceptions.
 *
 * For paginated operations, limit is the maximum number of results and offset is the number
 * of results to skip. Implementations must reject non-positive limits and negative offsets
 * with [IllegalArgumentException], including for blank searches.
 */
interface StationRepository {
    /** Returns the requested remote window, including consumed records rejected during validation. */
    suspend fun getStationPage(query: StationQuery, limit: Int = 50, offset: Int = 0): StationPage

    /** Returns stations ordered by catalog popularity, most popular first. */
    suspend fun getPopularStations(limit: Int = 50, offset: Int = 0): List<RadioStation>

    /** Returns stations that match [query]. A blank query returns an empty list. */
    suspend fun searchStations(query: String, limit: Int = 50, offset: Int = 0): List<RadioStation>

    /** Returns stations identified by [country]'s code. */
    suspend fun getStationsByCountry(
        country: Country,
        limit: Int = 50,
        offset: Int = 0,
    ): List<RadioStation>

    /** Returns countries available for station discovery. */
    suspend fun getCountries(): List<Country>

    /** Returns the bounded initial directory of available tags and reported counts. */
    suspend fun getTags(): List<StationTag>

    /** Returns the station page for one exact catalog tag. */
    suspend fun getStationsByTag(tag: String, limit: Int = 50, offset: Int = 0): List<RadioStation>
}
