package io.github.grzesiekkedzior.tunescape.data.remote.dto

/** Catalog values as received, with null for missing or incompatible fields. */
internal data class RadioBrowserStationDto(
    val stationUuid: String?,
    val name: String?,
    val url: String?,
    val urlResolved: String?,
    val favicon: String?,
    val country: String?,
    val countryCode: String?,
    val tags: String?,
    val codec: String?,
    val bitrate: Int?,
)
