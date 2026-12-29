package io.github.grzesiekkedzior.tunescape.data.repository

import android.os.Looper
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserJsonDecoder
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserRemoteDataSource
import java.io.InputStreamReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class RadioBrowserRepositoryMainThreadTest {
    @Test
    fun repositoryCanBeCalledFromMainAndDecodesOffMain() = runBlocking {
        val main = Looper.getMainLooper().thread
        val repository = RadioBrowserStationRepository(RadioBrowserRemoteDataSource(
            get = { _, _, _ ->
                assertSame(main, Thread.currentThread())
                stationPayload(name = "Łódź 🎵")
            },
            decoder = RadioBrowserJsonDecoder { payload ->
                assertNotSame(main, Thread.currentThread())
                InputStreamReader(payload.inputStream(), Charsets.UTF_8)
            },
        ))
        val station = withContext(Dispatchers.Main) { repository.getPopularStations().single() }
        assertEquals("Łódź 🎵", station.name)
        assertEquals(listOf("rock"), station.tags)
    }
}
