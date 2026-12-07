package io.github.grzesiekkedzior.tunescape.ui.discover

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserMappingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal sealed interface PopularUiState {
    data object NotRequested : PopularUiState
    data object Loading : PopularUiState
    data class Content(val stations: List<RadioStation>) : PopularUiState
    data object Empty : PopularUiState
    data class Error(val reason: CatalogError) : PopularUiState
}

internal enum class CatalogError { Directory, Timeout, SecureConnection, Server, InvalidResponse, Unexpected }

/** Owns the first popular page and its request independently of navigation and Activity recreation. */
internal class DiscoverViewModel(
    private val repository: StationRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val snapshot = MutableStateFlow<PopularUiState>(PopularUiState.NotRequested)
    val state = snapshot.asStateFlow()
    private var popularActive = false
    private var request: Job? = null

    @MainThread
    fun setPopularActive(active: Boolean) {
        if (popularActive == active) return
        popularActive = active
        if (!active && snapshot.value == PopularUiState.Loading) {
            request?.cancel()
            request = null
            snapshot.value = PopularUiState.NotRequested
        } else if (active && snapshot.value == PopularUiState.NotRequested) {
            load()
        }
    }

    @MainThread
    fun retry() {
        if (popularActive && (snapshot.value is PopularUiState.Error || snapshot.value == PopularUiState.Empty ||
                snapshot.value == PopularUiState.NotRequested)) {
            load()
        }
    }

    private fun load() {
        if (!viewModelScope.isActive) return
        val operation = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val stations = repository.getPopularStations(limit = 50, offset = 0).distinctBy(RadioStation::id)
                currentCoroutineContext().ensureActive()
                snapshot.value = if (stations.isEmpty()) PopularUiState.Empty else PopularUiState.Content(stations)
            } catch (cancelled: CancellationException) {
                if (currentCoroutineContext().isActive) snapshot.value = PopularUiState.NotRequested
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                snapshot.value = PopularUiState.Error(failure.toCatalogError())
            }
        }
        request = operation
        // Publish Loading before a main-immediate repository can finish synchronously.
        snapshot.value = PopularUiState.Loading
        operation.start()
    }

    private fun Exception.toCatalogError(): CatalogError = when (this) {
        is RadioBrowserNetworkException -> when (kind) {
            Kind.DISCOVERY, Kind.CONNECTION -> CatalogError.Directory
            Kind.MIRRORS_EXHAUSTED -> (cause as? RadioBrowserNetworkException)
                ?.takeUnless { it.kind == Kind.MIRRORS_EXHAUSTED }?.toCatalogError() ?: CatalogError.Directory
            Kind.TIMEOUT, Kind.DEADLINE -> CatalogError.Timeout
            Kind.TLS -> CatalogError.SecureConnection
            Kind.HTTP, Kind.RATE_LIMITED -> CatalogError.Server
            Kind.RESPONSE_TOO_LARGE, Kind.INVALID_RESPONSE -> CatalogError.InvalidResponse
        }
        is RadioBrowserDecodingException, is RadioBrowserMappingException -> CatalogError.InvalidResponse
        else -> CatalogError.Unexpected
    }
}
