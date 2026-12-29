package io.github.grzesiekkedzior.tunescape.playback.stream

import com.google.common.net.InetAddresses
import io.github.grzesiekkedzior.tunescape.data.mapper.validatedCatalogUrl
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal class StreamException(val failure: PlaybackFailure) : IOException(failure.kind.name) {
    constructor(kind: Kind) : this(PlaybackFailure(kind))
}

internal object StreamUrlPolicy {
    private val localSuffixes = listOf(".localhost", ".local", ".internal", ".home.arpa", ".lan")
    private const val MAX_LOCATION_LENGTH = 8_192

    fun parse(raw: String): HttpUrl {
        val uri = uri(raw) ?: throw StreamException(Kind.InvalidUrl)
        val scheme = uri.scheme ?: throw StreamException(Kind.InvalidUrl)
        if (!scheme.equals("http", true) && !scheme.equals("https", true)) {
            throw StreamException(Kind.UnsupportedScheme)
        }
        if (validatedCatalogUrl(raw) == null) throw StreamException(Kind.InvalidUrl)
        val url = raw.substringBefore('#').toHttpUrlOrNull() ?: throw StreamException(Kind.InvalidUrl)
        // Do not silently normalize signed ASCII paths or reinterpret encoded dot segments.
        val path = uri.rawPath
        if (path.isNotEmpty() && path.all { it in '!'..'~' } && path != url.encodedPath) {
            throw StreamException(Kind.InvalidUrl)
        }
        val host = url.host.removeSuffix(".")
        val literal = literalAddress(host)
        if (literal != null) {
            if (!PublicAddressPolicy.allows(literal)) throw StreamException(Kind.ProhibitedDestination)
        } else if ('.' !in host || localSuffixes.any(host::endsWith)) {
            throw StreamException(Kind.ProhibitedDestination)
        }
        return url
    }

    fun redirect(source: HttpUrl, location: String?): HttpUrl = resolve(source, location, Kind.RedirectPolicy)

    fun reference(source: HttpUrl, location: String): HttpUrl = resolve(source, location, Kind.InvalidPlaylist)

    private fun resolve(source: HttpUrl, location: String?, invalid: Kind): HttpUrl {
        if (location.isNullOrEmpty() || location.length > MAX_LOCATION_LENGTH) {
            throw StreamException(invalid)
        }
        val relative = uri(location) ?: throw StreamException(invalid)
        if ((location.startsWith("//") && relative.rawAuthority == null) || relative.rawUserInfo != null) {
            throw StreamException(invalid)
        }
        // URI.resolve resolves query-only references against the containing directory on Java.
        val resolved = if (location.startsWith('?')) {
            source.toString().substringBefore('?') + location
        } else {
            source.toUri().resolve(relative).toString()
        }
        val target = try {
            parse(resolved)
        } catch (failure: StreamException) {
            if (failure.failure.kind == Kind.ProhibitedDestination) throw failure
            if (invalid == Kind.InvalidPlaylist && failure.failure.kind == Kind.UnsupportedScheme) throw failure
            throw StreamException(invalid)
        }
        if (source.isHttps && !target.isHttps) throw StreamException(Kind.RedirectPolicy)
        return target
    }

    private fun uri(value: String): URI? {
        if (value.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
        return try {
            URI(value)
        } catch (_: URISyntaxException) {
            null
        }
    }
}

internal fun literalAddress(host: String) =
    if (InetAddresses.isInetAddress(host)) InetAddresses.forString(host) else null
