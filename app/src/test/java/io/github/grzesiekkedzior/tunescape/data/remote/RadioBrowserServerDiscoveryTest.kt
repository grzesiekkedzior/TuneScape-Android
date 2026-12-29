package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RadioBrowserServerDiscoveryTest {
    @Test
    fun `normalizes valid mirrors before deduplication and ordering`() = runBlocking {
        val discovery = RadioBrowserServerDiscovery(
            executor = Executor { it.run() },
            resolve = { listOf("DE1.API.RADIO-BROWSER.INFO.", "de1.api.radio-browser.info", NL) },
            shuffle = { it.reversed() },
        )

        assertEquals(listOf(NL, DE), discovery.discover())
    }

    @Test
    fun `rejects invalid names literals foreign domains and the DNS directory`() {
        val rejected = listOf(
            "", "127.0.0.1", "2001:db8::1", "[::1]", "de1", "api.radio-browser.info",
            "all.api.radio-browser.info.", "de1.api.radio-browser.info.evil.example",
            "de1api.radio-browser.info", "www.radio-browser.info", " de1.api.radio-browser.info",
            "http://de1.api.radio-browser.info", "de1.api.radio-browser.info:443",
            "de_1.api.radio-browser.info", "-de1.api.radio-browser.info", "de1-.api.radio-browser.info",
            "de1..api.radio-browser.info", "de1.api.radio-browser.info..",
            "ł.api.radio-browser.info", "K.api.radio-browser.info",
            "${"a".repeat(64)}.api.radio-browser.info",
            List(5) { "a".repeat(52) }.joinToString(".") + ".api.radio-browser.info",
        )

        rejected.forEach { assertEquals(it, null, normalizeMirror(it)) }
    }

    @Test
    fun `empty and unusable results fail discovery without caching them`() = runBlocking {
        val replies = ArrayDeque(listOf(emptyList(), listOf("192.0.2.1"), listOf(DE)))
        val discovery = RadioBrowserServerDiscovery(
            executor = Executor { it.run() },
            resolve = { replies.removeFirst() },
        )

        expectFailure(Kind.DISCOVERY) { discovery.discover() }
        expectFailure(Kind.DISCOVERY) { discovery.discover() }
        assertEquals(listOf(DE), discovery.discover())
    }

    @Test
    fun `DNS failure retains its cause without exposing its message`() = runBlocking {
        val cause = UnknownHostException("private diagnostic")
        val discovery = RadioBrowserServerDiscovery(
            executor = Executor { it.run() },
            resolve = { throw cause },
        )

        val failure = expectFailure(Kind.DISCOVERY) { discovery.discover() }
        assertSame(cause, failure.cause)
        assertFalse(failure.message.orEmpty().contains("private diagnostic"))
    }

    @Test
    fun `DNS completion after the discovery budget does not populate the cache`() = runBlocking {
        val clock = TestClock()
        var refreshes = 0
        val discovery = RadioBrowserServerDiscovery(
            nanoTime = clock::now,
            executor = Executor { it.run() },
            resolve = {
                if (++refreshes == 1) clock.advance(3.seconds)
                listOf(DE)
            },
        )

        expectFailure(Kind.DISCOVERY) { discovery.discover() }
        assertEquals(listOf(DE), discovery.discover())
        assertEquals(2, refreshes)
    }

    @Test
    fun `construction does no DNS and results expire at their monotonic TTL`() = runBlocking {
        val clock = TestClock()
        var lookups = 0
        val discovery = RadioBrowserServerDiscovery(
            nanoTime = clock::now,
            executor = Executor { it.run() },
            resolve = { listOf(if (++lookups == 1) DE else NL) },
        )
        assertEquals(0, lookups)
        val first = discovery.discover()
        clock.advance(9.minutes)
        assertSame(first, discovery.discover())
        assertEquals(1, lookups)
        clock.advance(1.minutes)

        val second = discovery.discover()
        assertNotSame(first, second)
        assertEquals(listOf(NL), second)
        assertEquals(2, lookups)
    }

    @Test
    fun `concurrent waiters share one refresh and receive the same result`() = runBlocking {
        val executor = ManualExecutor()
        val discovery = RadioBrowserServerDiscovery(executor = executor, resolve = { listOf(DE) })
        val first = async(start = CoroutineStart.UNDISPATCHED) { discovery.discover() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { discovery.discover() }

        assertEquals(1, executor.pending.size)
        executor.runNext()
        assertEquals(listOf(DE), first.await())
        assertSame(first.await(), second.await())
    }

    @Test
    fun `cancelling the first waiter leaves the shared DNS refresh available to its peer`() = runBlocking {
        val executor = ManualExecutor()
        val discovery = RadioBrowserServerDiscovery(executor = executor, resolve = { listOf(DE) })
        val first = async(start = CoroutineStart.UNDISPATCHED) { discovery.discover() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { discovery.discover() }

        first.cancelAndJoin()
        assertTrue(first.isCancelled)
        assertEquals(1, executor.pending.size)
        executor.runNext()
        assertEquals(listOf(DE), second.await())
    }

    @Test
    fun `a queued refresh with no waiters does not start DNS`() = runBlocking {
        val executor = ManualExecutor()
        var lookups = 0
        val discovery = RadioBrowserServerDiscovery(executor = executor, resolve = { ++lookups; listOf(DE) })
        val only = async(start = CoroutineStart.UNDISPATCHED) { discovery.discover() }
        only.cancelAndJoin()

        executor.runNext()
        assertEquals(0, lookups)
    }

    @Test
    fun `late results from cancelled or expired refreshes cannot alter the new cache`() {
        for (expire in listOf(false, true)) runBlocking {
            val executor = ManualExecutor()
            val clock = TestClock()
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            val lookups = AtomicInteger()
            val discovery = RadioBrowserServerDiscovery(
                executor = executor,
                nanoTime = clock::now,
                resolve = {
                    if (lookups.incrementAndGet() == 1) {
                        entered.countDown()
                        assertTrue(release.await(3, TimeUnit.SECONDS))
                        listOf(DE)
                    } else {
                        listOf(NL)
                    }
                },
            )
            val first = async(start = CoroutineStart.UNDISPATCHED) { discovery.discover() }
            val oldWorker = thread(start = true, isDaemon = true, block = executor.takeNext()::run)
            try {
                assertTrue(entered.await(3, TimeUnit.SECONDS))
                if (expire) clock.advance(3.seconds) else first.cancelAndJoin()
                val second = async(start = CoroutineStart.UNDISPATCHED) { discovery.discover() }
                executor.runNext()
                assertEquals(listOf(NL), second.await())
                first.cancelAndJoin()
            } finally {
                release.countDown()
                oldWorker.join(3000)
            }
            assertFalse(oldWorker.isAlive)
            assertEquals(listOf(NL), discovery.discover())
        }
    }

    @Test
    fun `DNS pool rejects a third blocking lookup instead of queueing obsolete work`() = runBlocking {
        val entered = listOf(CountDownLatch(1), CountDownLatch(1))
        val release = CountDownLatch(1)
        val calls = AtomicInteger()
        val discovery = RadioBrowserServerDiscovery(resolve = {
            entered[calls.getAndIncrement()].countDown()
            release.await(5, TimeUnit.SECONDS)
            listOf(DE)
        })
        try {
            repeat(2) { index ->
                val waiter = async(start = CoroutineStart.UNDISPATCHED) { discovery.discover() }
                assertTrue(entered[index].await(3, TimeUnit.SECONDS))
                waiter.cancelAndJoin()
            }
            val failure = expectFailure(Kind.DISCOVERY) { discovery.discover() }
            assertTrue(failure.cause is RejectedExecutionException)
            assertEquals(2, calls.get())
        } finally {
            release.countDown()
        }
    }

    private class ManualExecutor : Executor {
        val pending = ArrayDeque<Runnable>()

        override fun execute(command: Runnable) {
            pending.addLast(command)
        }

        fun takeNext() = pending.removeFirst()

        fun runNext() = takeNext().run()
    }
}

internal class TestClock {
    private var nanos = 0L

    fun now(): Long = nanos

    fun advance(duration: Duration) {
        nanos += duration.inWholeNanoseconds
    }
}

internal suspend fun expectFailure(kind: Kind, action: suspend () -> Any): RadioBrowserNetworkException {
    try {
        action()
    } catch (failure: RadioBrowserNetworkException) {
        assertEquals(kind, failure.kind)
        return failure
    }
    throw AssertionError("Expected ${kind.name}.")
}

internal const val DE = "de1.api.radio-browser.info"
internal const val NL = "nl1.api.radio-browser.info"
