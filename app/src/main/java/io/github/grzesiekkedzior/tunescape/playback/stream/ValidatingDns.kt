package io.github.grzesiekkedzior.tunescape.playback.stream

import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.ResolverFailure
import java.io.Closeable
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutorService
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import okhttp3.Dns

internal class StreamDnsException(val failure: PlaybackFailure) : UnknownHostException(failure.kind.name)

/** The platform resolver can outlive interruption. The owner shares two workers and no queue. */
internal fun streamResolverWorkers(): ExecutorService = ThreadPoolExecutor(
    2, 2, 0, TimeUnit.MILLISECONDS, SynchronousQueue(),
) { work -> Thread(work, "TuneScape stream DNS").apply { isDaemon = true } }

internal class ValidatingDns(
    private val workers: ExecutorService,
    private val lookup: Dns = Dns.SYSTEM,
    private val timeoutMillis: Long = 3_000,
    private val answerLimit: Int = MAX_DIAL_CANDIDATES,
) : Dns, Closeable {
    private val lock = Any()
    private val waiting = mutableSetOf<Future<List<InetAddress>>>()
    private var closed = false

    override fun lookup(hostname: String): List<InetAddress> {
        val task = synchronized(lock) {
            if (closed) fail(ResolverFailure.Cancelled)
            try {
                workers.submit<List<InetAddress>> {
                    literalAddress(hostname)?.let(::listOf) ?: lookup.lookup(hostname)
                }.also(waiting::add)
            } catch (_: RejectedExecutionException) {
                fail(ResolverFailure.Saturated)
            }
        }
        try {
            val addresses = task.get(timeoutMillis, TimeUnit.MILLISECONDS)
            synchronized(lock) {
                if (closed) fail(ResolverFailure.Cancelled)
                if (addresses.isEmpty() || addresses.size > answerLimit) fail(ResolverFailure.UnusableAnswer)
                if (addresses.any { !PublicAddressPolicy.allows(it) }) {
                    fail(ResolverFailure.RejectedAddress, Kind.ProhibitedDestination)
                }
                // Check even the untried tail before limiting the number of socket candidates.
                return addresses.distinct().take(MAX_DIAL_CANDIDATES)
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            fail(ResolverFailure.Cancelled)
        } catch (_: CancellationException) {
            fail(ResolverFailure.Cancelled)
        } catch (_: TimeoutException) {
            fail(ResolverFailure.Timeout)
        } catch (error: ExecutionException) {
            fail(if (error.cause is UnknownHostException) ResolverFailure.UnknownHost else ResolverFailure.Failed)
        } finally {
            task.cancel(true)
            synchronized(lock) { waiting.remove(task) }
        }
    }

    override fun close() {
        val tasks = synchronized(lock) {
            closed = true
            waiting.toList().also { waiting.clear() }
        }
        tasks.forEach { it.cancel(true) }
    }

    private fun fail(reason: ResolverFailure, kind: Kind = Kind.DnsFailure): Nothing =
        throw StreamDnsException(PlaybackFailure(kind, resolverFailure = reason))

    private companion object { const val MAX_DIAL_CANDIDATES = 16 }
}
