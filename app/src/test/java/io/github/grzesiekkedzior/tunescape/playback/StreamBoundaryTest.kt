package io.github.grzesiekkedzior.tunescape.playback

import com.google.common.net.InetAddresses
import io.github.grzesiekkedzior.tunescape.data.remote.CatalogSocketFixture
import io.github.grzesiekkedzior.tunescape.data.remote.COUNTRIES
import io.github.grzesiekkedzior.tunescape.data.remote.MIRROR_A
import io.github.grzesiekkedzior.tunescape.data.remote.buildRequest
import io.github.grzesiekkedzior.tunescape.data.remote.enqueueJson
import io.github.grzesiekkedzior.tunescape.data.remote.recorded
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.*
import java.io.IOException
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okhttp3.Dns
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test

class StreamBoundaryTest {
    @Test
    fun acceptsOrdinarySchemesPortsAndSignedQueries() {
        val url = StreamUrlPolicy.parse("http://radio.example.org:8001/channel%2Fname?token=a%2Bb%2f+1&sig=a%3D#section")
        assertEquals(8001, url.port)
        assertEquals("/channel%2Fname", url.encodedPath)
        assertEquals("token=a%2Bb%2f+1&sig=a%3D", url.encodedQuery)
        assertNull(url.fragment)
        assertEquals(1, StreamUrlPolicy.parse("https://8.8.8.8:1/").port)
        assertEquals(65535, StreamUrlPolicy.parse("https://[2606:4700::1234]:65535/").port)
        assertEquals(443, StreamUrlPolicy.parse("https://radio.example.org").port)
    }

    @Test
    fun rejectsMalformedAuthoritiesPortsAndNonPublicLiterals() {
        for (value in listOf(
            "http://radio.example.org:0", "http://radio.example.org:65536", "http://radio.example.org:",
            "http://radio.example.org:-1", "http://u:p@radio.example.org", "/channel", "http:///channel",
            "http://radio.example.org\\private", "http://radio.example.org/?token=%1",
            "http://radio.example.org/ has-space", "http://0x08080808", "http://8.010.8.8",
            "http://8.8.8", "http://[fe80::a%25en0]", "http://radio.example.org/%2e%2e/channel",
        )) assertKind(Kind.InvalidUrl) { StreamUrlPolicy.parse(value) }
        for (host in listOf("localhost", "localhost.", "t.localhost", "t.local", "t.internal", "t.home.arpa",
            "t.lan", "single", "192.168.1.1", "[::ffff:7f00:1]", "[fe80::a]")) {
            assertKind(Kind.ProhibitedDestination) { StreamUrlPolicy.parse("http://$host/") }
        }
        assertKind(Kind.UnsupportedScheme) { StreamUrlPolicy.parse("file:///song") }
    }

    @Test
    fun classifiesNumericBoundariesAndMappedAddresses() {
        val denied = listOf("0.0.0.0", "10.0.0.1", "100.64.0.0", "100.127.255.255", "127.255.255.255",
            "169.254.0.1", "172.16.0.0", "172.31.255.255", "192.168.0.1", "168.63.129.16", "192.0.2.1",
            "198.18.0.0", "203.0.113.1", "224.0.0.1", "255.255.255.255", "::", "::1", "fe80::1",
            "fd00::1", "ff00::1", "2001:db8::1", "2002::1", "64:ff9b::1", "3fff:fff::1")
        for (value in denied) assertFalse(value, PublicAddressPolicy.allows(InetAddresses.forString(value)))
        val allowed = listOf("100.63.255.255", "100.128.0.0", "172.15.255.255", "172.32.0.0",
            "168.63.129.17", "198.20.0.0", "8.8.8.8", "2606:4700::1")
        for (value in allowed) assertTrue(value, PublicAddressPolicy.allows(InetAddresses.forString(value)))
        val raw = ByteArray(16).apply {
            this[10] = -1
            this[11] = -1
            this[12] = 127
            this[15] = 1
        }
        assertFalse(PublicAddressPolicy.allows(Inet6Address.getByAddress(null, raw, -1)))
    }

    @Test
    fun boundedDnsRejectsMixedSetsAndAwakensBlockedOwnerAfterClose() {
        val workers = streamResolverWorkers()
        val entered = CountDownLatch(2)
        val leave = CountDownLatch(1)
        val callers = Executors.newFixedThreadPool(2)
        try {
            val blocked = Dns {
                entered.countDown()
                // Simulate a platform resolver which does not return on task cancellation.
                while (leave.count != 0L) {
                    try {
                        leave.await()
                    } catch (_: InterruptedException) {
                        continue
                    }
                }
                listOf(InetAddresses.forString("8.8.8.8"))
            }
            val first = ValidatingDns(workers, blocked)
            val second = ValidatingDns(workers, blocked)
            val firstResult = callers.submit<Throwable> {
                assertThrows(StreamDnsException::class.java) { first.lookup("radio.audit.test") }
            }
            val secondResult = callers.submit<Throwable> {
                assertThrows(StreamDnsException::class.java) { second.lookup("edge.audit.test") }
            }
            assertTrue(entered.await(3, TimeUnit.SECONDS))
            ValidatingDns(workers, blocked).use {
                assertEquals(Kind.DnsFailure,
                    assertThrows(StreamDnsException::class.java) { it.lookup("third.audit.test") }.failure.kind)
            }
            first.close()
            second.close()
            firstResult.get(1, TimeUnit.SECONDS)
            secondResult.get(1, TimeUnit.SECONDS)
        } finally {
            leave.countDown()
            callers.shutdownNow()
            workers.shutdownNow()
        }
        streamResolverWorkers().let { fresh ->
            try {
                ValidatingDns(fresh, Dns { listOf(InetAddresses.forString("8.8.8.8"), InetAddresses.forString("127.0.0.1")) })
                    .use { assertEquals(Kind.ProhibitedDestination,
                        assertThrows(StreamDnsException::class.java) { it.lookup(RADIO) }.failure.kind) }
            } finally {
                fresh.shutdownNow()
            }
        }
    }

    @Test
    fun badResolvedSocketRoutesFailBeforeDialingRegardlessOfOverload() {
        var attempts = 0
        val factory = GuardedSocketFactory {
            object : CheckedStreamSocket() {
                override fun connectPublic(endpoint: InetSocketAddress, timeout: Int) { attempts++ }
            }
        }
        factory.createSocket().use { socket ->
            assertKind(Kind.ProhibitedDestination) { socket.connect(InetSocketAddress.createUnresolved(RADIO, 8000)) }
            assertKind(Kind.ProhibitedDestination) {
                socket.connect(InetSocketAddress(InetAddresses.forString("192.168.0.1"), 8000), 50)
            }
            socket.connect(InetSocketAddress(InetAddresses.forString("8.8.8.8"), 8000), 50)
        }
        assertKind(Kind.ProhibitedDestination) { factory.createSocket(RADIO, 8000) }
        assertKind(Kind.ProhibitedDestination) { factory.createSocket(InetAddresses.forString("8.8.8.8"), 8000) }
        assertEquals(1, attempts)
    }

    @Test
    fun newAttemptUsesFreshDnsAndRejectsChangedPrivateAnswer() {
        ControlledRadio().use { fixture ->
            val server = fixture.server()
            var resolutions = 0
            fixture.client(dns = Dns {
                if (resolutions++ == 0) listOf(fixture.publicAddress) else listOf(InetAddresses.forString("127.0.0.1"))
            }).use { client ->
                server.enqueue(MockResponse.Builder().body("first").build())
                client.openAttempt {}.use { assertEquals("first", open(it, fixture.url(server, "one"))) }
                client.openAttempt {}.use {
                    val error = assertThrows(IOException::class.java) { open(it, fixture.url(server, "two")) }
                    assertTrue(generateSequence<Throwable>(error) { it.cause }.any {
                        it is StreamDnsException && it.failure.kind == Kind.ProhibitedDestination
                    })
                }
                assertEquals(1, fixture.dialed.size)
                assertEquals(1, server.requestCount)
            }
        }
    }

    @Test
    fun dropsMalformedIcyNumericHeadersWithoutChangingEligibleHeadersOrAudio() {
        ControlledRadio().use { fixture ->
            val server = fixture.server()
            fixture.client().use { client ->
                val samples = listOf(
                    Triple("128", "8192", "128" to "8192"),
                    Triple("2147483647", "fixture value", null to null),
                    Triple("fixture value", "4096", null to "4096"),
                )
                client.openAttempt {}.use { operation ->
                    for ((bitrate, interval, expected) in samples) {
                        server.enqueue(MockResponse.Builder().body("synthetic audio")
                            .addHeader("icy-br", bitrate).addHeader("icy-metaint", interval)
                            .addHeader("icy-name", "Studio broadcast").build())
                        val request = Request.Builder().url(fixture.url(server, "headers")).build()
                        operation.newCall(request).execute().use { response ->
                            assertEquals(expected.first, response.header("icy-br"))
                            assertEquals(expected.second, response.header("icy-metaint"))
                            assertEquals("Studio broadcast", response.header("icy-name"))
                            assertEquals("synthetic audio", response.body.string())
                        }
                    }
                }
                assertEquals(samples.size, server.requestCount)
            }
        }
    }

    @Test
    fun followsThreeRedirectsAndPreservesTlsIdentityWithoutSensitiveHeaders() {
        ControlledRadio().use { fixture ->
            val http = fixture.server()
            val tls = fixture.server(tls = true)
            fixture.client().use { client ->
                val connections = mutableListOf<StreamTransport>()
                client.openAttempt(connections::add).use { operation ->
                    http.enqueue(redirect("/same", 301))
                    http.enqueue(redirect(fixture.url(tls, "upgrade", EDGE), 303))
                    tls.enqueue(redirect("?sig=a%2Bb", 307))
                    tls.enqueue(MockResponse.Builder().body("radio").build())
                    val request = Request.Builder().url(fixture.url(http, "start"))
                        .header("Cookie", "private=1").header("Authorization", "Bearer fixture")
                        .header("Referer", "https://sample.invalid/")
                        .header("Icy-MetaData", "1").build()
                    assertEquals("radio", operation.newCall(request).execute().use { it.body.string() })
                    val requests = listOf(http.recorded(), http.recorded(), tls.recorded(), tls.recorded())
                    assertEquals(listOf("/start", "/same", "/upgrade", "/upgrade"), requests.map { it.url.encodedPath })
                    assertEquals("sig=a%2Bb", requests.last().url.encodedQuery)
                    for (record in requests) {
                        assertNull(record.headers["Cookie"])
                        assertNull(record.headers["Authorization"])
                        assertNull(record.headers["Referer"])
                        assertEquals("1", record.headers["Icy-MetaData"])
                    }
                    assertEquals(listOf(EDGE), requests.last().handshakeServerNames)
                    assertEquals(listOf(StreamTransport.Https), connections)
                    assertEquals(1, fixture.finished.size)
                }
            }
        }
    }

    @Test
    fun rejectsDowngradePrivateAndInvalidRedirectsLoopsAndExcessHops() {
        ControlledRadio().use { fixture ->
            val http = fixture.server()
            val tls = fixture.server(tls = true)
            fixture.client().use { client ->
                client.openAttempt {}.use { operation ->
                    tls.enqueue(redirect(fixture.url(http, "downgrade")))
                    assertKind(Kind.RedirectPolicy) { open(operation, fixture.url(tls, "first")) }
                    assertEquals(0, http.requestCount)
                    http.enqueue(redirect("http://127.0.0.1/next"))
                    assertKind(Kind.ProhibitedDestination) { open(operation, fixture.url(http, "private")) }
                    for (value in listOf("http://u:p@$EDGE/next", "///$EDGE", "%ZZ", "/space here")) {
                        http.enqueue(redirect(value))
                        assertKind(Kind.RedirectPolicy) { open(operation, fixture.url(http, "invalid")) }
                    }
                    http.enqueue(redirect("/cycle"))
                    assertKind(Kind.RedirectPolicy) { open(operation, fixture.url(http, "cycle")) }
                    val before = http.requestCount
                    repeat(4) { http.enqueue(redirect("/hop-$it", 308)) }
                    assertKind(Kind.RedirectPolicy) { open(operation, fixture.url(http, "limit")) }
                    assertEquals(4, http.requestCount - before)
                }
            }
        }
    }

    @Test
    fun stopsOkHttpStatusFollowUpsAndPreservesRateLimiting() {
        ControlledRadio().use { fixture ->
            val server = fixture.server()
            fixture.client().use { client ->
                client.openAttempt {}.use { active ->
                    for ((code, kind) in listOf(503 to Kind.HttpFailure, 421 to Kind.HttpFailure, 429 to Kind.RateLimited)) {
                        server.enqueue(MockResponse.Builder().code(code).addHeader("Retry-After", "0").build())
                        val failure = assertThrows(StreamException::class.java) { open(active, fixture.url(server, "error")) }
                        assertEquals(PlaybackFailure(kind, code, 0), failure.failure)
                    }
                    assertEquals(3, server.requestCount)
                }
            }
        }
    }

    @Test
    fun boundsHeaderWaitAndCancelsPendingCallWithoutFurtherConnections() {
        ControlledRadio().use { fixture ->
            val server = fixture.server()
            fixture.client(StreamNetworkPolicy(headersMillis = 250)).use { client ->
                client.openAttempt {}.use { active ->
                    server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
                    assertKind(Kind.PreparationTimeout) { open(active, fixture.url(server, "stall")) }
                    assertTrue(fixture.canceled.nextEvent().isCanceled())
                    active.close()
                    assertThrows(IOException::class.java) { open(active, fixture.url(server, "closed")) }
                    assertEquals(1, server.requestCount)
                }
            }
        }
    }

    @Test
    fun cancelDuringCheckedTcpConnectClosesThePendingSocket() {
        val entered = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val workers = Executors.newSingleThreadExecutor()
        val policy = StreamNetworkPolicy()
        val socket = object : CheckedStreamSocket() {
            override fun connectPublic(endpoint: InetSocketAddress, timeout: Int) {
                assertEquals(policy.connectMillis.toInt(), timeout)
                entered.countDown()
                check(closed.await(5, TimeUnit.SECONDS)) { "Cancellation did not close the connecting socket" }
                throw SocketException("Fixture socket closed")
            }

            override fun close() {
                closed.countDown()
                super.close()
            }
        }
        try {
            StreamHttpClient(policy, Dns { listOf(InetAddresses.forString("93.184.216.34")) }, GuardedSocketFactory { socket })
                .use { client ->
                    client.openAttempt {}.use { attempt ->
                        val result = workers.submit {
                            assertThrows(IOException::class.java) { open(attempt, "http://radio.audit.test:8000/live") }
                        }
                        assertTrue(entered.await(5, TimeUnit.SECONDS))
                        attempt.close()
                        assertTrue(closed.await(5, TimeUnit.SECONDS))
                        result.get(5, TimeUnit.SECONDS)
                    }
                }
        } finally {
            workers.shutdownNow()
        }
    }

    @Test
    fun dnsTimeoutCancelsTheBlockedLookupBeforeAnyDial() {
        val waiting = CountDownLatch(1)
        val interrupted = CountDownLatch(1)
        val never = CountDownLatch(1)
        val lookup = Dns {
            waiting.countDown()
            try {
                never.await()
            } catch (_: InterruptedException) {
                interrupted.countDown()
                Thread.currentThread().interrupt()
            }
            emptyList()
        }
        val sockets = GuardedSocketFactory { error("No socket should be created before DNS succeeds") }
        try {
            StreamHttpClient(StreamNetworkPolicy(dnsMillis = 1_000), lookup, sockets).use { client ->
                client.openAttempt {}.use { attempt ->
                    val failure = assertThrows(StreamDnsException::class.java) {
                        open(attempt, "http://radio.audit.test:8000/live")
                    }
                    assertEquals(Kind.DnsFailure, failure.failure.kind)
                    assertEquals(PlaybackFailure.ResolverFailure.Timeout, failure.failure.resolverFailure)
                    assertEquals(0L, waiting.count)
                    assertTrue(interrupted.await(5, TimeUnit.SECONDS))
                }
            }
        } finally {
            never.countDown()
        }
    }

    @Test
    fun retryAfterHeaderIsCappedForDisplayWithoutOmittingTheStatus() {
        ControlledRadio().use { fixture ->
            val server = fixture.server()
            server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "120").build())
            fixture.client().use { client ->
                client.openAttempt {}.use { attempt ->
                    val thrown = assertThrows(StreamException::class.java) { open(attempt, fixture.url(server, "busy")) }
                    assertEquals(PlaybackFailure(Kind.HttpFailure, 503, 60_000), thrown.failure)
                    assertEquals(1, server.requestCount)
                }
            }
        }
    }

    @Test
    fun releaseDoesNotAffectCatalogAndCatalogCannotUseStreamingHosts() = runBlocking<Unit> {
        CatalogSocketFixture().use { catalog ->
            val mirror = catalog.server(MIRROR_A)
            val api = catalog.api(MIRROR_A)
            assertThrows(IllegalArgumentException::class.java) {
                buildRequest("radio.audit.test", COUNTRIES, emptyList(), "TuneScape/test")
            }
            assertThrows(IllegalArgumentException::class.java) {
                buildRequest("http://$MIRROR_A", COUNTRIES, emptyList(), "TuneScape/test")
            }
            ControlledRadio().use { fixture ->
                val stream = fixture.server()
                fixture.client().use { client ->
                    stream.enqueue(MockResponse.Builder().body("stream").build())
                    client.openAttempt {}.use { assertEquals("stream", open(it, fixture.url(stream, "audio"))) }
                }
                mirror.enqueue(redirect(fixture.url(stream, "unexpected")))
                assertThrows(io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException::class.java) {
                    runBlocking { api.get(COUNTRIES, maxResponseBytes = 10) }
                }
                assertEquals(1, stream.requestCount)
                assertTrue(mirror.recorded().url.isHttps)
                mirror.enqueueJson()
                assertArrayEquals("[]".encodeToByteArray(), api.get(COUNTRIES, maxResponseBytes = 10))
                assertTrue(mirror.recorded().url.isHttps)
            }
        }
    }

    private fun open(active: StreamCalls, url: String): String =
        active.newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }

    private fun assertKind(kind: Kind, run: () -> Any?) {
        assertEquals(kind, assertThrows(StreamException::class.java) { run() }.failure.kind)
    }
}
