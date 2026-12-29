package io.github.grzesiekkedzior.tunescape.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.data.favorites.isFavoriteId
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation

internal object PlaybackSessionProtocol {
    val selectStation = SessionCommand("io.github.grzesiekkedzior.tunescape.SELECT_STATION", Bundle.EMPTY)
    val stopSelection = SessionCommand("io.github.grzesiekkedzior.tunescape.STOP_SELECTION", Bundle.EMPTY)
    val saveFavorite = SessionCommand("io.github.grzesiekkedzior.tunescape.SAVE_CURRENT_FAVORITE", Bundle.EMPTY)

    fun encodeFavoriteSelection(selection: FavoriteSelection) = Bundle().apply {
        putString("id", selection.stationId)
        putLong("selectionRevision", selection.revision)
    }

    fun decodeFavoriteSelection(arguments: Bundle): FavoriteSelection? {
        if (arguments.keySet() != setOf("id", "selectionRevision")) return null
        val id = arguments.getString("id")?.takeIf(::isFavoriteId) ?: return null
        val revision = arguments.getLong("selectionRevision").takeIf { it > 0 } ?: return null
        return FavoriteSelection(id, revision)
    }

    fun encodeFavoriteResult(result: FavoriteResult): SessionResult = SessionResult(
        if (result == FavoriteResult.Applied) SessionResult.RESULT_SUCCESS else SessionError.ERROR_UNKNOWN,
        Bundle().apply { putString("favoriteResult", result.name) },
    )

    fun decodeFavoriteResult(result: SessionResult): FavoriteResult =
        result.extras.enum<FavoriteResult>("favoriteResult") ?: FavoriteResult.Unavailable

    fun encodeSelection(station: RadioStation) = Bundle().apply {
        putStation(station.playbackIdentity())
        putString("stream", station.streamUrl)
    }

    fun decodeSelection(arguments: Bundle): RadioStation? {
        val station = arguments.station() ?: return null
        val url = arguments.getString("stream")?.takeIf { it.isNotBlank() && it.length <= 8192 } ?: return null
        return RadioStation(
            station.id, station.name, url, station.country, station.faviconUrl, station.tags,
            station.codec, station.bitrate,
        )
    }

    // The full snapshot is sent only to a verified same-app controller.
    fun encodeState(state: PlaybackState) = Bundle().apply {
        putString("phase", state.phase.name)
        state.station?.let { putStation(it) }
        putBoolean("playRequested", state.playRequested)
        putString("suppression", state.suppression?.name)
        putString("transport", state.transport?.name)
        putString("title", state.metadata?.title)
        state.selectionRevision?.let { putLong("selectionRevision", it) }
        state.streamInfo?.let { info ->
            putBoolean("hasStreamInfo", true)
            putString("decoderCodec", info.decoderCodec?.name)
            info.decoderBitrateKbps?.let { putInt("decoderBitrate", it) }
            putString("icyName", info.icyName)
            putString("icyGenre", info.icyGenre)
            info.icyBitrateKbps?.let { putInt("icyBitrate", it) }
        }
        state.failure?.let { failure ->
            putString("failure", failure.kind.name)
            failure.httpStatus?.let { putInt("httpStatus", it) }
            failure.retryAfterMillis?.let { putLong("retryAfterMillis", it) }
            putString("lastFailure", failure.lastFailure?.name)
            failure.media3ErrorCode?.let { putInt("media3ErrorCode", it) }
            putString("resolverFailure", failure.resolverFailure?.name)
        }
    }

    fun decodeState(extras: Bundle): PlaybackState? {
        val phase = extras.enum<PlaybackPhase>("phase") ?: return null
        return PlaybackState(
            station = extras.station(),
            phase = phase,
            playRequested = extras.getBoolean("playRequested"),
            suppression = extras.enum<PlaybackSuppression>("suppression"),
            transport = extras.enum<StreamTransport>("transport"),
            metadata = extras.getString("title")?.let(::PlaybackMetadata),
            selectionRevision = extras.getLong("selectionRevision").takeIf { it > 0 },
            streamInfo = if (extras.getBoolean("hasStreamInfo")) PlaybackStreamInfo(
                decoderCodec = extras.enum<DecoderCodec>("decoderCodec"),
                decoderBitrateKbps = extras.getInt("decoderBitrate").takeIf { it > 0 },
                icyName = extras.getString("icyName"),
                icyGenre = extras.getString("icyGenre"),
                icyBitrateKbps = extras.getInt("icyBitrate").takeIf { it > 0 },
            ) else null,
            failure = extras.enum<PlaybackFailure.Kind>("failure")?.let { kind ->
                PlaybackFailure(
                    kind = kind,
                    httpStatus = extras.getInt("httpStatus").takeIf { extras.containsKey("httpStatus") },
                    retryAfterMillis = extras.getLong("retryAfterMillis").takeIf { extras.containsKey("retryAfterMillis") },
                    lastFailure = extras.enum<PlaybackFailure.Kind>("lastFailure"),
                    media3ErrorCode = extras.getInt("media3ErrorCode").takeIf { extras.containsKey("media3ErrorCode") },
                    resolverFailure = extras.enum<PlaybackFailure.ResolverFailure>("resolverFailure"),
                )
            },
        )
    }

    private fun Bundle.putStation(station: PlaybackStation) {
        putString("id", station.id)
        putString("name", station.name)
        putString("countryCode", station.country?.code)
        putString("countryName", station.country?.name)
        putString("favicon", station.faviconUrl)
        if (station.tags.isNotEmpty()) putStringArrayList("tags", ArrayList(station.tags))
        putString("catalogCodec", station.codec)
        station.bitrate?.let { putInt("catalogBitrate", it) }
    }

    private fun Bundle.station(): PlaybackStation? {
        val id = getString("id")?.takeIf { it.isNotBlank() && it.length <= 256 } ?: return null
        val name = getString("name")?.takeIf { it.isNotBlank() && it.length <= 512 } ?: return null
        val code = getString("countryCode")?.takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } }
        val countryName = getString("countryName")?.takeIf { it.isNotBlank() && it.length <= 128 }
        return PlaybackStation(
            id, name,
            country = if (code != null && countryName != null) Country(code, countryName) else null,
            faviconUrl = getString("favicon")?.takeIf { it.length <= MAX_PLAYBACK_ARTWORK_URL },
            tags = getStringArrayList("tags").orEmpty().take(MAX_PLAYBACK_TAGS).filterNotNull()
                .filter { it.length <= MAX_PLAYBACK_TAG_LENGTH },
            codec = getString("catalogCodec")?.takeIf { it.isNotBlank() && it.length <= 32 },
            bitrate = getInt("catalogBitrate").takeIf { it > 0 },
        )
    }

    private inline fun <reified E : Enum<E>> Bundle.enum(key: String): E? =
        getString(key)?.let { name -> enumValues<E>().firstOrNull { it.name == name } }
}
