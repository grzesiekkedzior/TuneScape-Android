package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration

/** Reuse one instance with its owner so the mirror cache and the connection pool can be shared. */
internal class RadioBrowserApiClient(
    applicationVersion: String,
    private val policy: RadioBrowserNetworkPolicy = RadioBrowserNetworkPolicy(),
    private val nanoTime: () -> Long = System::nanoTime,
    private val wallTimeMillis: () -> Long = System::currentTimeMillis,
    private val discovery: RadioBrowserServerDiscovery = RadioBrowserServerDiscovery(policy, nanoTime),
    private val calls: Call.Factory = radioBrowserHttpClient(policy, wallTimeMillis),
    private val pause: suspend (Duration) -> Unit = { delay(it) },
) {
    private val userAgent = "TuneScape/" + applicationVersion.also {
        require(versionPattern.matches(it)) { "Invalid TuneScape application version." }
    }

    /**
     * Reads one supported GET catalog endpoint. The caller owns the returned decoded HTTP body bytes.
     * Strict UTF-8 decoding and JSON validation belong to the remote data source.
     */
    suspend fun get(
        endpoint: String,
        query: List<Pair<String, String>> = emptyList(),
        maxResponseBytes: Int,
    ): ByteArray {
        currentCoroutineContext().ensureActive()
        val startedAt = nanoTime()
        val endpointLimit = when (endpoint) {
            "/json/stations/search" -> STATION_RESPONSE_LIMIT
            "/json/countrycodes" -> COUNTRY_RESPONSE_LIMIT
            "/json/tags" -> TAG_RESPONSE_LIMIT
            else -> throw IllegalArgumentException("Invalid Radio Browser catalog endpoint.")
        }
        require(maxResponseBytes in 1..endpointLimit) { "Invalid Radio Browser response byte limit." }
        require(query.none { it.first.isEmpty() }) { "Radio Browser query parameter names must not be empty." }
        val parameters = query.toList()

        val result = withTimeoutOrNull(remaining(startedAt)) {
            try {
                requestMirrors(endpoint, parameters, maxResponseBytes, startedAt)
            } catch (failure: RadioBrowserNetworkException) {
                if (failure.kind != Kind.DEADLINE) checkRemaining(startedAt, failure)
                throw failure
            }
        }
        currentCoroutineContext().ensureActive()
        return result ?: throw RadioBrowserNetworkException(Kind.DEADLINE)
    }

    private suspend fun requestMirrors(
        endpoint: String,
        query: List<Pair<String, String>>,
        limit: Int,
        startedAt: Long,
    ): ByteArray {
        val mirrors = discovery.discover().take(policy.maxAttempts)
        for ((index, host) in mirrors.withIndex()) {
            val request = buildRequest(host, endpoint, query, userAgent)
            val attemptStartedAt = nanoTime()
            val budget = minOf(policy.mirrorTimeout, checkRemaining(startedAt))
            val failure = try {
                val data = withTimeoutOrNull(budget) {
                    val call = calls.newCall(request)
                    call.timeout().timeout(budget.inWholeNanoseconds, TimeUnit.NANOSECONDS)
                    call.readBytes(limit)
                } ?: throw RadioBrowserNetworkException(Kind.TIMEOUT, retryable = true)
                checkRemaining(startedAt)
                if (budget.remainingSince(attemptStartedAt, nanoTime()) <= Duration.ZERO) {
                    throw RadioBrowserNetworkException(Kind.TIMEOUT, retryable = true)
                }
                return data
            } catch (error: RadioBrowserNetworkException) {
                error
            }

            val remaining = checkRemaining(startedAt, failure)
            if (!failure.retryable) throw failure
            if (index == mirrors.lastIndex) {
                throw RadioBrowserNetworkException(Kind.MIRRORS_EXHAUSTED, cause = failure)
            }
            if (failure.statusCode == 503 && failure.retryAfter != null) {
                val wait = failure.retryAfter
                if (wait > Duration.ZERO) {
                    if (wait >= remaining || remaining - wait < policy.mirrorTimeout) throw failure
                    pause(wait)
                }
            }
        }
        throw RadioBrowserNetworkException(Kind.DISCOVERY)
    }

    private suspend fun checkRemaining(startedAt: Long, cause: Throwable? = null): Duration {
        currentCoroutineContext().ensureActive()
        return remaining(startedAt).also {
            if (it <= Duration.ZERO) throw RadioBrowserNetworkException(Kind.DEADLINE, cause = cause)
        }
    }

    private fun remaining(startedAt: Long): Duration =
        policy.operationTimeout.remainingSince(startedAt, nanoTime())

    private suspend fun Call.readBytes(limit: Int): ByteArray = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        if (!continuation.isActive) return@suspendCancellableCoroutine

        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(classifyIo(e))
            }

            override fun onResponse(call: Call, response: Response) {
                val bytes = try {
                    response.use {
                        if (!continuation.isActive) return
                        if (it.code != 200) throw httpFailure(it, wallTimeMillis)
                        readBody(it, limit) { continuation.isActive }
                    }
                } catch (e: IOException) {
                    continuation.resumeWithException(classifyIo(e, fallback = Kind.INVALID_RESPONSE))
                    return
                }
                if (bytes != null) continuation.resume(bytes)
            }
        })
    }

    companion object {
        const val STATION_RESPONSE_LIMIT = 4 * 1024 * 1024
        const val COUNTRY_RESPONSE_LIMIT = 1024 * 1024
        const val TAG_RESPONSE_LIMIT = COUNTRY_RESPONSE_LIMIT
    }
}

private val versionPattern = Regex("[0-9A-Za-z][0-9A-Za-z._+-]{0,63}")

internal fun buildRequest(
    host: String,
    endpoint: String,
    query: List<Pair<String, String>>,
    userAgent: String,
): Request {
    require(normalizeMirror(host) == host) { "Invalid Radio Browser mirror hostname." }
    val url = HttpUrl.Builder()
        .scheme("https")
        .host(host)
        .apply {
            endpoint.removePrefix("/").split('/').forEach(::addPathSegment)
            query.forEach { (name, value) -> addQueryParameter(name, value) }
        }
        .build()
    return Request.Builder()
        .url(url)
        .get()
        .header("Accept", "application/json")
        .header("User-Agent", userAgent)
        .build()
}

internal fun radioBrowserHttpClient(
    policy: RadioBrowserNetworkPolicy,
    wallTimeMillis: () -> Long,
): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(policy.connectTimeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
    .readTimeout(policy.readTimeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
    .callTimeout(policy.mirrorTimeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
    .followRedirects(false)
    .followSslRedirects(false)
    .retryOnConnectionFailure(false)
    .fastFallback(false)
    .cookieJar(CookieJar.NO_COOKIES)
    .addNetworkInterceptor { chain ->
        val response = chain.proceed(chain.request())
        // These status follow-ups in OkHttp 5.5.1 bypass retryOnConnectionFailure.
        // Surface them before OkHttp can issue a second request to the same mirror.
        if (response.code == 503 || response.code == 421) {
            throw response.use { httpFailure(it, wallTimeMillis) }
        }
        response
    }
    .build()

private fun readBody(response: Response, limit: Int, isActive: () -> Boolean): ByteArray? {
    val buffer = Buffer()
    val source = response.body.source()
    while (isActive()) {
        val count = source.read(buffer, minOf(8192L, limit.toLong() - buffer.size + 1L))
        if (!isActive()) return null
        if (count == -1L) {
            if (buffer.size == 0L) throw RadioBrowserNetworkException(Kind.INVALID_RESPONSE)
            return buffer.readByteArray()
        }
        if (count == 0L) throw RadioBrowserNetworkException(Kind.INVALID_RESPONSE)
        if (buffer.size > limit) throw RadioBrowserNetworkException(Kind.RESPONSE_TOO_LARGE)
    }
    return null
}

private fun httpFailure(response: Response, wallTimeMillis: () -> Long): RadioBrowserNetworkException =
    RadioBrowserNetworkException(
        kind = if (response.code == 429) Kind.RATE_LIMITED else Kind.HTTP,
        statusCode = response.code,
        retryAfter = if (response.code == 429 || response.code == 503) {
            parseRetryAfter(response.header("Retry-After"), wallTimeMillis())
        } else {
            null
        },
        retryable = response.code in retryableStatuses,
    )

private val retryableStatuses = setOf(408, 500, 502, 503, 504)

private fun classifyIo(failure: IOException, fallback: Kind = Kind.CONNECTION): RadioBrowserNetworkException {
    if (failure is RadioBrowserNetworkException) return failure
    val causes = generateSequence<Throwable>(failure) { it.cause }.take(16).toList()
    return when {
        causes.any { it is SSLException || it is CertificateException } ->
            RadioBrowserNetworkException(Kind.TLS, cause = failure)
        causes.any { it is SocketTimeoutException || it is InterruptedIOException && it.message == "timeout" } ->
            RadioBrowserNetworkException(Kind.TIMEOUT, cause = failure, retryable = true)
        causes.any {
            it is UnknownHostException || it is ConnectException ||
                it is SocketException && it.message.orEmpty().contains("connection reset", ignoreCase = true)
        } -> RadioBrowserNetworkException(Kind.CONNECTION, cause = failure, retryable = true)
        else -> RadioBrowserNetworkException(fallback, cause = failure)
    }
}
