package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException.Kind
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSocketCancellationTest {
    @Test
    fun observesConfiguredReadInactivityWithProductionDuration() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val first = fixture.server(MIRROR_A)
            val second = fixture.server(MIRROR_B)
            first.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            second.enqueueJson()
            val mark = TimeSource.Monotonic.markNow()
            assertEquals("[]", fixture.api(MIRROR_A, MIRROR_B).get(STATIONS, maxResponseBytes = 1024).decodeToString())
            val duration = mark.elapsedNow()
            assertTrue("Expected production read inactivity time", duration in 3.8.seconds..9.seconds)
            println("Stalled headers, production read timeout and failover: " + duration.inWholeMilliseconds + " ms")
            assertEquals(listOf(MIRROR_A, MIRROR_B), fixture.calls.map { it.request().url.host })
            assertEquals(1, first.requestCount)
            assertEquals(1, second.requestCount)
        }
    }

    @Test
    fun observesPerCallTimeoutAndOverallDeadlineOverActualSockets() = runBlocking {
        val short = RadioBrowserNetworkPolicy(readTimeout = 2.seconds, mirrorTimeout = 750.milliseconds, operationTimeout = 4.seconds)
        CatalogSocketFixture(policy = short).use { fixture ->
            val first = fixture.server(MIRROR_A)
            val second = fixture.server(MIRROR_B)
            first.enqueue(MockResponse.Builder().body("[" + " ".repeat(20_000) + "]").onResponseBody(SocketEffect.Stall).build())
            second.enqueueJson()
            val mark = TimeSource.Monotonic.markNow()
            assertEquals("[]", fixture.api(MIRROR_A, MIRROR_B).get(STATIONS, maxResponseBytes = 80_000).decodeToString())
            val duration = mark.elapsedNow()
            assertTrue(duration in 600.milliseconds..3.5.seconds)
            assertEquals(2, fixture.calls.size)
            assertNotNull(fixture.endedCalls.poll(5, TimeUnit.SECONDS))
            println("Stalled body, per-call timeout and failover: " + duration.inWholeMilliseconds + " ms")
        }

        val clamped = RadioBrowserNetworkPolicy(readTimeout = 2.seconds, mirrorTimeout = 3.seconds, operationTimeout = 1.6.seconds)
        CatalogSocketFixture(policy = clamped).use { fixture ->
            val first = fixture.server(MIRROR_A)
            val second = fixture.server(MIRROR_B)
            val third = fixture.server(MIRROR_C)
            first.enqueue(MockResponse.Builder().code(503).build())
            second.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            val api = fixture.api(MIRROR_A, MIRROR_B, MIRROR_C)
            val mark = TimeSource.Monotonic.markNow()
            val failure = catalogFailure<RadioBrowserNetworkException> { api.get(COUNTRIES, maxResponseBytes = 1024) }
            val duration = mark.elapsedNow()
            assertEquals(Kind.DEADLINE, failure.kind)
            assertTrue(duration in 1.4.seconds..4.seconds)
            assertEquals(2, fixture.calls.size)
            assertEquals(0, third.requestCount)
            println("Two-attempt operation, clamped total deadline: " + duration.inWholeMilliseconds + " ms")
        }
    }

    @Test
    fun delayedBodyStillSucceedsWithinTheInactivityBudget() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            server.enqueue(MockResponse.Builder().body("[]").bodyDelay(80, TimeUnit.MILLISECONDS).build())
            val mark = TimeSource.Monotonic.markNow()
            assertEquals("[]", fixture.api(MIRROR_A).get(COUNTRIES, maxResponseBytes = 1024).decodeToString())
            assertTrue(mark.elapsedNow() >= 60.milliseconds)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun queuedAndHeaderCancellationCancelTheCallsAndPreventFailover() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val first = fixture.server(MIRROR_A)
            val other = fixture.server(MIRROR_B)
            fixture.client.dispatcher.maxRequests = 1
            first.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            val api = fixture.api(MIRROR_A, MIRROR_B)
            val waitingHeaders = async { api.get(STATIONS, maxResponseBytes = 1024) }
            withContext(Dispatchers.IO) { first.recorded() }
            val queued = async(start = CoroutineStart.UNDISPATCHED) { api.get(COUNTRIES, maxResponseBytes = 1024) }
            assertEquals(1, fixture.client.dispatcher.queuedCallsCount())
            queued.cancel()
            catalogFailure<CancellationException> { queued.await() }
            assertTrue(fixture.calls.last().isCanceled())
            waitingHeaders.cancel()
            catalogFailure<CancellationException> { waitingHeaders.await() }
            assertTrue(fixture.calls.first().isCanceled())
            repeat(2) { assertNotNull(withContext(Dispatchers.IO) { fixture.endedCalls.poll(5, TimeUnit.SECONDS) }) }
            assertEquals(1, first.requestCount)
            assertEquals(0, other.requestCount)
        }
    }

    @Test
    fun queuedCallUsesTheSameWallClockBudgetWithoutSendingAnotherHttpRequest() = runBlocking {
        val short = RadioBrowserNetworkPolicy(mirrorTimeout = 1.seconds, operationTimeout = 4.seconds)
        CatalogSocketFixture(policy = short).use { fixture ->
            val server = fixture.server(MIRROR_A)
            fixture.client.dispatcher.maxRequests = 1
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            val blocker = fixture.client.newCall(okhttp3.Request.Builder().url("https://$MIRROR_A/").build())
            // Hold the dispatcher slot until the queued catalog call reaches its own deadline.
            blocker.timeout().timeout(0, TimeUnit.MILLISECONDS)
            blocker.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) = Unit
                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) = response.close()
            })
            try {
                withContext(Dispatchers.IO) { server.recorded() }
                val mark = TimeSource.Monotonic.markNow()
                val failure = catalogFailure<RadioBrowserNetworkException> {
                    fixture.api(MIRROR_A).get(COUNTRIES, maxResponseBytes = 1024)
                }
                val elapsed = mark.elapsedNow()
                assertEquals(Kind.TIMEOUT, (failure.cause as RadioBrowserNetworkException).kind)
                assertTrue(elapsed in 850.milliseconds..3.seconds)
                assertTrue(fixture.calls.single().isCanceled())
                assertEquals(1, server.requestCount)
                println("Queued OkHttp call, cancellation before dispatch: " + elapsed.inWholeMilliseconds + " ms")
            } finally {
                blocker.cancel()
            }
        }
    }

    @Test
    fun cancellationDuringRetryDelayPreventsTheNextNetworkAttempt() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val first = fixture.server(MIRROR_A)
            val next = fixture.server(MIRROR_B)
            val delayEntered = CompletableDeferred<Unit>()
            first.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "1").build())
            val api = fixture.api(MIRROR_A, MIRROR_B, pause = {
                delayEntered.complete(Unit)
                awaitCancellation()
            })
            val request = async { api.get(STATIONS, maxResponseBytes = 1024) }
            delayEntered.await()
            request.cancel()
            catalogFailure<CancellationException> { request.await() }
            assertEquals(1, first.requestCount)
            assertEquals(0, next.requestCount)
            assertEquals(1, fixture.calls.size)
        }
    }

    @Test
    fun cachedDiscoveryExpiresAndEmptyOrTimedOutDiscoveryNeverConnects() = runBlocking {
        val clock = AtomicLong(0L)
        val short = RadioBrowserNetworkPolicy(discoveryTimeout = 160.milliseconds)
        CatalogSocketFixture(policy = short, nanoTime = clock::get).use { fixture ->
            val first = fixture.server(MIRROR_A)
            repeat(3) { first.enqueueJson() }
            val api = fixture.api(MIRROR_A)
            repeat(2) { api.get(COUNTRIES, maxResponseBytes = 1024) }
            assertEquals(1, fixture.resolutions.get())
            clock.addAndGet(601.seconds.inWholeNanoseconds)
            api.get(COUNTRIES, maxResponseBytes = 1024)
            assertEquals(2, fixture.resolutions.get())

            assertEquals(Kind.DISCOVERY, catalogFailure<RadioBrowserNetworkException> {
                fixture.api("foreign.invalid").get(COUNTRIES, maxResponseBytes = 1024)
            }.kind)
            val stop = CountDownLatch(1)
            val stalled = fixture.api(resolve = {
                stop.await(5, TimeUnit.SECONDS)
                listOf(MIRROR_A)
            })
            try {
                assertEquals(Kind.DISCOVERY, catalogFailure<RadioBrowserNetworkException> {
                    stalled.get(COUNTRIES, maxResponseBytes = 1024)
                }.kind)
            } finally {
                stop.countDown()
            }
            assertEquals(3, fixture.calls.size)
            assertEquals(3, first.requestCount)
        }
    }

    @Test
    fun discoveryWaitersShareRefreshAndOneCancellationDoesNotCancelAnother() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            server.enqueueJson()
            val started = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            val api = fixture.api(resolve = {
                started.complete(Unit)
                release.await(5, TimeUnit.SECONDS)
                listOf(MIRROR_A)
            })
            val first = async { api.get(STATIONS, maxResponseBytes = 1024) }
            started.await()
            val second = async(start = CoroutineStart.UNDISPATCHED) { api.get(COUNTRIES, maxResponseBytes = 1024) }
            first.cancel()
            catalogFailure<CancellationException> { first.await() }
            release.countDown()
            assertEquals("[]", second.await().decodeToString())
            assertEquals(COUNTRIES, server.recorded().url.encodedPath)
            assertEquals(1, fixture.resolutions.get())
            assertEquals(1, fixture.calls.size)
        }
    }

    @Test
    fun lastWaiterCancellationDiscardsLateDiscoveryAndPrecancelledCallDoesNothing() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val obsolete = fixture.server(MIRROR_A)
            val replacement = fixture.server(MIRROR_B)
            repeat(2) { replacement.enqueueJson() }
            val firstStarted = CompletableDeferred<Unit>()
            val releaseFirst = CountDownLatch(1)
            val api = fixture.api(resolve = {
                if (fixture.resolutions.get() == 1) {
                    firstStarted.complete(Unit)
                    releaseFirst.await(5, TimeUnit.SECONDS)
                    listOf(MIRROR_A)
                } else listOf(MIRROR_B)
            })
            val precancelled = async(start = CoroutineStart.UNDISPATCHED) {
                currentCoroutineContext().job.cancel()
                api.get(COUNTRIES, maxResponseBytes = 1024)
            }
            catalogFailure<CancellationException> { precancelled.await() }
            assertEquals(0, fixture.resolutions.get())

            val abandoned = async { api.get(COUNTRIES, maxResponseBytes = 1024) }
            firstStarted.await()
            abandoned.cancel()
            catalogFailure<CancellationException> { abandoned.await() }
            try {
                api.get(COUNTRIES, maxResponseBytes = 1024)
            } finally {
                releaseFirst.countDown()
            }
            api.get(COUNTRIES, maxResponseBytes = 1024)
            assertEquals(2, fixture.resolutions.get())
            assertEquals(0, obsolete.requestCount)
            assertEquals(2, replacement.requestCount)
        }
    }
}
