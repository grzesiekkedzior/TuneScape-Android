package io.github.grzesiekkedzior.tunescape.playback

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.TuneScapeApplication
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesAvailability
import io.github.grzesiekkedzior.tunescape.data.favorites.isFavoriteId
import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserCountryMapper
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.playback.CarLibraryPolicy.COUNTRIES
import io.github.grzesiekkedzior.tunescape.playback.CarLibraryPolicy.DIRECTORY_WINDOW
import io.github.grzesiekkedzior.tunescape.playback.CarLibraryPolicy.FAVORITES
import io.github.grzesiekkedzior.tunescape.playback.CarLibraryPolicy.GENRES
import io.github.grzesiekkedzior.tunescape.playback.CarLibraryPolicy.MAX_RESULTS
import io.github.grzesiekkedzior.tunescape.playback.CarLibraryPolicy.POPULAR
import io.github.grzesiekkedzior.tunescape.playback.CarLibraryPolicy.ROOT
import io.github.grzesiekkedzior.tunescape.ui.navigation.Genre
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Host-facing browse items contain only display data and opaque station references. */
internal class CarStationLibrary(private val app: TuneScapeApplication) {
    private data class Reference(val station: RadioStation, val expiresAt: Long)
    private val references = LinkedHashMap<String, Reference>(32, .75f, true)
    private var countries: List<Country> = emptyList()
    private var countriesExpiresAt = 0L

    fun root(): MediaItem = folder(ROOT, app.getString(R.string.app_name))

    private fun rootChildren() = listOf(
        folder(FAVORITES, app.getString(R.string.favorites)),
        folder(POPULAR, app.getString(R.string.popular)),
        folder(COUNTRIES, app.getString(R.string.countries)),
        folder(GENRES, app.getString(R.string.genres)),
    )

    private fun genreItems() = Genre.entries.mapNotNull { genre ->
        genre.stationTag?.let { folder("genre:${genre.name}", app.getString(genre.title)) }
    }

    private fun folder(id: String, title: String): MediaItem = MediaItem.Builder().setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS).setArtworkUri(carArtworkFallback(app)).build())
        .build()

    fun folderItem(id: String): MediaItem? = when {
        id == ROOT -> root()
        id in listOf(FAVORITES, POPULAR, COUNTRIES, GENRES) -> rootChildren().first { it.mediaId == id }
        CarLibraryPolicy.directoryOffset(id, FAVORITES) != null || CarLibraryPolicy.directoryOffset(id, COUNTRIES) != null ->
            folder(id, app.getString(R.string.car_more))
        country(id) != null -> country(id)?.let { folder(id, it.name) }
        else -> genreItems().firstOrNull { it.mediaId == id }
    }

    suspend fun children(id: String): List<MediaItem>? = when (id) {
        ROOT -> rootChildren()
        POPULAR -> catalog(StationQuery.Popular)
        GENRES -> genreItems()
        else -> {
            val favoriteOffset = CarLibraryPolicy.directoryOffset(id, FAVORITES)
            val countryOffset = CarLibraryPolicy.directoryOffset(id, COUNTRIES)
            when {
                favoriteOffset != null -> favorites(favoriteOffset)
                countryOffset != null -> countryItems(countryOffset)
                else -> country(id)?.let { catalog(StationQuery.ByCountry(it)) }
                    ?: genre(id)?.stationTag?.let { catalog(StationQuery.ByTag(it)) }
            }
        }
    }

    suspend fun search(query: String): List<MediaItem> = catalog(StationQuery.ByName(query))

    suspend fun voiceSelection(query: String): RadioStation? {
        val saved = favoriteStationsOrEmpty().filter { it.name.equals(query, ignoreCase = true) }
        if (saved.size == 1) return app.favoritesRepository.stationForPlayback(saved.single().id)
        val results = catalog(StationQuery.ByName(query))
        val exact = results.filter { it.mediaMetadata.title.toString().equals(query, ignoreCase = true) }
        return (exact.singleOrNull() ?: results.singleOrNull())?.let { resolve(it.mediaId) }
    }

    suspend fun resolve(id: String): RadioStation? {
        if (!CarLibraryPolicy.isStationId(id)) return null
        val saved = favoriteStationsOrEmpty()
        val favoriteId = withContext(Dispatchers.Default) {
            saved.firstOrNull { CarLibraryPolicy.stationId(it.id) == id }?.id
        }
        if (favoriteId != null) return app.favoritesRepository.stationForPlayback(favoriteId)
        val reference = references[id] ?: return null
        if (SystemClock.elapsedRealtime() >= reference.expiresAt) {
            references.remove(id)
            return null
        }
        return reference.station
    }

    suspend fun item(id: String): MediaItem? = folderItem(id) ?: resolve(id)?.let { stationItem(it.playbackIdentity()) }

    private suspend fun catalog(query: StationQuery): List<MediaItem> {
        val stations = app.stationRepository.getStationPage(query, MAX_RESULTS).stations
        val now = SystemClock.elapsedRealtime()
        return stations.mapNotNull { station ->
            if (!isFavoriteId(station.id) || station.streamUrl.length > 8192) return@mapNotNull null
            val identity = station.playbackIdentity()
            val item = stationItem(identity)
            // A bounded, expiring reference retains only the fields needed by the existing playback owner.
            val reference = station.copy(name = identity.name.take(512), country = identity.country,
                faviconUrl = identity.faviconUrl, tags = identity.tags, codec = identity.codec)
            references[item.mediaId] = Reference(reference, now + CarLibraryPolicy.REFERENCE_LIFETIME_MS)
            while (references.size > CarLibraryPolicy.MAX_STORED_STATIONS) references.remove(references.keys.first())
            item
        }.distinctBy(MediaItem::mediaId)
    }

    private suspend fun favoriteStations(): List<PlaybackStation> {
        val repository = app.favoritesRepository
        repository.load()
        val state = repository.state.first { it.availability != FavoritesAvailability.Loading }
        if (state.availability != FavoritesAvailability.Ready) throw IOException("Favorites are unavailable")
        return state.collection.stations
    }

    private suspend fun favoriteStationsOrEmpty(): List<PlaybackStation> = try {
        favoriteStations()
    } catch (_: IOException) {
        emptyList()
    }

    private suspend fun favorites(offset: Int): List<MediaItem> = directory(
        favoriteStations(), offset, FAVORITES, ::stationItem,
    )

    private suspend fun countryItems(offset: Int): List<MediaItem> {
        val now = SystemClock.elapsedRealtime()
        if (now >= countriesExpiresAt) {
            countries = app.stationRepository.getCountries().distinctBy(Country::code)
                .sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, Country::code)).take(256)
            countriesExpiresAt = now + CarLibraryPolicy.REFERENCE_LIFETIME_MS
        }
        return directory(countries, offset, COUNTRIES) { country -> folder("country:${country.code}", country.name) }
    }

    private fun <T> directory(values: List<T>, offset: Int, id: String, item: (T) -> MediaItem): List<MediaItem> {
        val next = offset + DIRECTORY_WINDOW
        val items = values.drop(offset).take(DIRECTORY_WINDOW).map(item)
        return if (next < values.size) items + folder("$id:$next", app.getString(R.string.car_more)) else items
    }

    private fun country(id: String): Country? = id.takeIf { it.startsWith("country:") && it.length == 10 }
        ?.substringAfter(':')?.takeIf { it.all { letter -> letter in 'A'..'Z' } }
        ?.let(RadioBrowserCountryMapper::resolve)

    private fun genre(id: String): Genre? = Genre.entries.firstOrNull { "genre:${it.name}" == id && it.stationTag != null }

    private fun stationItem(station: PlaybackStation): MediaItem = carMediaItem(app, station)
}

internal fun carArtworkFallback(context: Context): Uri = Uri.Builder()
    .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE).authority(context.packageName)
    .appendPath(context.resources.getResourceTypeName(R.drawable.tunescape_launcher_color))
    .appendPath(context.resources.getResourceEntryName(R.drawable.tunescape_launcher_color)).build()

/** Avoid URLs in external display fields, even when a broadcaster puts one in a title. */
internal fun safeCarText(value: String?): String? = value?.takeIf {
    it.none(Char::isISOControl) && !it.contains("://")
}?.let(::sanitizeIcyTitle)?.takeUnless { it.contains("://") }

internal fun carMediaItem(context: Context, station: PlaybackStation, liveTitle: String? = null, artwork: ByteArray? = null): MediaItem {
    val name = safeCarText(station.name) ?: context.getString(R.string.app_name)
    val title = safeCarText(liveTitle)
    val metadata = MediaMetadata.Builder().setTitle(title ?: name)
        .setArtist(name.takeIf { title != null }).setStation(name)
        .setIsBrowsable(false).setIsPlayable(true).setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
        .setArtworkUri(carArtworkFallback(context))
    if (artwork != null) metadata.setArtworkData(artwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
    return MediaItem.Builder().setMediaId(CarLibraryPolicy.stationId(station.id)).setMediaMetadata(metadata.build()).build()
}
