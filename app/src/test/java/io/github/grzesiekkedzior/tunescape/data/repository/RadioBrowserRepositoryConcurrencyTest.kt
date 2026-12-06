package io.github.grzesiekkedzior.tunescape.data.repository

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserJsonDecoder
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserRemoteDataSource
import java.io.FilterReader
import java.io.StringReader
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ThreadContextElement
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserRepositoryConcurrencyTest {
    @Test
    fun checksCancellationBeforeStartingAnyRemoteOperation() = runBlocking {
        val transport = CatalogTransport { error("Cancelled request started transport") }
        val request = async(start = CoroutineStart.UNDISPATCHED) {
            currentCoroutineContext().job.cancel()
            transport.repository.getCountries()
        }
        repositoryFailure<CancellationException> { request.await() }
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun preservesTransportCancellationWithoutDecodingOrRetrying() = runBlocking {
        val cancellation = CancellationException("Controlled cancellation")
        val transport = CatalogTransport { throw cancellation }
        val caught = repositoryFailure<CancellationException> { transport.repository.getPopularStations() }
        assertSame(cancellation, caught)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun preventsDecodingWhenCancellationArrivesAfterTransport() = runBlocking {
        val task = async(start = CoroutineStart.UNDISPATCHED) {
            val job = currentCoroutineContext().job
            val repository = RadioBrowserStationRepository(RadioBrowserRemoteDataSource(
                get = { _, _, _ ->
                    job.cancel()
                    stationPayload()
                },
                decoder = RadioBrowserJsonDecoder { error("Cancelled operation opened the decoder reader") },
            ))
            repository.getPopularStations()
        }
        repositoryFailure<CancellationException> { task.await() }
        assertTrue(task.isCancelled)
    }

    @Test
    fun closesTheProductionDecoderReaderAfterCancellationAndDoesNotPublishRecords() = runBlocking {
        var closed = false
        var position = 0
        val task = async(start = CoroutineStart.UNDISPATCHED) {
            val job = currentCoroutineContext().job
            val document = "[" + (stationJson() + ",").repeat(200) + stationJson() + "]"
            val reader = object : FilterReader(StringReader(document)) {
                override fun read(target: CharArray, offset: Int, length: Int): Int {
                    val count = super.read(target, offset, minOf(length, 1))
                    if (count > 0) position += count
                    if (position == 250) job.cancel()
                    return count
                }

                override fun close() {
                    super.close()
                    closed = true
                }
            }
            val repository = RadioBrowserStationRepository(RadioBrowserRemoteDataSource(
                get = { _, _, _ -> document.encodeToByteArray() },
                decoder = RadioBrowserJsonDecoder { reader },
            ))
            repository.getPopularStations()
        }
        repositoryFailure<CancellationException> { task.await() }
        assertTrue(closed)
        assertTrue(position in 250..500)
    }

    @Test
    fun doesNotPublishAResultWhenCancellationArrivesAtMappingDispatch() = runBlocking {
        val transport = CatalogTransport { stationPayload() }
        val context = CancelOnMappingDispatch()
        val task = async {
            context.requestJob = currentCoroutineContext().job
            withContext(context) { transport.repository.getPopularStations() }
        }
        repositoryFailure<CancellationException> { task.await() }
        assertTrue(task.isCancelled)
        assertEquals(2, context.cpuEntries.get())
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun concurrentSearchesReturnTheirOwnResultsWhileAnotherOperationCompletes() = runBlocking {
        withTimeout(5_000) {
            val enteredFirst = CompletableDeferred<Unit>()
            val enteredSecond = CompletableDeferred<Unit>()
            val releaseFirst = CompletableDeferred<Unit>()
            val releaseSecond = CompletableDeferred<Unit>()
            val transport = CatalogTransport { request ->
                when (request.query["name"]) {
                    "first" -> {
                        enteredFirst.complete(Unit)
                        releaseFirst.await()
                        stationPayload(FIRST_STATION, "First result")
                    }
                    "second" -> {
                        enteredSecond.complete(Unit)
                        releaseSecond.await()
                        stationPayload(SECOND_STATION, "Second result")
                    }
                    else -> """[{"name":"PL"}]""".encodeToByteArray()
                }
            }
            val first = async { transport.repository.searchStations("first") }
            val second = async { transport.repository.searchStations("second") }
            enteredFirst.await()
            enteredSecond.await()
            assertEquals("PL", transport.repository.getCountries().single().code)
            releaseSecond.complete(Unit)
            assertEquals(SECOND_STATION, second.await().single().id)
            releaseFirst.complete(Unit)
            assertEquals(FIRST_STATION, first.await().single().id)
            assertEquals(3, transport.requests.size)
        }
    }

    @Test
    fun cancellingOneSearchDoesNotCancelAnotherCaller() = runBlocking {
        withTimeout(5_000) {
            val enteredFirst = CompletableDeferred<Unit>()
            val enteredSecond = CompletableDeferred<Unit>()
            val releaseSecond = CompletableDeferred<Unit>()
            val transport = CatalogTransport { request ->
                if (request.query["name"] == "cancel me") {
                    enteredFirst.complete(Unit)
                    awaitCancellation()
                } else {
                    enteredSecond.complete(Unit)
                    releaseSecond.await()
                    stationPayload(SECOND_STATION)
                }
            }
            val first = async { transport.repository.searchStations("cancel me") }
            val second = async { transport.repository.searchStations("keep me") }
            enteredFirst.await()
            enteredSecond.await()
            first.cancel()
            repositoryFailure<CancellationException> { first.await() }
            assertTrue(second.isActive)
            releaseSecond.complete(Unit)
            assertEquals(SECOND_STATION, second.await().single().id)
            assertEquals(2, transport.requests.size)
        }
    }

    private class CancelOnMappingDispatch :
        AbstractCoroutineContextElement(Key), ThreadContextElement<Unit> {
        companion object Key : CoroutineContext.Key<CancelOnMappingDispatch>

        val cpuEntries = AtomicInteger()
        lateinit var requestJob: Job

        override fun updateThreadContext(context: CoroutineContext) {
            if (context[ContinuationInterceptor] === Dispatchers.Default && cpuEntries.incrementAndGet() == 2) {
                requestJob.cancel()
            }
        }

        override fun restoreThreadContext(context: CoroutineContext, oldState: Unit) = Unit
    }
}
