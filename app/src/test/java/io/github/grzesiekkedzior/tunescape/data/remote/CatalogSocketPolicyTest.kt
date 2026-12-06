package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okhttp3.Protocol
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSocketPolicyTest {
    @Test
    fun redirectCodesAreTerminalOnEveryControlledDestination() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val primary = fixture.server(MIRROR_A)
            val mirror = fixture.server(MIRROR_B)
            val unrelated = fixture.server("other.invalid")
            val api = fixture.api(MIRROR_A, MIRROR_B)
            val targets = listOf("https://$MIRROR_B$STATIONS", "https://other.invalid$STATIONS", "http://$MIRROR_B$STATIONS")
            for (code in listOf(301, 302, 303, 307, 308)) {
                for (target in targets) {
                    primary.enqueue(status(code, "Location" to target))
                    val failure = catalogFailure<RadioBrowserNetworkException> { api.get(STATIONS, maxResponseBytes = 1024) }
                    assertEquals(Kind.HTTP, failure.kind)
                    assertEquals(code, failure.statusCode)
                }
            }
            assertEquals(15, primary.requestCount)
            assertEquals(15, fixture.calls.size)
            assertEquals(0, mirror.requestCount)
            assertEquals(0, unrelated.requestCount)
            assertTrue(fixture.acquisitions.all { it.host == MIRROR_A })
        }
    }

    @Test
    fun terminalStatusesAndRateLimitHintsSurviveAndNeverSwitchMirrors() = runBlocking {
        CatalogSocketFixture(wallTimeMillis = { 1_700_000_000_000L }).use { fixture ->
            val primary = fixture.server(MIRROR_A)
            val next = fixture.server(MIRROR_B)
            val api = fixture.api(MIRROR_A, MIRROR_B)
            val ordinary = listOf(400, 401, 403, 404, 421)
            for (code in ordinary) {
                primary.enqueue(status(code))
                val failure = catalogFailure<RadioBrowserNetworkException> { api.get(COUNTRIES, maxResponseBytes = 1024) }
                assertEquals(Kind.HTTP, failure.kind)
                assertEquals(code, failure.statusCode)
            }
            val hints = listOf(
                null to null, "4" to 4.seconds, "Tue, 14 Nov 2023 22:13:25 GMT" to 5.seconds,
                "invalid" to null, "9999999999999999999999999" to Duration.INFINITE,
            )
            for ((header, expected) in hints) {
                primary.enqueue(if (header == null) status(429) else status(429, "Retry-After" to header))
                val failure = catalogFailure<RadioBrowserNetworkException> { api.get(COUNTRIES, maxResponseBytes = 1024) }
                assertEquals(Kind.RATE_LIMITED, failure.kind)
                assertEquals(429, failure.statusCode)
                assertEquals(expected, failure.retryAfter)
            }
            assertEquals(ordinary.size + hints.size, primary.requestCount)
            assertEquals(0, next.requestCount)
        }
    }

    @Test
    fun retryableStatusesAndZeroOrMalformedHintsUseOneRequestPerMirror() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val first = fixture.server(MIRROR_A)
            val second = fixture.server(MIRROR_B)
            val api = fixture.api(MIRROR_A, MIRROR_B)
            val statuses = listOf(status(408), status(500), status(502), status(503), status(504),
                status(503, "Retry-After" to "0"), status(503, "Retry-After" to "bad"))
            for (response in statuses) {
                first.enqueue(response)
                second.enqueueJson()
                assertEquals("[]", api.get(STATIONS, maxResponseBytes = 1024).decodeToString())
                first.recorded()
                second.recorded()
            }
            assertEquals(statuses.size, first.requestCount)
            assertEquals(statuses.size, second.requestCount)
            assertEquals((0 until statuses.size).flatMap { listOf(MIRROR_A, MIRROR_B) }, fixture.calls.map { it.request().url.host })
        }
    }

    @Test
    fun positiveRetryHintConsumesRealTimeAndOverBudgetHintsAreTerminal() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val first = fixture.server(MIRROR_A)
            val second = fixture.server(MIRROR_B)
            val api = fixture.api(MIRROR_A, MIRROR_B)
            first.enqueue(status(503, "Retry-After" to "1"))
            second.enqueueJson()
            val delayed = TimeSource.Monotonic.markNow()
            api.get(COUNTRIES, maxResponseBytes = 1024)
            assertTrue("Retry delay was shorter than expected", delayed.elapsedNow() >= 900.milliseconds)
            assertTrue("Retry delay was excessive", delayed.elapsedNow() < 7.seconds)
            println("HTTP 503 with Retry-After=1: " + delayed.elapsedNow().inWholeMilliseconds + " ms")

            for (hint in listOf("14", "999999999999999999999999")) {
                first.enqueue(status(503, "Retry-After" to hint))
                val failure = catalogFailure<RadioBrowserNetworkException> { api.get(COUNTRIES, maxResponseBytes = 1024) }
                assertEquals(503, failure.statusCode)
                assertTrue(checkNotNull(failure.retryAfter) >= 14.seconds)
            }
            assertEquals(3, first.requestCount)
            assertEquals(1, second.requestCount)
        }
    }

    @Test
    fun triesThreeDistinctMirrorsAtMostAndCanSucceedOnTheThird() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val first = fixture.server(MIRROR_A)
            val second = fixture.server(MIRROR_B)
            val third = fixture.server(MIRROR_C)
            val fourth = fixture.server(MIRROR_D)
            val api = fixture.api("$MIRROR_A.", MIRROR_A.uppercase(), "unrelated.invalid", MIRROR_B, MIRROR_C, MIRROR_D)
            first.enqueue(status(500))
            second.enqueue(status(502))
            third.enqueueJson()
            assertEquals("[]", api.get(STATIONS, maxResponseBytes = 1024).decodeToString())
            assertEquals(listOf(MIRROR_A, MIRROR_B, MIRROR_C), fixture.calls.map { it.request().url.host })
            first.enqueue(status(500))
            second.enqueue(status(502))
            third.enqueue(status(504))
            val failure = catalogFailure<RadioBrowserNetworkException> { api.get(STATIONS, maxResponseBytes = 1024) }
            assertEquals(Kind.MIRRORS_EXHAUSTED, failure.kind)
            assertEquals(504, (failure.cause as RadioBrowserNetworkException).statusCode)
            assertEquals(0, fourth.requestCount)
            assertEquals(listOf(MIRROR_A, MIRROR_B, MIRROR_C, MIRROR_A, MIRROR_B, MIRROR_C),
                fixture.calls.map { it.request().url.host })
        }
    }

    @Test
    fun refusedLoopbackConnectionAndControlledMirrorDnsFailureAllowFailover() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val refused = ServerSocket(0, 1, java.net.InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))).use { it.localPort }
            fixture.route(refused, MIRROR_A)
            val good = fixture.server(MIRROR_C)
            good.enqueueJson()
            val api = fixture.api(MIRROR_A, MIRROR_B, MIRROR_C)
            assertEquals("[]", api.get(COUNTRIES, maxResponseBytes = 1024).decodeToString())
            assertEquals(listOf(MIRROR_A, MIRROR_B, MIRROR_C), fixture.calls.map { it.request().url.host })
            assertEquals(1, good.requestCount)
        }
    }

    @Test
    fun tcpResetAfterATrustedHandshakeAllowsFailover() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val address = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            ServerSocket(0, 1, address).use { listener ->
                listener.soTimeout = 5_000
                fixture.route(listener.localPort, MIRROR_A)
                val reset = launch(Dispatchers.IO) {
                    listener.accept().use { tcp ->
                        tcp.soTimeout = 5_000
                        val factory = fixture.credentials(listOf(MIRROR_A)).sslSocketFactory()
                        val tls = factory.createSocket(tcp, MIRROR_A, listener.localPort, false) as SSLSocket
                        tls.use {
                            it.useClientMode = false
                            it.startHandshake()
                            val reader = it.inputStream.bufferedReader(Charsets.US_ASCII)
                            check(reader.readLine().startsWith("GET "))
                            while (reader.readLine()?.isNotEmpty() == true) {
                                // The local fixture has no request body.
                            }
                            // An abortive TCP close simulates a reset instead of a TLS close-notify.
                            tcp.setSoLinger(true, 0)
                            tcp.close()
                        }
                    }
                }
                val replacement = fixture.server(MIRROR_B)
                replacement.enqueueJson()
                assertEquals("[]", fixture.api(MIRROR_A, MIRROR_B)
                    .get(COUNTRIES, maxResponseBytes = 1024).decodeToString())
                reset.join()
                assertEquals(listOf(MIRROR_A, MIRROR_B), fixture.calls.map { it.request().url.host })
                assertEquals(1, replacement.requestCount)
            }
        }
    }

    @Test
    fun rejectsExpiredLeafAndIncompleteCertificateChain() = runBlocking {
        for (missingChain in listOf(false, true)) {
            CatalogSocketFixture().use { fixture ->
                fixture.server(MIRROR_A, expired = !missingChain, missingIntermediate = missingChain)
                val next = fixture.server(MIRROR_B)
                val api = fixture.api(MIRROR_A, MIRROR_B)
                assertEquals(Kind.TLS,
                    catalogFailure<RadioBrowserNetworkException> { api.get(STATIONS, maxResponseBytes = 1024) }.kind)
                assertEquals(1, fixture.calls.size)
                assertEquals(0, next.requestCount)
            }
        }
    }

    @Test
    fun observesRealHttp2CoalescingBeforeTerminal421AndApplication503Failover() = runBlocking {
        CatalogSocketFixture(protocols = listOf(Protocol.HTTP_2, Protocol.HTTP_1_1)).use { fixture ->
            val first = fixture.server(MIRROR_A, MIRROR_B)
            val next = fixture.server(MIRROR_C)
            first.enqueueJson()
            fixture.api(MIRROR_A).get(COUNTRIES, maxResponseBytes = 1024)
            first.enqueue(status(421))
            val api = fixture.api(MIRROR_B, MIRROR_C)
            val failure = catalogFailure<RadioBrowserNetworkException> { api.get(COUNTRIES, maxResponseBytes = 1024) }
            assertEquals(Kind.HTTP, failure.kind)
            assertEquals(421, failure.statusCode)
            val used = fixture.acquisitions.last()
            assertEquals(MIRROR_B, used.host)
            assertEquals(MIRROR_A, used.routeHost)
            assertSame(fixture.acquisitions.first().connection, used.connection)
            assertEquals(Protocol.HTTP_2, used.connection.protocol())
            assertEquals(2, first.requestCount)
            assertEquals(0, next.requestCount)
            val original = first.recorded()
            val coalesced = first.recorded()
            assertEquals(original.connectionIndex, coalesced.connectionIndex)

            first.enqueue(status(503, "Retry-After" to "0"))
            next.enqueueJson()
            api.get(COUNTRIES, maxResponseBytes = 1024)
            assertEquals(3, first.requestCount)
            assertEquals(1, next.requestCount)
            assertEquals(listOf(MIRROR_A, MIRROR_B, MIRROR_B, MIRROR_C), fixture.calls.map { it.request().url.host })
        }
    }

    @Test
    fun handlesChunkedTruncatedEmptyAndCorruptGzipBodiesAndCanReconnect() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val first = fixture.server(MIRROR_A)
            val next = fixture.server(MIRROR_B)
            val api = fixture.api(MIRROR_A, MIRROR_B)
            first.enqueue(MockResponse.Builder().chunkedBody("[] ", 1).build())
            assertEquals("[] ", api.get(STATIONS, maxResponseBytes = 1024).decodeToString())
            val before = first.recorded()

            val bad = listOf(
                MockResponse.Builder().body("[]").setHeader("Content-Length", "50")
                    .onResponseEnd(SocketEffect.CloseSocket()).build(),
                MockResponse.Builder().body("").build(),
                MockResponse.Builder().body("broken gzip").addHeader("Content-Encoding", "gzip").build(),
                MockResponse.Builder().body(Buffer().writeUtf8("[]".padEnd(4096)))
                    .onResponseBody(SocketEffect.CloseSocket()).build(),
            )
            for (response in bad) {
                first.enqueue(response)
                val failure = catalogFailure<RadioBrowserNetworkException> { api.get(STATIONS, maxResponseBytes = 8192) }
                assertEquals(Kind.INVALID_RESPONSE, failure.kind)
            }
            first.enqueueJson()
            assertEquals("[]", api.get(STATIONS, maxResponseBytes = 1024).decodeToString())
            repeat(4) { first.recorded() }
            val after = first.recorded()
            assertNotEquals(before.connectionIndex, after.connectionIndex)
            repeat(6) { assertNotNull(fixture.endedCalls.poll(5, TimeUnit.SECONDS)) }
            assertEquals(0, next.requestCount)
        }
    }

    @Test
    fun enforcesUncompressedBoundsOnBothEndpoints() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            val next = fixture.server(MIRROR_B)
            val api = fixture.api(MIRROR_A, MIRROR_B)
            for ((endpoint, cap) in listOf(
                COUNTRIES to RadioBrowserApiClient.COUNTRY_RESPONSE_LIMIT,
                STATIONS to RadioBrowserApiClient.STATION_RESPONSE_LIMIT,
            )) {
                for (bytes in listOf(cap - 1, cap, cap + 1)) {
                    server.enqueueJson("[]" + " ".repeat(bytes - 2))
                    if (bytes <= cap) {
                        assertEquals(bytes, api.get(endpoint, maxResponseBytes = cap).size)
                    } else {
                        assertEquals(Kind.RESPONSE_TOO_LARGE,
                            catalogFailure<RadioBrowserNetworkException> { api.get(endpoint, maxResponseBytes = cap) }.kind)
                    }
                }
            }
            assertEquals(6, server.requestCount)
            assertEquals(0, next.requestCount)
        }
    }

    private fun status(code: Int, vararg headers: Pair<String, String>): MockResponse =
        MockResponse.Builder().code(code).apply { headers.forEach { addHeader(it.first, it.second) } }.build()
}
