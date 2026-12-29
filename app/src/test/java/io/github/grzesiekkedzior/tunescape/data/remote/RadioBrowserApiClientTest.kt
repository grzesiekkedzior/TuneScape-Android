package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import java.io.IOException
import java.io.InterruptedIOException
import java.lang.reflect.Proxy
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.GzipSink
import okio.GzipSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class RadioBrowserApiClientTest {
    @Test
    fun `first mirror uses a plain catalog GET with encoded Unicode parameters and app headers`() = runBlocking {
        val body = TrackingBody.text("[]")
        val fixture = Fixture({ reply(body = body) })
        assertEquals(0, fixture.lookups)
        assertTrue(fixture.calls.history.isEmpty())

        assertArrayEquals("[]".encodeToByteArray(), fixture.client.get(
            STATIONS, listOf("name" to "Łódź & 東京+?/#", "offset" to "0", "tag" to "café"), 10,
        ))

        val request = fixture.calls.history.single().request()
        assertEquals("GET", request.method)
        assertNull(request.body)
        assertEquals("https", request.url.scheme)
        assertEquals(DE, request.url.host)
        assertEquals(443, request.url.port)
        assertEquals(STATIONS, request.url.encodedPath)
        assertEquals("Łódź & 東京+?/#", request.url.queryParameter("name"))
        assertEquals("caf%C3%A9", request.url.encodedQuery?.substringAfter("tag="))
        assertTrue(request.url.encodedQuery.orEmpty().contains("%26"))
        assertNull(request.url.fragment)
        assertEquals(setOf("Accept", "User-Agent"), request.headers.names())
        assertEquals("TuneScape/1.0", request.header("User-Agent"))
        assertEquals("application/json", request.header("Accept"))
        assertEquals(1, body.closes)
    }

    @Test
    fun `invalid endpoints arguments and limits fail before DNS or HTTP`() = runBlocking {
        val fixture = Fixture()
        val invalidEndpoints = listOf(
            "https://foreign.example/json/countrycodes", "//foreign.example/path", "http://$DE$STATIONS",
            "json/countrycodes", "/json/stations/../countrycodes", "/json/%63ountrycodes",
            "$STATIONS?limit=1", "$STATIONS#about", "/json/url/station-id", "/json/servers",
        )
        for (endpoint in invalidEndpoints) expectInvalid { fixture.client.get(endpoint, maxResponseBytes = 20) }
        expectInvalid { fixture.client.get(STATIONS, maxResponseBytes = 0) }
        expectInvalid { fixture.client.get(STATIONS, maxResponseBytes = RadioBrowserApiClient.STATION_RESPONSE_LIMIT + 1) }
        expectInvalid { fixture.client.get(COUNTRIES, maxResponseBytes = RadioBrowserApiClient.COUNTRY_RESPONSE_LIMIT + 1) }
        expectInvalid { fixture.client.get(STATIONS, listOf("" to "value"), 20) }
        assertEquals(0, fixture.lookups)
        assertTrue(fixture.calls.history.isEmpty())
    }

    @Test
    fun `foreign hostnames and literals cannot become request authorities`() {
        for (host in listOf("foreign.example", "127.0.0.1", "$DE:443", "$DE.evil.example")) {
            assertThrows(IllegalArgumentException::class.java) {
                buildRequest(host, STATIONS, emptyList(), "TuneScape/1.0")
            }
        }
    }

    @Test
    fun `client configuration and network interceptor prevent OkHttp status followups`() {
        val client = radioBrowserHttpClient(RadioBrowserNetworkPolicy(), { 0L })
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
        assertFalse(client.retryOnConnectionFailure)
        assertFalse(client.fastFallback)
        assertSame(CookieJar.NO_COOKIES, client.cookieJar)
        assertSame(defaultClient.hostnameVerifier, client.hostnameVerifier)
        assertEquals(3000, client.connectTimeoutMillis)
        assertEquals(4000, client.readTimeoutMillis)
        assertEquals(6000, client.callTimeoutMillis)
        for (status in listOf(503, 421)) {
            val request = buildRequest(DE, STATIONS, emptyList(), "TuneScape/1.0")
            val body = TrackingBody.text("status detail")
            val response = response(request, status, body, "0")
            var requests = 0
            val chain = Proxy.newProxyInstance(
                Interceptor.Chain::class.java.classLoader,
                arrayOf(Interceptor.Chain::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "request" -> request
                    "proceed" -> response.also { requests++ }
                    else -> error("Unexpected chain method: ${method.name}")
                }
            } as Interceptor.Chain
            val failure = assertThrows(RadioBrowserNetworkException::class.java) {
                client.networkInterceptors.single().intercept(chain)
            }
            assertEquals(status, failure.statusCode)
            if (status == 503) assertEquals(Duration.ZERO, failure.retryAfter)
            assertEquals(1, requests)
            assertEquals(1, body.closes)
        }
    }

    @Test
    fun `each transient HTTP status closes its body and allows a second mirror to succeed`() = runBlocking {
        for (status in listOf(408, 500, 502, 503, 504)) {
            val errorBody = TrackingBody.text("read forbidden")
            val fixture = Fixture({ reply(status, errorBody) }, { reply() })
            assertEquals("[]", fixture.get().decodeToString())
            assertEquals(listOf(DE, NL), fixture.calls.hosts())
            assertEquals(0, errorBody.reads)
            assertEquals(1, errorBody.closes)
        }
    }

    @Test
    fun `retryable DNS connection reset refusal and timeout failures use the next mirror`() = runBlocking {
        val errors = listOf(
            UnknownHostException("private host"), ConnectException("Connection refused"),
            SocketException("Connection reset"), SocketTimeoutException(), InterruptedIOException("timeout"),
        )
        for (error in errors) {
            val fixture = Fixture({ fail(error) }, { reply() })
            assertEquals("[]", fixture.get().decodeToString())
            assertEquals(listOf(DE, NL), fixture.calls.hosts())
        }
    }

    @Test
    fun `three distinct attempts exhaust failover and preserve the last classified failure`() = runBlocking {
        val fixture = Fixture(
            { reply(500) }, { reply(502) }, { fail(SocketTimeoutException("private detail")) },
            hosts = listOf(DE, DE.uppercase(), NL, FR, UK),
        )
        val failure = expectFailure(Kind.MIRRORS_EXHAUSTED) { fixture.get() }
        assertEquals(Kind.TIMEOUT, (failure.cause as RadioBrowserNetworkException).kind)
        assertEquals(listOf(DE, NL, FR), fixture.calls.hosts())
        assertFalse(failure.message.orEmpty().contains("private"))
    }

    @Test
    fun `redirects nonretryable statuses and unrelated IO errors terminate after one attempt`() = runBlocking {
        for (status in listOf(204, 301, 302, 307, 400, 404, 421, 501)) {
            val body = TrackingBody.text("upstream content")
            val fixture = Fixture({ reply(status, body) })
            val failure = expectFailure(Kind.HTTP) { fixture.get() }
            assertEquals(status, failure.statusCode)
            assertEquals(listOf(DE), fixture.calls.hosts())
            assertEquals(1, body.closes)
        }
        for (error in listOf(IOException("unknown IO"), SocketException("Network is unreachable"))) {
            val fixture = Fixture({ fail(error) })
            assertSame(error, expectFailure(Kind.CONNECTION) { fixture.get() }.cause)
            assertEquals(listOf(DE), fixture.calls.hosts())
        }
    }

    @Test
    fun `certificate and hostname errors retain their causes and stop failover`() = runBlocking {
        val handshake = SSLHandshakeException("private diagnostic").apply { initCause(CertificateException()) }
        val errors = listOf(handshake, SSLPeerUnverifiedException("host detail"), IOException("wrapper", handshake))
        for (error in errors) {
            val fixture = Fixture({ fail(error) })
            val failure = expectFailure(Kind.TLS) { fixture.get() }
            assertSame(error, failure.cause)
            assertEquals(listOf(DE), fixture.calls.hosts())
        }
    }

    @Test
    fun `429 retains the parsed hint and is terminal`() = runBlocking {
        val body = TrackingBody.text("private body")
        val fixture = Fixture({ reply(429, body, "45") })
        val failure = expectFailure(Kind.RATE_LIMITED) { fixture.get() }
        assertEquals(429, failure.statusCode)
        assertEquals(45.seconds, failure.retryAfter)
        assertEquals(listOf(DE), fixture.calls.hosts())
        assertEquals(1, body.closes)
    }

    @Test
    fun `503 waits for a valid hint when the delay and a mirror attempt fit`() = runBlocking {
        val delays = mutableListOf<Duration>()
        val clock = TestClock()
        val fixture = Fixture(
            { reply(503, retryAfter = "2") }, { reply() },
            clock = clock,
            pause = { delays += it; clock.advance(it) },
        )
        assertEquals("[]", fixture.get().decodeToString())
        assertEquals(listOf(2.seconds), delays)
        assertEquals(listOf(DE, NL), fixture.calls.hosts())
    }

    @Test
    fun `a 503 whose hint would leave too little time returns the temporary status`() = runBlocking {
        val fixture = Fixture({ reply(503, retryAfter = "10") }, pause = { error("Unexpected delay") })
        val failure = expectFailure(Kind.HTTP) { fixture.get() }
        assertEquals(503, failure.statusCode)
        assertEquals(10.seconds, failure.retryAfter)
        assertEquals(listOf(DE), fixture.calls.hosts())
    }

    @Test
    fun `discovery and multiple attempts spend one deadline and clamp the final attempt`() = runBlocking {
        val clock = TestClock()
        val fixture = Fixture(
            { clock.advance(6.seconds); fail(SocketTimeoutException()) },
            { clock.advance(6.seconds); fail(SocketTimeoutException()) },
            { reply() },
            clock = clock,
            resolve = { clock.advance(2.seconds); listOf(DE, NL, FR) },
        )
        assertEquals("[]", fixture.get().decodeToString())
        assertEquals(listOf(6L, 6L, 1L), fixture.calls.history.map {
            TimeUnit.NANOSECONDS.toSeconds(it.timeout().timeoutNanos())
        })
    }

    @Test
    fun `elapsed overall deadline discards results and prevents further attempts`() = runBlocking {
        val clock = TestClock()
        val fixture = Fixture({ clock.advance(15.seconds); reply() }, clock = clock)
        expectFailure(Kind.DEADLINE) { fixture.get() }
        assertEquals(listOf(DE), fixture.calls.hosts())
    }

    @Test
    fun `late success from an elapsed mirror attempt is discarded before failover`() = runBlocking {
        val clock = TestClock()
        val late = TrackingBody.text("late")
        val fixture = Fixture({ clock.advance(6.seconds); reply(body = late) }, { reply() }, clock = clock)
        assertEquals("[]", fixture.get().decodeToString())
        assertEquals(listOf(DE, NL), fixture.calls.hosts())
        assertEquals(1, late.closes)
    }

    @Test
    fun `a cancelled context performs no initial DNS or attempt`() = runBlocking {
        val fixture = Fixture()
        val caller = launch(start = CoroutineStart.UNDISPATCHED) {
            currentCoroutineContext().cancel()
            fixture.get()
            error("Cancelled request returned")
        }
        caller.join()
        assertTrue(caller.isCancelled)
        assertEquals(0, fixture.lookups)
        assertTrue(fixture.calls.history.isEmpty())
    }

    @Test
    fun `cancellation while waiting for discovery prevents HTTP and retires the pending lookup`() = runBlocking {
        val waiting = CompletableDeferred<Runnable>()
        val fixture = Fixture(executor = Executor { waiting.complete(it) })
        val caller = async(start = CoroutineStart.UNDISPATCHED) { fixture.get() }
        val pending = waiting.await()
        caller.cancelAndJoin()
        pending.run()
        assertEquals(0, fixture.lookups)
        assertTrue(fixture.calls.history.isEmpty())
    }

    @Test
    fun `cancellation as discovery completes prevents the first call`() = runBlocking {
        lateinit var caller: Job
        val fixture = Fixture(resolve = {
            caller.cancel()
            listOf(DE)
        })
        caller = launch(start = CoroutineStart.LAZY) { fixture.get() }
        caller.start()
        caller.join()
        assertEquals(1, fixture.lookups)
        assertTrue(caller.isCancelled)
        assertTrue(fixture.calls.history.isEmpty())
    }

    @Test
    fun `cancelling an active call discards and closes a response delivered afterward`() = runBlocking {
        val fixture = Fixture({})
        val result = async(start = CoroutineStart.UNDISPATCHED) { fixture.get() }
        val call = fixture.calls.history.single()
        val body = TrackingBody.text("late response")
        result.cancelAndJoin()
        call.reply(body = body)
        assertTrue(result.isCancelled)
        assertTrue(call.isCanceled())
        assertEquals(1, body.closes)
        assertEquals(0, body.reads)
        assertEquals(listOf(DE), fixture.calls.hosts())
    }

    @Test
    fun `cancellation racing a completed response still closes the body`() = runBlocking {
        val fixture = Fixture({})
        val result = async(start = CoroutineStart.UNDISPATCHED) { fixture.get() }
        val body = TrackingBody.text("[]")
        fixture.calls.history.single().reply(body = body)
        result.cancelAndJoin()
        assertTrue(result.isCancelled)
        assertEquals(1, body.closes)
        assertEquals(listOf(DE), fixture.calls.hosts())
    }

    @Test
    fun `cancellation racing with a failed callback prevents the next attempt`() = runBlocking {
        val fixture = Fixture({})
        val result = async(start = CoroutineStart.UNDISPATCHED) { fixture.get() }
        fixture.calls.history.single().fail(ConnectException())
        result.cancelAndJoin()
        assertTrue(result.isCancelled)
        assertEquals(listOf(DE), fixture.calls.hosts())
    }

    @Test
    fun `cancellation during the retry delay prevents failover`() = runBlocking {
        val paused = CompletableDeferred<Unit>()
        val fixture = Fixture({ reply(503, retryAfter = "1") }, pause = {
            paused.complete(Unit)
            CompletableDeferred<Unit>().await()
        })
        val result = async(start = CoroutineStart.UNDISPATCHED) { fixture.get() }
        paused.await()
        result.cancelAndJoin()
        assertTrue(result.isCancelled)
        assertEquals(listOf(DE), fixture.calls.hosts())
    }

    @Test
    fun `cancellation during body reading cancels the call and closes the body`() = runBlocking {
        val fixture = Fixture({})
        val result = async(start = CoroutineStart.UNDISPATCHED) { fixture.get() }
        val call = fixture.calls.history.single()
        val entered = CountDownLatch(1)
        val released = CountDownLatch(1)
        call.onCancel = { released.countDown() }
        val source = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long {
                entered.countDown()
                if (!released.await(3, TimeUnit.SECONDS)) throw IOException("Test read not released")
                throw IOException("Test read cancelled")
            }
            override fun timeout(): Timeout = Timeout.NONE
            override fun close() = Unit
        }
        val body = TrackingBody(source)
        val worker = thread(isDaemon = true) { call.reply(body = body) }
        try {
            assertTrue(entered.await(3, TimeUnit.SECONDS))
            result.cancelAndJoin()
            assertTrue(call.isCanceled())
        } finally {
            released.countDown()
            worker.join(3000)
        }
        assertFalse(worker.isAlive)
        assertEquals(1, body.closes)
        assertEquals(listOf(DE), fixture.calls.hosts())
    }

    @Test
    fun `below and at the limit succeeds with unknown or misleading content length`() = runBlocking {
        for ((content, declared) in listOf("123" to -1L, "1234" to 99L, "1234" to 1L)) {
            val body = TrackingBody.text(content, declared)
            val fixture = Fixture({ reply(body = body) })
            assertEquals(content, fixture.get(limit = 4).decodeToString())
            assertEquals(1, body.closes)
        }
    }

    @Test
    fun `one byte over the limit is terminal regardless of the advertised length`() = runBlocking {
        for (declared in listOf(-1L, 1L, 5L)) {
            val body = TrackingBody.text("12345", declared)
            val fixture = Fixture({ reply(body = body) })
            expectFailure(Kind.RESPONSE_TOO_LARGE) { fixture.get(limit = 4) }
            assertEquals(1, body.closes)
            assertEquals(listOf(DE), fixture.calls.hosts())
        }
    }

    @Test
    fun `decoded gzip bytes count toward the limit`() = runBlocking {
        val compressed = Buffer()
        GzipSink(compressed).buffer().use { it.writeUtf8("z".repeat(4096)) }
        assertTrue(compressed.size < 256)
        val body = TrackingBody(GzipSource(compressed), compressed.size)
        val fixture = Fixture({ reply(body = body) })
        expectFailure(Kind.RESPONSE_TOO_LARGE) { fixture.get(limit = 256) }
        assertEquals(1, body.closes)
        assertEquals(listOf(DE), fixture.calls.hosts())
    }

    @Test
    fun `missing empty and interrupted bodies are invalid transport responses`() = runBlocking {
        val missing = Fixture({ replyWithoutBody() })
        expectFailure(Kind.INVALID_RESPONSE) { missing.get() }

        val empty = TrackingBody.text("")
        val fixture = Fixture({ reply(body = empty) })
        expectFailure(Kind.INVALID_RESPONSE) { fixture.get() }
        assertEquals(1, empty.closes)

        val cause = IOException("read failed")
        val failing = TrackingBody(object : ForwardingSource(Buffer()) {
            override fun read(sink: Buffer, byteCount: Long): Long = throw cause
        })
        val interrupted = Fixture({ reply(body = failing) })
        assertSame(cause, expectFailure(Kind.INVALID_RESPONSE) { interrupted.get() }.cause)
        assertEquals(1, failing.closes)
        assertEquals(listOf(DE), interrupted.calls.hosts())
    }

    private suspend fun expectInvalid(action: suspend () -> Any) {
        try {
            action()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected invalid request arguments.")
    }

    private class Fixture(
        vararg exchanges: TestCall.() -> Unit,
        hosts: List<String> = listOf(DE, NL, FR),
        clock: TestClock = TestClock(),
        executor: Executor = Executor { it.run() },
        resolve: () -> List<String> = { hosts },
        pause: suspend (Duration) -> Unit = { error("Unexpected delay") },
    ) {
        var lookups = 0
        val calls = ScriptedCalls(exchanges.toList())
        private val discovery = RadioBrowserServerDiscovery(
            nanoTime = clock::now,
            executor = executor,
            resolve = { lookups++; resolve() },
            shuffle = { it },
        )
        val client = RadioBrowserApiClient(
            applicationVersion = "1.0",
            nanoTime = clock::now,
            wallTimeMillis = { 0L },
            discovery = discovery,
            calls = calls,
            pause = pause,
        )

        suspend fun get(limit: Int = 64) = client.get(COUNTRIES, maxResponseBytes = limit)
    }

    private class ScriptedCalls(exchanges: List<TestCall.() -> Unit>) : Call.Factory {
        private val actions = ArrayDeque(exchanges)
        val history = mutableListOf<TestCall>()

        override fun newCall(request: Request): Call {
            check(actions.isNotEmpty()) { "Unexpected mirror attempt" }
            return TestCall(defaultClient.newCall(request), actions.removeFirst()).also { history += it }
        }

        fun hosts() = history.map { it.request().url.host }
    }

    private class TestCall(
        private val base: Call,
        private val action: TestCall.() -> Unit,
    ) : Call by base {
        private lateinit var listener: Callback
        var onCancel: () -> Unit = {}

        override fun enqueue(responseCallback: Callback) {
            listener = responseCallback
            action()
        }

        override fun cancel() {
            base.cancel()
            onCancel()
        }

        fun fail(error: IOException) = listener.onFailure(this, error)

        fun reply(status: Int = 200, body: TrackingBody = TrackingBody.text("[]"), retryAfter: String? = null) =
            listener.onResponse(this, response(request(), status, body, retryAfter))

        fun replyWithoutBody() = listener.onResponse(this, response(request(), 200, null, null))
    }

    private class TrackingBody(source: Source, private val declaredLength: Long = -1L) : ResponseBody() {
        var closes = 0
        var reads = 0
        private val tracked = object : ForwardingSource(source) {
            override fun read(sink: Buffer, byteCount: Long): Long {
                reads++
                return super.read(sink, byteCount)
            }

            override fun close() {
                closes++
                super.close()
            }
        }.buffer()

        override fun contentType(): MediaType? = null
        override fun contentLength(): Long = declaredLength
        override fun source() = tracked

        companion object {
            fun text(text: String, length: Long = -1L) = TrackingBody(Buffer().writeUtf8(text), length)
        }
    }

    private companion object {
        const val COUNTRIES = "/json/countrycodes"
        const val STATIONS = "/json/stations/search"
        const val FR = "fr1.api.radio-browser.info"
        const val UK = "uk1.api.radio-browser.info"
        val defaultClient = OkHttpClient()

        fun response(request: Request, status: Int, body: ResponseBody?, retryAfter: String?): Response =
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message("Upstream status")
                .apply {
                    if (body != null) body(body)
                    if (retryAfter != null) header("Retry-After", retryAfter)
                    if (status in 300..399) header("Location", "https://foreign.example/")
                }
                .build()
    }
}
