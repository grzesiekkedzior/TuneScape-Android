package io.github.grzesiekkedzior.tunescape.data.remote.dto

/** [name] carries the catalog's country code. [stationCount] is optional numeric metadata. */
internal data class RadioBrowserCountryDto(
    val name: String?,
    val stationCount: Int?,
)
