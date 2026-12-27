package io.github.grzesiekkedzior.tunescape.data.favorites

import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecentlyPlayedAndroidTest {
    private val ui = SearchUiDriver()

    private fun station(id: Int) = RadioStation("id-$id", "Radio $id", "https://radio.example.org/$id")

    @Test
    fun concurrentWritesReorderTrimAndSurviveReopen() = runBlocking {
        val file = File.createTempFile("history", ".db", ui.app.cacheDir)
        val history = RecentlyPlayedRepository(ui.app) { file }
        val reopened = RecentlyPlayedRepository(ui.app) { file }
        try {
            coroutineScope {
                repeat(30) { launch(Dispatchers.Default) { history.record(station(it)).join() } }
            }
            assertEquals(30, history.state.value.stations.map { it.id }.distinct().size)
            history.clear().join()
            repeat(52) { history.record(station(it)) }
            history.record(station(10).copy(name = "Updated")).join()
            val expected = (listOf(10) + (51 downTo 2).filter { it != 10 }).map { station(it).id }
            assertEquals(expected, history.state.value.stations.map { it.id })
            history.close()
            reopened.load().join()
            assertEquals(expected, reopened.state.value.stations.map { it.id })
            assertEquals("Updated", reopened.stationForPlayback("id-10")?.name)
            reopened.clear().join()
            assertNull(reopened.stationForPlayback("id-10"))
            assertEquals(emptyList<String>(), reopened.state.value.stations)
        } finally {
            history.close()
            reopened.close()
            file.delete()
        }
    }

    @Test
    fun emptyPopulatedCancelAndConfirm() = runBlocking {
        val history = ui.app.history
        val evidence = InstrumentationRegistry.getArguments().getString("historyEvidence") == "true"
        fun capture(name: String) {
            if (evidence) ui.capture(name, "stage-1k")
        }
        history.clear().join()
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.click("History")
            ui.text("Stations will appear here once playback starts.")
            capture("empty")
            listOf("Baltic Radio", "Studio North", "Radio Panorama", "Jazz Avenue", "Radio Horizon").forEachIndexed { id, name ->
                history.record(station(id).copy(name = name, tags = listOf("Radio", "Live"))).join()
            }
            ui.text("Radio Horizon")
            capture("populated")
            ui.click("Clear history")
            ui.text("Clear listening history?")
            capture("confirmation")
            ui.click("Cancel")
            ui.text("Radio Horizon")
            ui.click("Clear history")
            ui.text("Clear listening history?")
            ui.click("Clear history")
            ui.text("Stations will appear here once playback starts.")
            assertEquals(0, history.state.value.stations.size)
        }
    }
}
