package io.github.grzesiekkedzior.tunescape.data.remote

import java.io.IOException
import kotlin.time.Duration

/**
 * An internal failure with a fixed message. Diagnostic causes can contain transport details and
 * should stay inside the data layer.
 */
internal class RadioBrowserNetworkException(
    val kind: Kind,
    val statusCode: Int? = null,
    val retryAfter: Duration? = null,
    cause: Throwable? = null,
    internal val retryable: Boolean = false,
) : IOException(kind.description, cause) {
    enum class Kind(val description: String) {
        DISCOVERY("Radio Browser server discovery failed."),
        CONNECTION("A Radio Browser connection failed."),
        TIMEOUT("A Radio Browser mirror timed out."),
        DEADLINE("The Radio Browser request deadline elapsed."),
        TLS("The Radio Browser TLS connection failed."),
        HTTP("A Radio Browser server returned an unexpected HTTP status."),
        RATE_LIMITED("A Radio Browser server rate-limited the request."),
        RESPONSE_TOO_LARGE("The Radio Browser response exceeded its byte limit."),
        INVALID_RESPONSE("The Radio Browser transport response was invalid."),
        MIRRORS_EXHAUSTED("The available Radio Browser mirror attempts were exhausted."),
    }
}
