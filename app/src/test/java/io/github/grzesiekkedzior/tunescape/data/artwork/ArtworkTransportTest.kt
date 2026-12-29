package io.github.grzesiekkedzior.tunescape.data.artwork

import io.github.grzesiekkedzior.tunescape.playback.stream.CheckedStreamSocket
import io.github.grzesiekkedzior.tunescape.playback.stream.GuardedSocketFactory
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.Dns
import okhttp3.Protocol
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import okio.GzipSink
import okio.buffer
import org.junit.Assert.*
import org.junit.Test

class ArtworkTransportTest {
    @Test
    fun acceptsOnlyValidatedHttpsArtwork() {
        assertNotNull(artworkUrl("https://radio.example/logo.png?variant=blue"))
        for (invalid in listOf(
            null, "", "https://", "ftp://radio.example/icon", "http://radio.example/icon",
            "https://name:password@radio.example/icon", "https://192.168.1.2/icon",
            "https://[fd00::1]/icon", "https://127.0.0.1/icon", "https://169.254.1.2/icon",
            "https://[fe80::1]/icon", "https://100.64.0.5/icon", "https://studio.local/icon",
            "https://127.1/icon", "https://radio.example/" + "a".repeat(8192),
        )) assertNull(artworkUrl(invalid))
    }

    @Test
    fun rejectsDowngradeForbiddenRedirectsLoopsAndFourthRedirect() = runBlocking {
        val initial = checkNotNull(artworkUrl("https://radio.example/icon"))
        for (redirect in listOf("http://radio.example/icon", "https://local.home.arpa/icon", "/icon")) {
            var requests = 0
            assertEquals(ArtworkFailure.Policy, failure {
                followArtwork(initial) { requests++; ArtworkResponse.Redirect(redirect) }
            }.reason)
            assertEquals(1, requests)
        }
        var requests = 0
        assertEquals(ArtworkFailure.Policy, failure {
            followArtwork(initial) { requests++; ArtworkResponse.Redirect("/image-$requests") }
        }.reason)
        assertEquals(4, requests)
    }

    @Test
    fun verifiesAllDnsAnswersAndKeepsResolvedRouteForTheSocket() = runBlocking {
        Fixture().use { fixture ->
            val sockets = AtomicInteger()
            val client = fixture.client(lookup = Dns { listOf(fixture.public, fixture.local) }, onSocket = {
                sockets.incrementAndGet()
            })
            assertEquals(ArtworkFailure.Policy, failure { fixture.fetch(client) }.reason)
            assertEquals(0, sockets.get())
            val lookups = AtomicInteger()
            val resolved = fixture.client(lookup = Dns {
                assertEquals(1, lookups.incrementAndGet())
                listOf(fixture.public)
            }, onSocket = { assertEquals(fixture.public, it.address) })
            fixture.server.enqueue(MockResponse.Builder().body("raster bytes").build())
            assertEquals("raster bytes", fixture.fetch(resolved).bytes.decodeToString())
            assertEquals(1, lookups.get())
        }
    }

    @Test
    fun keepsStandardCertificateAndHostnameChecks() = runBlocking {
        Fixture().use { fixture ->
            assertEquals(ArtworkFailure.Network, failure { fixture.fetch(fixture.client(trusted = false)) }.reason)
            assertEquals(0, fixture.server.requestCount)
        }
        Fixture(certificateName = "other.example").use { fixture ->
            assertEquals(ArtworkFailure.Network, failure { fixture.fetch(fixture.client()) }.reason)
            assertEquals(0, fixture.server.requestCount)
        }
    }

    @Test
    fun followsRelativeHttpsWithoutSendingCookiesOrReferrer() = runBlocking {
        Fixture().use { fixture ->
            fixture.server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "/next")
                .addHeader("Set-Cookie", "fixture=sample").build())
            fixture.server.enqueue(MockResponse.Builder().body("raster bytes").build())
            fixture.fetch(fixture.client())
            assertEquals(2, fixture.server.requestCount)
            val first = checkNotNull(fixture.server.takeRequest(1, TimeUnit.SECONDS))
            val second = checkNotNull(fixture.server.takeRequest(1, TimeUnit.SECONDS))
            assertEquals("/icon", first.url.encodedPath)
            assertEquals("/next", second.url.encodedPath)
            for (name in listOf("Referer", "Cookie", "Authorization", "Proxy-Authorization")) {
                assertNull(first.headers[name])
                assertNull(second.headers[name])
            }
        }
    }

    @Test
    fun appliesLimitToDecompressedBytesAndDoesNotRetryHttpErrors() = runBlocking {
        Fixture().use { fixture ->
            val compressed = Buffer()
            GzipSink(compressed).buffer().use { it.write(ByteArray(MAX_ARTWORK_BODY + 2)) }
            fixture.server.enqueue(MockResponse.Builder().addHeader("Content-Encoding", "gzip").body(compressed).build())
            val consumed = AtomicInteger()
            val client = fixture.client()
            val url = checkNotNull(artworkUrl("https://radio.example/icon"))
            assertEquals(ArtworkFailure.Image, failure {
                client.fetch(url, {}, { consumed.addAndGet(it.toInt()) })
            }.reason)
            assertEquals(MAX_ARTWORK_BODY + 1, consumed.get())
            fixture.server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "0").build())
            assertEquals(503, failure { fixture.fetch(client) }.status)
            assertEquals(2, fixture.server.requestCount)
        }
    }

    @Test
    fun deadlineAndCancellationReleaseStalledCalls() = runBlocking {
        Fixture().use { fixture ->
            fixture.server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            assertEquals(ArtworkFailure.Timeout, failure { fixture.fetch(fixture.client(deadline = 700)) }.reason)
        }
        Fixture().use { fixture ->
            val entered = CountDownLatch(1)
            val released = CountDownLatch(1)
            val client = fixture.client(lookup = Dns {
                entered.countDown()
                try {
                    CountDownLatch(1).await()
                    emptyList()
                } finally {
                    released.countDown()
                }
            })
            val job = launch { fixture.fetch(client) }
            assertTrue(withContext(Dispatchers.IO) { entered.await(3, TimeUnit.SECONDS) })
            job.cancel()
            withTimeout(3_000) { job.join() }
            assertTrue(released.await(2, TimeUnit.SECONDS))
            assertEquals(0, fixture.server.requestCount)
        }
        Fixture().use { fixture ->
            val client = fixture.client(deadline = 4_000)
            fixture.server.enqueue(MockResponse.Builder().body("image data")
                .onResponseBody(SocketEffect.Stall).build())
            val job = launch { fixture.fetch(client) }
            assertNotNull(withContext(Dispatchers.IO) { fixture.server.takeRequest(3, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            fixture.server.enqueue(MockResponse.Builder().body("next image").build())
            assertEquals("next image", fixture.fetch(client).bytes.decodeToString())
        }
    }

    private suspend fun failure(block: suspend () -> Any): ArtworkException {
        try {
            block()
        } catch (failure: ArtworkException) {
            return failure
        }
        error("Expected artwork failure")
    }

    private class Fixture(certificateName: String = "radio.example") : AutoCloseable {
        // The socket override routes only the synthetic checked address to this fixture.
        val public = InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
        val local = InetAddress.getLoopbackAddress()
        private val leaf = HeldCertificate.Builder().addSubjectAlternativeName(certificateName).build()
        private val trust = HandshakeCertificates.Builder().addTrustedCertificate(leaf.certificate).build()
        val server = MockWebServer().apply {
            protocols = listOf(Protocol.HTTP_1_1)
            useHttps(HandshakeCertificates.Builder().heldCertificate(leaf).build().sslSocketFactory())
            start(local, 0)
        }

        fun client(
            deadline: Long = 4_000,
            lookup: Dns = Dns { listOf(public) },
            trusted: Boolean = true,
            onSocket: (InetSocketAddress) -> Unit = {},
        ) = ArtworkHttpClient(deadline, lookup, GuardedSocketFactory {
            object : CheckedStreamSocket() {
                override fun connectPublic(endpoint: InetSocketAddress, timeout: Int) {
                    assertEquals(public, endpoint.address)
                    onSocket(endpoint)
                    super.connectPublic(InetSocketAddress(local, server.port), timeout)
                }
            }
        }, if (trusted) trust.sslSocketFactory() to trust.trustManager else null)

        suspend fun fetch(client: ArtworkHttpClient) =
            client.fetch(checkNotNull(artworkUrl("https://radio.example/icon")), {}, {})

        override fun close() = server.close()
    }
}
