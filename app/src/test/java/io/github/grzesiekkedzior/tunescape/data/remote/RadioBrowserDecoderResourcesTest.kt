package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException.Kind
import java.io.Reader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserDecoderResourcesTest {
    @Test
    fun opensReaderOffCallerThreadAndClosesItAfterSuccess() = runBlocking {
        val caller = Thread.currentThread()
        val reader = TrackingReader("[{}]")
        val decoder = RadioBrowserJsonDecoder {
            assertNotEquals(caller, Thread.currentThread())
            reader
        }
        assertEquals(1, decoder.decodeStations(byteArrayOf(1)).records.size)
        assertTrue(reader.closed)
    }

    @Test
    fun closesReaderAndStripsSensitiveParserDiagnosticsOnFailure() = runBlocking {
        val reader = TrackingReader("""[{"private-token-name":"secret-url","name":{"secret-property":"\q"}}]""")
        val decoder = RadioBrowserJsonDecoder { reader }
        val failure = expectDecodingFailure(Kind.INVALID_JSON) { decoder.decodeStations(byteArrayOf(1)) }
        assertTrue(reader.closed)
        assertEquals("The Radio Browser response contains invalid JSON or Unicode.", failure.message)
        assertNull(failure.cause)
        assertTrue(failure.suppressed.isEmpty())
    }

    @Test
    fun rejectsInvalidSizesBeforeOpeningTheReader() = runBlocking<Unit> {
        val decoder = RadioBrowserJsonDecoder { error("Opened reader for invalid size") }
        expectDecodingFailure(Kind.INVALID_SIZE) { decoder.decodeStations(byteArrayOf()) }
        expectDecodingFailure(Kind.INVALID_SIZE) { decoder.decodeCountries(ByteArray(1024 * 1024 + 1)) }
        expectDecodingFailure(Kind.INVALID_SIZE) { decoder.decodeStations(ByteArray(4 * 1024 * 1024 + 1)) }
    }

    @Test
    fun closesReaderOnCancellationBetweenRecords() = runBlocking {
        assertStopsReading("[" + "{},".repeat(500) + "{}]", cancelAt = 19)
    }

    @Test
    fun closesReaderOnCancellationWithinAnUnknownNestedArray() = runBlocking {
        assertStopsReading("""[{"unknown":[""" + "0,".repeat(500) + "0]}]", cancelAt = 50)
    }

    private suspend fun assertStopsReading(document: String, cancelAt: Int) = kotlinx.coroutines.coroutineScope {
        lateinit var reader: TrackingReader
        val decode = async(start = CoroutineStart.UNDISPATCHED) {
            val job = currentCoroutineContext()[Job] ?: error("Missing test job")
            reader = TrackingReader(document) { position ->
                if (position == cancelAt) job.cancel(CancellationException("Test cancelled reading"))
            }
            RadioBrowserJsonDecoder { reader }.decodeStations(byteArrayOf(1))
        }
        try {
            decode.await()
            throw AssertionError("Expected decoding cancellation")
        } catch (_: CancellationException) {
            assertTrue(reader.closed)
            assertTrue("The reader continued past the cancellation checkpoint", reader.position <= cancelAt + 5)
        }
    }

    private class TrackingReader(
        private val document: String,
        private val afterRead: (Int) -> Unit = {},
    ) : Reader() {
        var position = 0
            private set
        var closed = false
            private set

        override fun read(target: CharArray, offset: Int, length: Int): Int {
            check(!closed)
            if (length == 0) return 0
            if (position == document.length) return -1
            target[offset] = document[position++]
            afterRead(position)
            return 1
        }

        override fun close() {
            closed = true
        }
    }
}
