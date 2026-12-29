package io.github.grzesiekkedzior.tunescape.data.repository

import io.github.grzesiekkedzior.tunescape.data.mapper.MappedBatch
import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserCountryMapper
import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserStationMapper
import io.github.grzesiekkedzior.tunescape.data.mapper.mapCatalogBatch
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserRemoteDataSource
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.model.validatedTagName
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Reuse one instance with its owner so catalog operations share the transport and mirror cache. */
internal class RadioBrowserStationRepository(
    private val source: RadioBrowserRemoteDataSource,
) : StationRepository {
    /** The caller supplies the version of the installed application for the User-Agent. */
    constructor(applicationVersion: String) :
        this(RadioBrowserRemoteDataSource(RadioBrowserApiClient(applicationVersion)))

    override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
        currentCoroutineContext().ensureActive()
        val decoded = when (query) {
            StationQuery.Popular -> source.getPopularStations(limit, offset, paginated = true)
            is StationQuery.ByName -> source.searchStations(query.name, limit, offset, paginated = true)
            is StationQuery.ByCountry -> source.getStationsByCountry(query.country.code, limit, offset, paginated = true)
            is StationQuery.ByTag -> source.getStationsByTag(query.name, limit, offset, paginated = true)
        }
        val mapped = RadioBrowserStationMapper.map(decoded, retainRejectedWindow = true)
        currentCoroutineContext().ensureActive()
        return StationPage(
            mapped.records, offset, limit, mapped.originalCount,
            mapped.structurallyRejectedCount + mapped.duplicateFieldRejectedCount + mapped.semanticallyRejectedCount,
            mapped.duplicateRecordCount,
        )
    }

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

    override suspend fun getTags(): List<StationTag> = records {
        mapCatalogBatch(source.getTags(), { dto, _ ->
            validatedTagName(dto.name)?.let { StationTag(it, dto.stationCount?.takeIf { count -> count >= 0 }) }
        }, StationTag::key)
    }

    override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int): List<RadioStation> = records {
        RadioBrowserStationMapper.map(source.getStationsByTag(tag, limit, offset))
    }

    private suspend fun <T> records(load: suspend () -> MappedBatch<T>): List<T> {
        currentCoroutineContext().ensureActive()
        val batch = load()
        currentCoroutineContext().ensureActive()
        return batch.records
    }
}
