package io.github.grzesiekkedzior.tunescape.model

/** Counts describe the remote window before any cross-page deduplication. */
data class StationPage(
    val stations: List<RadioStation>,
    val requestedOffset: Int,
    val requestedLimit: Int,
    val rawRecordCount: Int,
    val rejectedRecordCount: Int,
    val duplicateRecordCount: Int,
) {
    init {
        require(requestedOffset >= 0) { "Station page offset must be nonnegative." }
        require(requestedLimit > 0) { "Station page limit must be positive." }
        require(rawRecordCount in 0..requestedLimit) { "Raw station count exceeds the requested window." }
        require(rejectedRecordCount >= 0 && duplicateRecordCount >= 0 &&
            stations.size.toLong() + rejectedRecordCount + duplicateRecordCount == rawRecordCount.toLong()) {
            "Station page counts are inconsistent."
        }
        require(stations.distinctBy(RadioStation::id).size == stations.size) { "Station page IDs must be unique." }
    }

    val endReached: Boolean get() = rawRecordCount < requestedLimit

    /** A full window at the end of the supported Int range cannot be continued. */
    val nextOffset: Int?
        get() = (requestedOffset.toLong() + rawRecordCount)
            .takeIf { !endReached && it <= Int.MAX_VALUE }?.toInt()
}

sealed interface StationQuery {
    data object Popular : StationQuery
    data class ByName(val name: String) : StationQuery
    data class ByCountry(val country: Country) : StationQuery
    data class ByTag(val name: String) : StationQuery
}
