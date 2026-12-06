package io.github.grzesiekkedzior.tunescape.data.mapper

import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserStationDto
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RadioBrowserMappingCancellationTest {
    @Test
    fun checksCancellationBeforeProcessingInput() = runBlocking {
        val input = decoded(object : AbstractList<RadioBrowserStationDto>() {
            override val size = 1
            override fun get(index: Int): RadioBrowserStationDto = error("Cancelled mapping read a record")
        })
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            val job = currentCoroutineContext()[Job] ?: error("Missing test job")
            job.cancel()
            RadioBrowserStationMapper.map(input)
        }
        expectCancellation { result.await() }
    }

    @Test
    fun checksCancellationBetweenRecordsOnCpuDispatcherWithoutReturningPartialBatch() = runBlocking {
        val caller = Thread.currentThread()
        val accesses = mutableListOf<Int>()
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            val job = currentCoroutineContext()[Job] ?: error("Missing test job")
            val input = object : AbstractList<RadioBrowserStationDto>() {
                override val size = 100
                override fun get(index: Int): RadioBrowserStationDto {
                    assertNotEquals(caller, Thread.currentThread())
                    accesses.add(index)
                    if (index == 2) job.cancel()
                    return stationFixture()
                }
            }
            RadioBrowserStationMapper.map(decoded(input))
        }
        expectCancellation { result.await() }
        assertEquals(listOf(0, 1, 2), accesses)
    }

    @Test
    fun checksCancellationInsideOneLargeTag() {
        val cancelled = Job()
        var probes = 0
        assertThrows(CancellationException::class.java) {
            normalizeStationTags("a".repeat(1_000_000)) {
                if (++probes == 3) cancelled.cancel()
                cancelled.ensureActive()
            }
        }
        assertEquals(3, probes)
    }

    @Test
    fun returnsReadOnlySnapshotsWithoutMutatingTheDtosOrAliasingTheSource() = runBlocking<Unit> {
        val original = stationFixture().copy(tags = " Rock , ROCK ")
        val input = mutableListOf(original)
        val mapped = RadioBrowserStationMapper.map(decoded(input))
        assertEquals(" Rock , ROCK ", input.single().tags)
        input[0] = original.copy(name = "Replaced")
        assertEquals("Station", mapped.records.single().name)
        val tags = mapped.records.single().tags
        assertEquals(listOf("rock"), tags)
        assertThrows(UnsupportedOperationException::class.java) { (mapped.records as MutableList<RadioStation>).clear() }
        assertThrows(UnsupportedOperationException::class.java) { (tags as MutableList<String>).add("mutated") }
    }

    private suspend fun expectCancellation(block: suspend () -> Any) {
        try {
            block()
        } catch (_: CancellationException) {
            return
        }
        throw AssertionError("Expected mapping cancellation.")
    }
}
