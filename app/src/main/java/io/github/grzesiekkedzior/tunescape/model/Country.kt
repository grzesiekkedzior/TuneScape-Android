package io.github.grzesiekkedzior.tunescape.model

/**
 * A country available for station discovery.
 *
 * @property code The country identifier in ISO 3166-1 alpha-2 format. Only its format is validated.
 * @property name The non-blank display name supplied by the catalog, with no localization guarantee.
 * @property stationCount Catalog-reported directory aggregate, when known.
 */
data class Country(
    val code: String,
    val name: String,
    val stationCount: Int? = null,
) {
    init {
        require(code.length == 2 && code.all { it in 'A'..'Z' }) {
            "Country code must contain two uppercase ASCII letters."
        }
        require(name.isNotBlank()) { "Country name must not be blank." }
        require(stationCount == null || stationCount >= 0) { "Station count must be nonnegative." }
    }
}
