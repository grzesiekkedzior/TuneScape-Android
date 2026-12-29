package io.github.grzesiekkedzior.tunescape.data.repository

import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery

/** Bridges single-window fixtures from earlier stages to the page contract. */
internal interface FixtureStationRepository : StationRepository {
    override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
        val stations = when (query) {
            StationQuery.Popular -> getPopularStations(limit, offset)
            is StationQuery.ByName -> searchStations(query.name, limit, offset)
            is StationQuery.ByCountry -> getStationsByCountry(query.country, limit, offset)
            is StationQuery.ByTag -> getStationsByTag(query.name, limit, offset)
        }
        return fixtureStationPage(stations, limit, offset)
    }
}

internal fun fixtureStationPage(stations: List<RadioStation>, limit: Int, offset: Int): StationPage {
    val unique = stations.distinctBy(RadioStation::id)
    return StationPage(unique, offset, limit, stations.size, 0, stations.size - unique.size)
}
