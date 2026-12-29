package io.github.grzesiekkedzior.tunescape.playback

import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation

data class PlaybackStation(
    val id: String,
    val name: String,
    val country: Country? = null,
    val faviconUrl: String? = null,
    val tags: List<String> = emptyList(),
    val codec: String? = null,
    val bitrate: Int? = null,
)

internal const val MAX_PLAYBACK_TAGS = 12
internal const val MAX_PLAYBACK_TAG_LENGTH = 48
internal const val MAX_PLAYBACK_ARTWORK_URL = 8192

internal fun RadioStation.playbackIdentity() = PlaybackStation(
    id = id,
    name = name.takeUnless(this::containsSourceAddress) ?: id,
    country = country?.takeIf { it.name.length <= 128 && !containsSourceAddress(it.name) }?.copy(stationCount = null),
    faviconUrl = faviconUrl?.takeIf { it.length <= MAX_PLAYBACK_ARTWORK_URL && !containsSourceAddress(it) },
    tags = tags.asSequence().filter { it.length <= MAX_PLAYBACK_TAG_LENGTH && !containsSourceAddress(it) }
        .take(MAX_PLAYBACK_TAGS).toList(),
    codec = codec?.takeIf { it.length <= 32 && !containsSourceAddress(it) },
    bitrate = bitrate,
)

// Some broadcasters reuse the stream address in display fields or ICY headers.
internal fun RadioStation.containsSourceAddress(text: String): Boolean {
    val source = streamUrl.substringBefore('#')
    return source.isNotBlank() && source in text
}

enum class PlaybackPhase { Idle, Connecting, Buffering, Playing, Paused, Stopping, Error }

enum class StreamTransport { Http, Https }

enum class PlaybackSuppression { AudioFocus, OutputRoute }

data class PlaybackMetadata(val title: String)

internal data class FavoriteSelection(val stationId: String, val revision: Long)

enum class DecoderCodec { Mp3, Aac, Vorbis, Opus, Flac }

/** Values from the current Media3 audio input format and its ICY headers. */
data class PlaybackStreamInfo(
    val decoderCodec: DecoderCodec? = null,
    val decoderBitrateKbps: Int? = null,
    val icyName: String? = null,
    val icyGenre: String? = null,
    val icyBitrateKbps: Int? = null,
)

data class PlaybackFailure(
    val kind: Kind,
    val httpStatus: Int? = null,
    val retryAfterMillis: Long? = null,
    val lastFailure: Kind? = null,
    val media3ErrorCode: Int? = null,
    val resolverFailure: ResolverFailure? = null,
) {
    enum class ResolverFailure { UnknownHost, Timeout, Failed, Saturated, Cancelled, UnusableAnswer, RejectedAddress }

    enum class Kind {
        InvalidUrl, UnsupportedScheme, ProhibitedDestination, DnsFailure, ConnectionFailure,
        TlsTrust, TlsHostname, RedirectPolicy, RateLimited, HttpFailure, PreparationTimeout,
        ReadInactivity, StreamEnded, UnsupportedMedia, DecoderFailure, RetryExhausted, Released,
        UnsupportedProtocol, InvalidPlaylist, InvalidMedia, StationUnavailable, ConnectionTimeout,
        UnsupportedHlsFeature, EncryptedStream,
    }
}

/** A snapshot contains display identity only. Stream addresses and exceptions stay in the owner. */
data class PlaybackState(
    val station: PlaybackStation? = null,
    val phase: PlaybackPhase = PlaybackPhase.Idle,
    val playRequested: Boolean = false,
    val suppression: PlaybackSuppression? = null,
    val transport: StreamTransport? = null,
    val metadata: PlaybackMetadata? = null,
    val failure: PlaybackFailure? = null,
    val streamInfo: PlaybackStreamInfo? = null,
    val selectionRevision: Long? = null,
)
