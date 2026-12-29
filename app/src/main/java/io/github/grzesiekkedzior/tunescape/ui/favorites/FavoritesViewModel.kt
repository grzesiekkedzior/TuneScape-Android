package io.github.grzesiekkedzior.tunescape.ui.favorites

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.favorites.RecentlyPlayedRepository
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.FavoriteSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@MainThread
internal class FavoritesViewModel(
    private val repository: FavoritesRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val history: RecentlyPlayedRepository? = null,
) : ViewModel(scope) {
    val state = repository.state
    private val requests = MutableStateFlow(emptySet<String>())
    val pending = requests.asStateFlow()
    private val feedback = MutableStateFlow<FavoriteResult?>(null)
    val error = feedback.asStateFlow()
    private var playLookup: Job? = null

    init {
        retry()
    }

    fun retry() {
        viewModelScope.launch { repository.load() }
    }

    fun add(station: RadioStation) = request(station.id) { repository.add(station) }

    fun addRecent(id: String) = request(id) {
        history?.stationForPlayback(id)?.let { repository.add(it) } ?: FavoriteResult.Unavailable
    }

    fun remove(stationId: String) = request(stationId) { repository.remove(stationId) }

    fun saveCurrent(selection: FavoriteSelection, save: suspend (FavoriteSelection) -> FavoriteResult) =
        request(selection.stationId) { save(selection) }

    fun playSaved(stationId: String, recent: Boolean = false, play: (RadioStation) -> Unit) {
        cancelPlayLookup()
        playLookup = viewModelScope.launch {
            val station = if (recent) history?.stationForPlayback(stationId) else repository.stationForPlayback(stationId)
            if (station == null) feedback.value = FavoriteResult.Unavailable else play(station)
        }
    }

    fun cancelPlayLookup() {
        playLookup?.cancel()
        playLookup = null
    }

    fun dismiss(result: FavoriteResult) {
        feedback.compareAndSet(result, null)
    }

    private fun request(stationId: String, action: suspend () -> FavoriteResult) {
        val outstanding = requests.value
        if (stationId in outstanding || stationId in state.value.pending) return
        if (outstanding.size >= 8) {
            feedback.value = FavoriteResult.Busy
            return
        }
        requests.value = outstanding + stationId
        viewModelScope.launch {
            try {
                val result = action()
                if (result != FavoriteResult.Applied) feedback.value = result
            } finally {
                requests.value -= stationId
            }
        }
    }
}
