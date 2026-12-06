package io.github.grzesiekkedzior.tunescape.data.repository

import io.github.grzesiekkedzior.tunescape.data.mapper.MappedBatch
import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserCountryMapper
import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserStationMapper
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserRemoteDataSource
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Reuse one instance with its owner so catalog operations share the transport and mirror cache. */
internal class RadioBrowserStationRepository(
    private val source: RadioBrowserRemoteDataSource,
) : StationRepository {
    /** The caller supplies the version of the installed application for the User-Agent. */
    constructor(applicationVersion: String) :
        this(RadioBrowserRemoteDataSource(RadioBrowserApiClient(applicationVersion)))

    override suspend fun getPopularStations(limit: Int, offset: Int): List<RadioStation> = records {
        RadioBrowserStationMapper.map(source.getPopularStations(limit, offset))
    }

    override suspend fun searchStations(query: String, limit: Int, offset: Int): List<RadioStation> = records {
        RadioBrowserStationMapper.map(source.searchStations(query, limit, offset))
    }

    override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int): List<RadioStation> = records {
        RadioBrowserStationMapper.map(source.getStationsByCountry(country.code, limit, offset))
    }

    override suspend fun getCountries(): List<Country> = records {
        RadioBrowserCountryMapper.map(source.getCountries())
    }

    private suspend fun <T> records(load: suspend () -> MappedBatch<T>): List<T> {
        currentCoroutineContext().ensureActive()
        val batch = load()
        currentCoroutineContext().ensureActive()
        return batch.records
    }
}
