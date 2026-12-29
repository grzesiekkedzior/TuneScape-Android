package io.github.grzesiekkedzior.tunescape.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.ResolverFailure
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamDnsException
import io.github.grzesiekkedzior.tunescape.playback.stream.STREAM_DNS_ANSWER_LIMIT
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamException
import io.github.grzesiekkedzior.tunescape.playback.stream.ValidatingDns
import io.github.grzesiekkedzior.tunescape.playback.stream.streamResolverWorkers
import java.io.IOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressiveFailureTest {
    @Test
    fun sourceAndDecoderFailuresKeepTheirCategoryAndSafeCode() {
        val cases = listOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED to Kind.UnsupportedMedia,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED to Kind.InvalidMedia,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED to Kind.InvalidPlaylist,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED to Kind.UnsupportedProtocol,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES to Kind.DecoderFailure,
        )
        for ((code, kind) in cases) {
            val error = FixturePlaybackException(code)
            assertEquals(PlaybackFailure(kind, media3ErrorCode = code), classifyPlaybackFailure(IOException(error)))
        }
        val parserFailure = ParserException.createForMalformedContainer("private body", null)
        assertEquals(Kind.InvalidMedia, classifyPlaybackFailure(IOException(parserFailure)).kind)
    }

    @Test
    fun networkFailuresDistinguishDnsTlsTimeoutAndOrdinaryConnection() {
        val cases = listOf(
            UnknownHostException("private host") to Kind.DnsFailure,
            SSLPeerUnverifiedException("private certificate") to Kind.TlsHostname,
            SSLHandshakeException("private TLS details") to Kind.TlsTrust,
            SocketTimeoutException("private request") to Kind.ConnectionTimeout,
            IOException("private request") to Kind.ConnectionFailure,
            StreamException(Kind.PreparationTimeout) to Kind.PreparationTimeout,
            StreamException(Kind.ProhibitedDestination) to Kind.ProhibitedDestination,
        )
        for ((error, kind) in cases) {
            val result = classifyPlaybackFailure(IOException(error))
            assertEquals(kind, result.kind)
            assertFalse(result.toString().contains("private"))
        }
    }

    @Test
    fun retryableHttpAndDnsDetailsDoNotExposeResponses() {
        val cases = listOf(404 to Kind.StationUnavailable, 410 to Kind.StationUnavailable,
            429 to Kind.RateLimited, 503 to Kind.HttpFailure)
        for ((code, kind) in cases) {
            assertEquals(kind, httpFailureKind(code))
            val typed = PlaybackFailure(kind, httpStatus = code, retryAfterMillis = 2_000)
            assertEquals(typed, classifyPlaybackFailure(IOException(StreamException(typed))))
        }
        val cause = PlaybackFailure(Kind.DnsFailure, resolverFailure = ResolverFailure.Timeout)
        val error = FixturePlaybackException(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            StreamDnsException(cause))
        val result = classifyPlaybackFailure(error)
        assertEquals(cause.copy(media3ErrorCode = 2001), result)
    }

    @Test
    fun dnsReasonsDistinguishUnknownHostTemporaryInvalidAndMixedAnswers() {
        val routes = listOf(
            ResolverFailure.UnknownHost to { throw UnknownHostException("private host") },
            ResolverFailure.Failed to { throw IllegalStateException("private network") },
            ResolverFailure.UnusableAnswer to { emptyList() },
            ResolverFailure.RejectedAddress to {
                listOf(InetAddress.getByName("8.8.8.8"), InetAddress.getLoopbackAddress())
            },
        )
        for ((reason, lookup) in routes) {
            val workers = streamResolverWorkers()
            try {
                ValidatingDns(workers, { lookup() }).use { dns ->
                    val failure = assertThrows(StreamDnsException::class.java) { dns.lookup("radio.audit.test") }.failure
                    assertEquals(reason, failure.resolverFailure)
                    assertEquals(if (reason == ResolverFailure.RejectedAddress) Kind.ProhibitedDestination
                        else Kind.DnsFailure, failure.kind)
                }
            } finally {
                workers.shutdownNow()
            }
        }
        val workers = streamResolverWorkers()
        try {
            val public = listOf(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("2606:4700::1111"))
            ValidatingDns(workers, { public }).use { dns -> assertEquals(public, dns.lookup("radio.audit.test")) }
        } finally {
            workers.shutdownNow()
        }
    }

    @Test
    fun dnsSaturationRejectsWithoutQueuingAndClosedAttemptCannotResolve() {
        val workers = streamResolverWorkers()
        val entered = CountDownLatch(2)
        val release = CountDownLatch(1)
        try {
            repeat(2) { workers.submit { entered.countDown(); release.await() } }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            ValidatingDns(workers, { error("must not resolve") }).use { dns ->
                val busy = assertThrows(StreamDnsException::class.java) { dns.lookup("radio.audit.test") }
                assertEquals(ResolverFailure.Saturated, busy.failure.resolverFailure)
                dns.close()
                val cancelled = assertThrows(StreamDnsException::class.java) { dns.lookup("radio.audit.test") }
                assertEquals(ResolverFailure.Cancelled, cancelled.failure.resolverFailure)
            }
        } finally {
            release.countDown()
            workers.shutdownNow()
        }
    }

    @Test
    fun largePublicStreamAnswerPassesWithBoundedCandidatesAfterCheckingTheWholeAnswer() {
        val public = List(24) { index -> InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(),
            (index + 1).toByte())) }
        val workers = streamResolverWorkers()
        try {
            ValidatingDns(workers, { listOf(public.first()) + public }, answerLimit = STREAM_DNS_ANSWER_LIMIT)
                .use { assertEquals(public.take(16), it.lookup("radio.audit.test")) }
            ValidatingDns(workers, { public + InetAddress.getLoopbackAddress() }, answerLimit = STREAM_DNS_ANSWER_LIMIT)
                .use {
                    val blocked = assertThrows(StreamDnsException::class.java) { it.lookup("radio.audit.test") }
                    assertEquals(Kind.ProhibitedDestination, blocked.failure.kind)
                    assertEquals(ResolverFailure.RejectedAddress, blocked.failure.resolverFailure)
                }
        } finally {
            workers.shutdownNow()
        }
    }

    @Test
    fun oversizedResolverAnswerRemainsBounded() {
        val workers = streamResolverWorkers()
        try {
            val public = InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 1))
            ValidatingDns(workers, { List(STREAM_DNS_ANSWER_LIMIT + 1) { public } },
                answerLimit = STREAM_DNS_ANSWER_LIMIT).use {
                val failure = assertThrows(StreamDnsException::class.java) { it.lookup("radio.audit.test") }
                assertEquals(ResolverFailure.UnusableAnswer, failure.failure.resolverFailure)
            }
        } finally {
            workers.shutdownNow()
        }
    }

    @OptIn(markerClass = [UnstableApi::class])
    private class FixturePlaybackException(code: Int, cause: Throwable? = null) :
        PlaybackException("private query and raw content", cause, code, Bundle.EMPTY, 0)
}
