package io.github.grzesiekkedzior.tunescape.model

/**
 * A station in the discovery catalog.
 *
 * @property id The catalog's stable, opaque, non-blank station identifier.
 * @property name The non-blank station name shown to the user.
 * @property streamUrl The non-blank audio stream address. The data source validates external addresses.
 * @property country The station's country, or null when the catalog has no usable country metadata.
 * @property faviconUrl The station icon address, or null if unavailable.
 * @property tags Catalog labels describing the station, or an empty list if unavailable.
 * @property codec The catalog's audio codec label, or null if unknown.
 * @property bitrate The positive stream bitrate in kbps, or null if unknown. The data mapper
 *     normalizes unknown or invalid external bitrate values to null before constructing a station.
 */
data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val country: Country? = null,
    val faviconUrl: String? = null,
    val tags: List<String> = emptyList(),
    val codec: String? = null,
    val bitrate: Int? = null,
) {
    init {
        require(id.isNotBlank()) { "Station identifier must not be blank." }
        require(name.isNotBlank()) { "Station name must not be blank." }
        require(streamUrl.isNotBlank()) { "Station stream address must not be blank." }
        require(bitrate == null || bitrate > 0) { "Station bitrate must be positive in kbps when known." }
    }
}
