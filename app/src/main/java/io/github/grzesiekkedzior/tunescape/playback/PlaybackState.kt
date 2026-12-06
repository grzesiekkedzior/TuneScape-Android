package io.github.grzesiekkedzior.tunescape.playback

data class PlaybackStation(val id: String, val name: String)

enum class PlaybackPhase { Idle, Connecting, Buffering, Playing, Paused, Stopping, Error }

enum class StreamTransport { Http, Https }

enum class PlaybackSuppression { AudioFocus, OutputRoute }

data class PlaybackMetadata(val title: String)

data class PlaybackFailure(
    val kind: Kind,
    val httpStatus: Int? = null,
    val retryAfterMillis: Long? = null,
    val lastFailure: Kind? = null,
) {
    enum class Kind {
        InvalidUrl, UnsupportedScheme, ProhibitedDestination, DnsFailure, ConnectionFailure,
        TlsTrust, TlsHostname, RedirectPolicy, RateLimited, HttpFailure, PreparationTimeout,
        ReadInactivity, StreamEnded, UnsupportedMedia, DecoderFailure, RetryExhausted, Released,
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
)
