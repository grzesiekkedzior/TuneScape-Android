package io.github.grzesiekkedzior.tunescape.data.mapper

import io.github.grzesiekkedzior.tunescape.data.remote.DecodedBatch
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserCountryDto
import io.github.grzesiekkedzior.tunescape.model.Country
import java.util.Locale

internal object RadioBrowserCountryMapper {
    private val isoCountries = Locale.getISOCountries().toHashSet()

    suspend fun map(batch: DecodedBatch<RadioBrowserCountryDto>): MappedBatch<Country> =
        mapCatalogBatch(batch, { dto, _ ->
            resolve(dto.name)?.copy(stationCount = dto.stationCount?.takeIf { it >= 0 })
        }, Country::code)

    /** Resolves a country for either endpoint using the same platform ISO inventory. */
    fun resolve(value: String?): Country? {
        val trimmed = value?.trim() ?: return null
        if (trimmed.length != 2 || !trimmed.all { it in 'A'..'Z' || it in 'a'..'z' }) return null
        val code = trimmed.uppercase(Locale.ROOT)
        // XK is used by some locale data for Kosovo outside the ISO alpha-2 assignments.
        if (code == "XK" || code !in isoCountries) return null
        val name = Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH)
        return Country(code, name)
    }
}
