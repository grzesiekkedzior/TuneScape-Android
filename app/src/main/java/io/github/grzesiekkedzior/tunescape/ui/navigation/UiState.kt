package io.github.grzesiekkedzior.tunescape.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.ui.components.Artwork
import io.github.grzesiekkedzior.tunescape.ui.discover.SearchQuery
import io.github.grzesiekkedzior.tunescape.ui.discover.boundSearchInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal enum class Primary(@StringRes val title: Int) {
    Discover(R.string.discover), Favorites(R.string.favorites), History(R.string.history), Settings(R.string.settings)
}

internal enum class Category(@StringRes val title: Int) {
    Popular(R.string.popular), Countries(R.string.countries), Genres(R.string.genres)
}

internal enum class Genre(
    @StringRes val title: Int,
    val color: Long,
    val stationTag: String?,
    val subgenres: Map<Int, String> = emptyMap(),
) {
    Rock(R.string.rock, 0xFF753E45, "rock", mapOf(
        R.string.classic_rock to "classic rock", R.string.alternative to "alternative",
        R.string.hard_rock to "hard rock", R.string.indie to "indie",
    )),
    Pop(R.string.pop, 0xFF454F7D, "pop"),
    Jazz(R.string.jazz, 0xFF806040, "jazz", mapOf(
        R.string.smooth_jazz to "smooth jazz", R.string.bebop to "bebop",
        R.string.swing to "swing", R.string.jazz_fusion to "jazz fusion",
    )),
    Classical(R.string.classical, 0xFF475F70, "classical"),
    Electronic(R.string.electronic, 0xFF644B82, "electronic"),
    Ambient(R.string.ambient, 0xFF32656B, "ambient"),
    HipHop(R.string.hip_hop, 0xFF6B6044, "hip-hop"),
    Blues(R.string.blues, 0xFF3A567E, "blues"),
    Metal(R.string.metal, 0xFF57414B, "metal"),
    Country(R.string.country, 0xFF6B624B, "country"),
    Reggae(R.string.reggae, 0xFF456B51, "reggae"),
    AllTags(R.string.all_tags, 0xFF373E4C, null);

    fun exactTag(@StringRes filter: Int?): String? = if (filter == null) stationTag else subgenres[filter]
}

internal sealed interface Detail {
    data class CountryStations(val country: Country) : Detail
    data class GenreStations(val genre: Genre, @StringRes val filter: Int? = null) : Detail
    data class TagStations(val tag: String) : Detail
    data object Tags : Detail
    data object NowPlaying : Detail
}

internal data class NavigationState(
    val primary: Primary = Primary.Discover,
    val category: Category = Category.Popular,
    val details: List<Detail> = emptyList(),
    val query: String = "",
    val tagQuery: String = "",
    val queryRevision: Long = 0,
    val pendingExternal: Boolean = false,
) {
    val detail get() = details.lastOrNull()
    val catalogDestination get() = if (detail == Detail.NowPlaying) copy(details = details.dropLast(1)) else this
    val searchQuery get() = query.trim().takeIf(String::isNotEmpty)?.let { SearchQuery(it, queryRevision) }
    val isSearchActive get() = primary == Primary.Discover && Detail.NowPlaying !in details && searchQuery != null
    val isPopular get() = primary == Primary.Discover && category == Category.Popular &&
        detail == null && query.isBlank()
    val canGoBack get() = details.isNotEmpty() || query.isNotEmpty() ||
        category != Category.Popular || primary != Primary.Discover

    fun withSearchInput(input: String): NavigationState = copy(
        query = input,
        pendingExternal = pendingExternal && input.isNotBlank(),
        queryRevision = if (input.trim() == query.trim()) queryRevision else queryRevision + 1,
    )
}

internal class AppViewModel : ViewModel() {
    private val navigation = MutableStateFlow(NavigationState())
    val state = navigation.asStateFlow()

    fun primary(primary: Primary) = navigation.update {
        it.copy(primary = primary, details = it.details.takeWhile { detail -> detail != Detail.NowPlaying })
    }

    fun category(category: Category) = navigation.update {
        it.withSearchInput("").copy(primary = Primary.Discover, category = category, details = emptyList())
    }

    fun prefill(query: String) = navigation.update {
        it.catalogDestination.copy(
            primary = Primary.Discover,
            query = query,
            queryRevision = it.queryRevision + 1,
            pendingExternal = true,
        )
    }

    fun confirmSearch(query: SearchQuery) = navigation.update {
        if (it.searchQuery == query) it.copy(pendingExternal = false) else it
    }

    fun query(query: String) = navigation.update {
        it.catalogDestination.withSearchInput(boundSearchInput(query)).copy(primary = Primary.Discover)
    }
    fun tagQuery(query: String) = navigation.update { it.catalogDestination.copy(tagQuery = boundSearchInput(query)) }

    fun open(detail: Detail) = navigation.update { it.open(detail) }

    fun openCatalog(detail: Detail) = navigation.update { it.catalogDestination.open(detail) }

    private fun NavigationState.open(detail: Detail): NavigationState {
        val parents = when (detail) {
            Detail.NowPlaying -> catalogDestination.details
            is Detail.TagStations -> if (this.detail == Detail.Tags || this.detail == Detail.NowPlaying) details else emptyList()
            else -> emptyList()
        }
        return copy(details = parents + detail, tagQuery = if (detail == Detail.Tags) "" else tagQuery)
    }

    fun closeNowPlaying() = navigation.update { it.catalogDestination }

    fun filter(@StringRes filter: Int?) = navigation.update {
        val catalog = it.catalogDestination
        val detail = catalog.detail as? Detail.GenreStations ?: return@update it
        if (filter != null && filter !in detail.genre.subgenres) return@update it
        catalog.copy(details = catalog.details.dropLast(1) + detail.copy(filter = filter))
    }

    fun back() = navigation.update { it.back() }

    fun backFromCatalog() = navigation.update { it.catalogDestination.back() }

    private fun NavigationState.back(): NavigationState =
        when {
            Detail.NowPlaying in details -> copy(details = details.dropLast(1))
            primary != Primary.Discover -> copy(primary = Primary.Discover)
            query.isNotEmpty() -> withSearchInput("")
            details.isNotEmpty() -> copy(details = details.dropLast(1))
            else -> copy(category = Category.Popular)
        }
}

internal enum class PlayerStatus(@StringRes val title: Int) {
    Playing(R.string.playing_live), Connecting(R.string.connecting), Buffering(R.string.buffering),
    Paused(R.string.paused), Disconnected(R.string.disconnected),
    ControllerConnecting(R.string.connecting_player),
    ControllerFailed(R.string.player_connection_failed),
    Reconnecting(R.string.reconnecting_stream),
    Interrupted(R.string.playback_interrupted),
    Stopping(R.string.stopping_playback),
    StreamFailed(R.string.playback_failed),
}

@Immutable
internal data class PlayerUi(
    val station: RadioStation,
    val status: PlayerStatus,
    val liveTitle: String? = null,
    val countryName: String? = null,
)

internal data class AppContent(
    val stations: List<RadioStation> = emptyList(),
    val countries: List<Country> = emptyList(),
    val tags: List<String> = emptyList(),
    val favorites: List<RadioStation> = emptyList(),
    val player: PlayerUi? = null,
    val artwork: Map<String, Artwork> = emptyMap(),
)
