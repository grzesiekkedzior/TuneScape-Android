package io.github.grzesiekkedzior.tunescape.playback.stream

import io.github.grzesiekkedzior.tunescape.data.remote.parseRetryAfter
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.StreamTransport
import io.github.grzesiekkedzior.tunescape.playback.httpFailureKind
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response

internal const val STREAM_DNS_ANSWER_LIMIT = 64

/** Foreground owner resources. Each attempt receives a disposable DNS view and pool. */
internal class StreamHttpClient(
    private val policy: StreamNetworkPolicy,
    private val lookup: Dns = Dns.SYSTEM,
    private val sockets: GuardedSocketFactory = GuardedSocketFactory(),
    private val configureTls: (OkHttpClient.Builder) -> Unit = {},
    private val observe: (Call) -> EventListener = { EventListener.NONE },
) : Closeable {
    private val dnsWorkers = streamResolverWorkers()
    private val dispatcher = Dispatcher().apply { maxRequests = 4 }
    private val poolCleanup = Executors.newSingleThreadExecutor { work ->
        Thread(work, "TuneScape stream pool").apply { isDaemon = true }
    }
    private val timers = ScheduledThreadPoolExecutor(1) { work ->
        Thread(work, "TuneScape stream headers").apply { isDaemon = true }
    }.apply { removeOnCancelPolicy = true }

    fun openAttempt(transport: (StreamTransport) -> Unit): StreamCalls {
        val dns = ValidatingDns(dnsWorkers, lookup, policy.dnsMillis, answerLimit = STREAM_DNS_ANSWER_LIMIT)
        val pool = ConnectionPool(0, 1, TimeUnit.MINUTES)
        val client = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .proxy(Proxy.NO_PROXY)
            .protocols(listOf(Protocol.HTTP_1_1))
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .fastFallback(false)
            .cookieJar(CookieJar.NO_COOKIES)
            .authenticator(Authenticator.NONE)
            .proxyAuthenticator(Authenticator.NONE)
            .connectionPool(pool)
            .dns(dns)
            .socketFactory(sockets)
            .connectTimeout(policy.connectMillis, TimeUnit.MILLISECONDS)
            .readTimeout(policy.readMillis, TimeUnit.MILLISECONDS)
            .eventListenerFactory { call ->
                val phase = call.request().tag(HeaderDeadline::class.java)
                val listener = observe(call)
                object : EventListener() {
                    override fun callStart(call: Call) = listener.callStart(call)
                    override fun dnsStart(call: Call, domainName: String) = listener.dnsStart(call, domainName)
                    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) =
                        listener.dnsEnd(call, domainName, inetAddressList)
                    override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) =
                        listener.connectStart(call, inetSocketAddress, proxy)
                    override fun responseBodyStart(call: Call) = listener.responseBodyStart(call)
                    override fun responseBodyEnd(call: Call, byteCount: Long) = listener.responseBodyEnd(call, byteCount)
                    override fun canceled(call: Call) = listener.canceled(call)
                    override fun secureConnectStart(call: Call) {
                        phase?.arm(call)
                        listener.secureConnectStart(call)
                    }
                    override fun secureConnectEnd(call: Call, handshake: Handshake?) =
                        listener.secureConnectEnd(call, handshake)
                    override fun requestHeadersStart(call: Call) { phase?.arm(call) }
                    override fun responseHeadersEnd(call: Call, response: Response) {
                        phase?.disarm()
                        listener.responseHeadersEnd(call, response)
                    }
                    override fun callEnd(call: Call) {
                        phase?.finish(call)
                        listener.callEnd(call)
                    }
                    override fun callFailed(call: Call, ioe: IOException) {
                        phase?.finish(call)
                        listener.callFailed(call, ioe)
                    }
                }
            }
            .addInterceptor { chain ->
                val phase = chain.request().tag(HeaderDeadline::class.java)
                try {
                    chain.proceed(chain.request()).withCheckedIcyHeaders().also { response ->
                        transport(if (response.request.url.isHttps) StreamTransport.Https else StreamTransport.Http)
                    }
                } catch (failure: IOException) {
                    if (phase?.expired == true) throw StreamException(Kind.PreparationTimeout)
                    throw failure
                } finally {
                    phase?.disarm()
                }
            }
            .addInterceptor(StreamRedirectPolicy())
            // Convert status responses before OkHttp's internal follow-up logic sees them.
            .addNetworkInterceptor { chain ->
                chain.proceed(chain.request()).let { response ->
                    if (response.isSuccessful || isStreamRedirect(response.code)) response
                    else response.use { throw responseFailure(it) }
                }
            }
            .also(configureTls)
            .build()
        return StreamCalls(client, dns, { unclaimed ->
            poolCleanup.execute {
                try {
                    unclaimed?.close()
                } catch (_: IOException) {
                    // This response has already been canceled by its owner.
                } finally {
                    pool.evictAll()
                }
            }
        }) { complete ->
            HeaderDeadline(timers, policy.headersMillis, complete)
        }
    }

    override fun close() {
        dispatcher.cancelAll()
        dispatcher.executorService.shutdown()
        dnsWorkers.shutdownNow()
        timers.shutdownNow()
        poolCleanup.shutdown()
    }

    private fun responseFailure(response: Response): StreamException {
        val retryAfter = parseRetryAfter(response.header("Retry-After"), System.currentTimeMillis())
            ?.inWholeMilliseconds?.coerceAtMost(60_000)
        return StreamException(PlaybackFailure(httpFailureKind(response.code), response.code, retryAfter))
    }

    private fun Response.withCheckedIcyHeaders(): Response {
        // Media3 logs malformed numeric fields as received and converts icy-br from kbps to bps.
        val validBitrate = headers.hasOptionalIcyInteger("icy-br", Int.MAX_VALUE / 1_000)
        val validInterval = headers.hasOptionalIcyInteger("icy-metaint", Int.MAX_VALUE)
        if (validBitrate && validInterval) return this
        val builder = newBuilder()
        if (!validBitrate) builder.removeHeader("icy-br")
        if (!validInterval) builder.removeHeader("icy-metaint")
        return builder.build()
    }

    private fun Headers.hasOptionalIcyInteger(name: String, maximum: Int): Boolean {
        val values = values(name)
        return values.isEmpty() || (values.singleOrNull()?.toIntOrNull() ?: 0) in 1..maximum
    }
}

/** Media3 owns each response body; stopping an attempt also cancels its underlying calls. */
internal class StreamCalls(
    private val client: OkHttpClient,
    private val dns: ValidatingDns,
    private val retirePool: (Closeable?) -> Unit,
    private val newDeadline: ((Call) -> Unit) -> HeaderDeadline,
) : Call.Factory, Closeable {
    private val lock = Any()
    private val calls = mutableSetOf<Call>()
    private var closed = false
    private var prepared: Closeable? = null

    fun retainPrepared(response: Closeable): Boolean = synchronized(lock) {
        if (closed) return@synchronized false
        check(prepared == null)
        prepared = response
        true
    }

    fun claimPrepared(response: Closeable): Boolean = synchronized(lock) {
        if (prepared !== response) return@synchronized false
        prepared = null
        true
    }

    override fun newCall(request: Request): Call = synchronized(lock) {
        val tagged = request.newBuilder().tag(HeaderDeadline::class.java, newDeadline(::forget)).build()
        client.newCall(tagged).also { call ->
            if (closed) call.cancel() else calls.add(call)
        }
    }

    private fun forget(call: Call) {
        synchronized(lock) { calls.remove(call) }
    }

    override fun close() {
        val (active, unclaimed) = synchronized(lock) {
            if (closed) return
            closed = true
            (calls.toList() to prepared).also {
                calls.clear()
                prepared = null
            }
        }
        active.forEach { it.cancel() }
        dns.close()
        // Android TLS close can write a close-notify record even on an idle socket.
        retirePool(unclaimed)
    }
}

/** One TLS/headers budget per HTTP exchange. The separate playback watchdog covers the entire open. */
internal class HeaderDeadline(
    private val executor: ScheduledThreadPoolExecutor,
    private val timeoutMillis: Long,
    private val complete: (Call) -> Unit,
) {
    private var pending: ScheduledFuture<*>? = null
    private var generation = 0

    @Volatile
    var expired = false
        private set

    @Synchronized
    fun arm(call: Call) {
        if (expired || pending != null || call.isCanceled() || executor.isShutdown) return
        val attempt = ++generation
        try {
            pending = executor.schedule({
                val cancel = synchronized(this) {
                    (generation == attempt).also { if (it) expired = true }
                }
                if (cancel) call.cancel()
            }, timeoutMillis, TimeUnit.MILLISECONDS)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            call.cancel()
        }
    }

    @Synchronized
    fun disarm() {
        generation++
        pending?.cancel(false)
        pending = null
    }

    fun finish(call: Call) {
        disarm()
        complete(call)
    }
}
