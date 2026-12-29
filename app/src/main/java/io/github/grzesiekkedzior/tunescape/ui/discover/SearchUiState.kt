package io.github.grzesiekkedzior.tunescape.ui.discover

import io.github.grzesiekkedzior.tunescape.model.RadioStation

internal const val MIN_SEARCH_LENGTH = 2
internal const val MAX_SEARCH_LENGTH = 128
internal const val SEARCH_DEBOUNCE_MS = 400L

internal fun boundSearchInput(value: String): String {
    val count = value.codePointCount(0, value.length)
    if (count <= MAX_SEARCH_LENGTH) return value
    return value.substring(0, value.offsetByCodePoints(0, MAX_SEARCH_LENGTH))
}

internal data class SearchQuery(val name: String, val revision: Long) {
    val eligible: Boolean get() = name.codePointCount(0, name.length) >= MIN_SEARCH_LENGTH
}

internal sealed interface SearchUiState {
    data object Idle : SearchUiState

    sealed interface ForQuery : SearchUiState {
        val query: SearchQuery
    }

    data class TooShort(override val query: SearchQuery) : ForQuery
    data class Debouncing(override val query: SearchQuery) : ForQuery
    data class Loading(override val query: SearchQuery) : ForQuery
    data class Content(override val query: SearchQuery, val rows: StationRows) : ForQuery {
        constructor(query: SearchQuery, stations: List<RadioStation>) : this(query, StationRows(stations))
        val stations get() = rows.stations
    }
    data class Empty(override val query: SearchQuery) : ForQuery
    data class Error(override val query: SearchQuery, val reason: CatalogError) : ForQuery
}
