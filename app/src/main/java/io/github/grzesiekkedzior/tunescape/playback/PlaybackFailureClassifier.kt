package io.github.grzesiekkedzior.tunescape.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.ResolverFailure
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamDnsException
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException

@OptIn(markerClass = [UnstableApi::class])
internal fun classifyPlaybackFailure(error: Throwable): PlaybackFailure {
    val causes = generateSequence(error) { it.cause?.takeUnless { cause -> cause === it } }.take(12).toList()
    val code = causes.filterIsInstance<PlaybackException>().firstOrNull()?.errorCode
        ?: causes.filterIsInstance<HttpDataSource.HttpDataSourceException>().firstOrNull()?.reason
    val typed = causes.firstNotNullOfOrNull {
        when (it) {
            is StreamException -> it.failure
            is StreamDnsException -> it.failure
            else -> null
        }
    }
    if (typed != null) return typed.copy(media3ErrorCode = code)

    val response = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
    if (response != null) {
        return PlaybackFailure(httpFailureKind(response.responseCode), response.responseCode, media3ErrorCode = code)
    }
    if (causes.any { it is SSLPeerUnverifiedException }) {
        return PlaybackFailure(Kind.TlsHostname, media3ErrorCode = code)
    }
    if (causes.any { it is SSLException || it is CertificateException }) {
        return PlaybackFailure(Kind.TlsTrust, media3ErrorCode = code)
    }
    if (causes.any { it is UnknownHostException }) {
        return PlaybackFailure(Kind.DnsFailure, media3ErrorCode = code, resolverFailure = ResolverFailure.UnknownHost)
    }

    val parser = causes.filterIsInstance<ParserException>().firstOrNull()
    val kind = when {
        code == PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> Kind.ProhibitedDestination
        causes.any { it is SocketTimeoutException } ||
            code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            if (causes.any { it is HttpDataSource.HttpDataSourceException &&
                    it.type == HttpDataSource.HttpDataSourceException.TYPE_READ }) Kind.ReadInactivity
            else Kind.ConnectionTimeout
        parser is UnrecognizedInputFormatException -> Kind.UnsupportedMedia
        parser?.contentIsMalformed == true ->
            if (parser.dataType == C.DATA_TYPE_MANIFEST) Kind.InvalidPlaylist else Kind.InvalidMedia
        code == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> Kind.InvalidPlaylist
        code == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> Kind.UnsupportedProtocol
        code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> Kind.InvalidMedia
        parser != null || code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            code == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> Kind.UnsupportedMedia
        code != null && (code in 4000..4999 || code in 5000..5999) -> Kind.DecoderFailure
        else -> Kind.ConnectionFailure
    }
    return PlaybackFailure(kind, media3ErrorCode = code)
}

internal fun httpFailureKind(status: Int): Kind = when (status) {
    404, 410 -> Kind.StationUnavailable
    429 -> Kind.RateLimited
    else -> Kind.HttpFailure
}
