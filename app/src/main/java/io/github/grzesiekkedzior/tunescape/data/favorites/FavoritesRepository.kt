package io.github.grzesiekkedzior.tunescape.data.favorites

import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import kotlinx.coroutines.flow.StateFlow

internal enum class FavoritesAvailability { Loading, Ready, Unavailable }

internal enum class FavoriteResult {
    Applied, Unavailable, InvalidStation, CountLimit, PayloadLimit, Busy, StaleSelection,
}

internal data class FavoriteCollection(val stations: List<PlaybackStation> = emptyList()) {
    val ids: Set<String> = stations.mapTo(HashSet(stations.size), PlaybackStation::id)
}

internal data class FavoritesState(
    val collection: FavoriteCollection = FavoriteCollection(),
    val availability: FavoritesAvailability = FavoritesAvailability.Loading,
    val pending: Set<String> = emptySet(),
)

/** Publishes committed membership independently of browsing and playback. */
internal interface FavoritesRepository {
    val state: StateFlow<FavoritesState>
    suspend fun load()
    suspend fun add(station: RadioStation): FavoriteResult
    suspend fun remove(stationId: String): FavoriteResult
    suspend fun stationForPlayback(stationId: String): RadioStation?
}
