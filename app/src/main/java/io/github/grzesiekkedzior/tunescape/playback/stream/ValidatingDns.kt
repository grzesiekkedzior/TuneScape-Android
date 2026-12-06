package io.github.grzesiekkedzior.tunescape.playback.stream

import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import java.io.Closeable
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutorService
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
) : Dns, Closeable {
    private val lock = Any()
    private val waiting = mutableSetOf<Future<List<InetAddress>>>()
    private var closed = false

    override fun lookup(hostname: String): List<InetAddress> {
        val task = synchronized(lock) {
            if (closed) fail(Kind.DnsFailure)
            try {
                workers.submit<List<InetAddress>> {
                    literalAddress(hostname)?.let(::listOf) ?: lookup.lookup(hostname)
                }.also(waiting::add)
            } catch (_: RejectedExecutionException) {
                fail(Kind.DnsFailure)
            }
        }
        try {
            val addresses = task.get(timeoutMillis, TimeUnit.MILLISECONDS)
            synchronized(lock) {
                if (closed) fail(Kind.DnsFailure)
                if (addresses.isEmpty() || addresses.size > 16) fail(Kind.DnsFailure)
                if (addresses.any { !PublicAddressPolicy.allows(it) }) fail(Kind.ProhibitedDestination)
                return addresses.toList()
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            fail(Kind.DnsFailure)
        } catch (_: CancellationException) {
            fail(Kind.DnsFailure)
        } catch (_: TimeoutException) {
            fail(Kind.DnsFailure)
        } catch (_: java.util.concurrent.ExecutionException) {
            fail(Kind.DnsFailure)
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

    private fun fail(kind: Kind): Nothing = throw StreamDnsException(PlaybackFailure(kind))
}
