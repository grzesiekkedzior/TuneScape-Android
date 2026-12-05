package io.github.grzesiekkedzior.tunescape.data.remote

import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

/**
 * One cache per transport owner. Concurrent requests share a refresh while they wait for it.
 * The last waiter retires the refresh early. Platform DNS that has already started can finish on a
 * bounded worker, and its result is discarded once the refresh is retired.
 */
internal class RadioBrowserServerDiscovery(
    private val policy: RadioBrowserNetworkPolicy = RadioBrowserNetworkPolicy(),
    private val nanoTime: () -> Long = System::nanoTime,
    private val resolve: (() -> Boolean) -> List<String> = ::resolveMirrors,
    private val executor: Executor = dnsWorkers,
    private val shuffle: (List<String>) -> List<String> = { it.shuffled() },
) {
    private val lock = Any()
    private var cache: Cache? = null
    private var active: Refresh? = null

    suspend fun discover(): List<String> {
        currentCoroutineContext().ensureActive()
        val (refresh, launch) = synchronized(lock) {
            val now = nanoTime()
            cache?.let { cached ->
                if (policy.cacheLifetime.remainingSince(cached.completedAt, now) > Duration.ZERO) {
                    return cached.hosts
                }
            }
            val current = active
            if (current != null && remaining(current, now) > Duration.ZERO) {
                current.waiters++
                current to false
            } else {
                Refresh(now).also { active = it } to true
            }
        }

        try {
            if (launch) startRefresh(refresh)
            val result = withTimeoutOrNull(remaining(refresh, nanoTime())) { refresh.result.await() }
            currentCoroutineContext().ensureActive()
            return (result ?: throw discoveryFailure()).getOrThrow()
        } finally {
            synchronized(lock) {
                refresh.waiters--
                if (refresh.waiters == 0 && active === refresh) active = null
            }
        }
    }

    private fun startRefresh(refresh: Refresh) {
        try {
            executor.execute {
                val stillNeeded = {
                    synchronized(lock) {
                        active === refresh && remaining(refresh, nanoTime()) > Duration.ZERO
                    }
                }
                if (!stillNeeded()) return@execute
                val result = try {
                    val hosts = resolve(stillNeeded).mapNotNull(::normalizeMirror).distinct()
                    if (hosts.isEmpty()) Result.failure(discoveryFailure())
                    else Result.success(shuffle(hosts))
                } catch (failure: CancellationException) {
                    Result.failure(failure)
                } catch (failure: IOException) {
                    Result.failure(discoveryFailure(failure))
                } catch (failure: SecurityException) {
                    Result.failure(discoveryFailure(failure))
                }
                finishRefresh(refresh, result)
            }
        } catch (failure: RejectedExecutionException) {
            finishRefresh(refresh, Result.failure(discoveryFailure(failure)))
        }
    }

    private fun finishRefresh(refresh: Refresh, result: Result<List<String>>) {
        synchronized(lock) {
            val now = nanoTime()
            if (active !== refresh || remaining(refresh, now) <= Duration.ZERO) return
            result.getOrNull()?.let { cache = Cache(it, now) }
            active = null
        }
        refresh.result.complete(result)
    }

    private fun remaining(refresh: Refresh, now: Long): Duration =
        policy.discoveryTimeout.remainingSince(refresh.startedAt, now)

    private class Refresh(val startedAt: Long) {
        var waiters = 1
        val result = CompletableDeferred<Result<List<String>>>()
    }

    private data class Cache(val hosts: List<String>, val completedAt: Long)

    private companion object {
        // A resolver on API 24 may ignore cancellation while blocked in the platform.
        // Two workers allow a new lookup while one obsolete lookup finishes. There is no queue.
        val dnsWorkers = ThreadPoolExecutor(0, 2, 30, TimeUnit.SECONDS, SynchronousQueue()) { work ->
            Thread(work, "TuneScape DNS").apply { isDaemon = true }
        }
    }
}

private const val DIRECTORY_HOST = "all.api.radio-browser.info"
private const val MIRROR_SUFFIX = ".api.radio-browser.info"
private val dnsLabel = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")

private fun resolveMirrors(stillNeeded: () -> Boolean): List<String> =
    InetAddress.getAllByName(DIRECTORY_HOST).asSequence()
        .takeWhile { stillNeeded() }
        .map { it.canonicalHostName }
        .toList()

internal fun normalizeMirror(value: String): String? {
    if (value.any { it !in '0'..'9' && it !in 'A'..'Z' && it !in 'a'..'z' && it != '-' && it != '.' }) {
        return null
    }
    val host = value.removeSuffix(".").lowercase()
    return host.takeIf {
        it.length <= 253 && it.endsWith(MIRROR_SUFFIX) && it != DIRECTORY_HOST &&
            it.split('.').all(dnsLabel::matches)
    }
}

private fun discoveryFailure(cause: Throwable? = null) =
    RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.DISCOVERY, cause = cause)
