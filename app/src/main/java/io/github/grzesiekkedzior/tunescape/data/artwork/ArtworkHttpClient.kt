package io.github.grzesiekkedzior.tunescape.data.artwork

import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.GuardedSocketFactory
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamDnsException
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamException
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamUrlPolicy
import io.github.grzesiekkedzior.tunescape.playback.stream.ValidatingDns
import java.io.IOException
import java.io.InterruptedIOException
import java.net.Proxy
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okio.Buffer

internal const val MAX_ARTWORK_BODY = 512 * 1_024
internal const val MAX_ACTIVE_ARTWORK = 4
internal const val MAX_PENDING_ARTWORK = 32

internal enum class ArtworkFailure { Policy, Image, Http, Network, Timeout }
internal class ArtworkException(val reason: ArtworkFailure, val status: Int = 0) : IOException(reason.name)
internal data class EncodedArtwork(val bytes: ByteArray, val contentType: String?)

internal fun artworkUrl(raw: String?): HttpUrl? {
    if (raw.isNullOrEmpty() || raw.length > 8_192) return null
    return try {
        StreamUrlPolicy.parse(raw).takeIf { it.isHttps }
    } catch (_: StreamException) {
        null
    }
}

/** Separate connection, resolver and cancellation ownership for user-visible artwork. */
internal class ArtworkHttpClient(
    private val requestDeadlineMillis: Long = 8_000,
    private val lookup: Dns = Dns.SYSTEM,
    sockets: GuardedSocketFactory = GuardedSocketFactory(),
    tls: Pair<SSLSocketFactory, X509TrustManager>? = null,
) {
    private val resolverWorkers = ThreadPoolExecutor(
        MAX_ACTIVE_ARTWORK, MAX_ACTIVE_ARTWORK, 30, TimeUnit.SECONDS, SynchronousQueue(),
    ) { task -> Thread(task, "TuneScape artwork DNS").apply { isDaemon = true } }
        .apply { allowCoreThreadTimeOut(true) }
    private val client = OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .socketFactory(sockets)
        .apply { tls?.let { (factory, trustManager) -> sslSocketFactory(factory, trustManager) } }
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .fastFallback(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .authenticator(Authenticator.NONE)
        .proxyAuthenticator(Authenticator.NONE)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            // Stop OkHttp's status-specific follow-ups before they can retry a request.
            if (response.code != 200 && response.code !in redirects) {
                response.close()
                throw ArtworkException(ArtworkFailure.Http, response.code)
            }
            response
        }
        .build()

    suspend fun fetch(
        initial: HttpUrl,
        onRequest: () -> Unit,
        onBytes: (Long) -> Unit,
    ): EncodedArtwork = try {
        withTimeoutOrNull(requestDeadlineMillis) {
            ValidatingDns(resolverWorkers, lookup).use { dns ->
                val owner = client.newBuilder().dns(dns).build()
                followArtwork(initial) { url ->
                    onRequest()
                    val request = Request.Builder().url(url)
                        .header("Accept", "image/png,image/jpeg,image/webp")
                        .header("User-Agent", "TuneScape")
                        .build()
                    exchange(owner.newCall(request), dns, onBytes)
                }
            }
        } ?: throw ArtworkException(ArtworkFailure.Timeout)
    } catch (failure: IOException) {
        throw when (failure) {
            is ArtworkException -> failure
            is StreamDnsException -> ArtworkException(
                if (failure.failure.kind == Kind.ProhibitedDestination) ArtworkFailure.Policy else ArtworkFailure.Network,
            )
            is StreamException -> ArtworkException(ArtworkFailure.Policy)
            is InterruptedIOException -> ArtworkException(ArtworkFailure.Timeout)
            else -> ArtworkException(ArtworkFailure.Network)
        }
    }

    private suspend fun exchange(call: Call, dns: ValidatingDns, onBytes: (Long) -> Unit): ArtworkResponse {
        val closed = CompletableDeferred<Unit>()
        try {
            return suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation {
                    call.cancel()
                    dns.close()
                }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        continuation.resumeWithException(e)
                        closed.complete(Unit)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        try {
                            val result = response.use {
                                if (it.code in redirects) ArtworkResponse.Redirect(it.header("Location"))
                                else ArtworkResponse.Image(it.readArtwork(onBytes))
                            }
                            continuation.resume(result)
                        } catch (failure: IOException) {
                            continuation.resumeWithException(failure)
                        } finally {
                            closed.complete(Unit)
                        }
                    }
                })
            }
        } finally {
            // Keep the worker slot until cancellation has closed the exchange.
            withContext(NonCancellable) { closed.await() }
        }
    }
}

private val redirects = setOf(301, 302, 303, 307, 308)

internal sealed interface ArtworkResponse {
    data class Redirect(val location: String?) : ArtworkResponse
    data class Image(val value: EncodedArtwork) : ArtworkResponse
}

internal suspend fun followArtwork(
    initial: HttpUrl,
    exchange: suspend (HttpUrl) -> ArtworkResponse,
): EncodedArtwork {
    if (artworkUrl(initial.toString()) == null) throw ArtworkException(ArtworkFailure.Policy)
    var url = initial
    val visited = hashSetOf<HttpUrl>()
    repeat(4) { exchangeIndex ->
        if (!visited.add(url)) throw ArtworkException(ArtworkFailure.Policy)
        when (val response = exchange(url)) {
            is ArtworkResponse.Image -> return response.value
            is ArtworkResponse.Redirect -> {
                if (exchangeIndex == 3) throw ArtworkException(ArtworkFailure.Policy)
                url = try {
                    StreamUrlPolicy.redirect(url, response.location)
                } catch (_: StreamException) {
                    throw ArtworkException(ArtworkFailure.Policy)
                }
            }
        }
    }
    error("Unreachable artwork redirect state")
}

internal fun Response.readArtwork(onBytes: (Long) -> Unit): EncodedArtwork {
    if (body.contentLength() > MAX_ARTWORK_BODY) throw ArtworkException(ArtworkFailure.Image)
    val source = body.source()
    val buffer = Buffer()
    while (true) {
        val count = source.read(buffer, MAX_ARTWORK_BODY.toLong() + 1 - buffer.size)
        if (count < 0) break
        onBytes(count)
        if (buffer.size > MAX_ARTWORK_BODY) throw ArtworkException(ArtworkFailure.Image)
    }
    return EncodedArtwork(buffer.readByteArray(), header("Content-Type"))
}
