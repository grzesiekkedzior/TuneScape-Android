package io.github.grzesiekkedzior.tunescape.ui

import android.graphics.Rect
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.playback.refreshPlayerViewport
import io.github.grzesiekkedzior.tunescape.ui.discover.CountryDirectory
import io.github.grzesiekkedzior.tunescape.ui.theme.TuneScapeTheme
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class CountryIndexAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = SearchUiDriver()

    @Test
    fun rotatingTheProductionDirectoryCancelsAnInProgressIndexTouch() {
        val countries = listOf(Country("AR", "Argentina"), Country("PL", "Poland"), Country("SE", "Sweden"))
        val requests = AtomicInteger()
        val app = ui.app
        val previous = app.stationRepositoryForTest
        app.stationRepositoryForTest = object : FixtureStationRepository {
            override suspend fun getPopularStations(limit: Int, offset: Int) = emptyList<RadioStation>()
            override suspend fun searchStations(query: String, limit: Int, offset: Int) = emptyList<RadioStation>()
            override suspend fun getCountries() = countries.also { requests.incrementAndGet() }
            override suspend fun getTags() = emptyList<StationTag>()
            override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int): List<RadioStation> =
                error("An index gesture must not open a station list")
            override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = emptyList<RadioStation>()
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                try {
                    ui.click("Countries")
                    ui.text("Argentina")
                    val rail = Rect().also { indexNode().getBoundsInScreen(it) }
                    val x = rail.centerX().toFloat()
                    val y = rail.centerY().toFloat()
                    val start = SystemClock.uptimeMillis()
                    awaitFocus(scenario)
                    send(start, MotionEvent.ACTION_DOWN, x, y)
                    ui.text("P")
                    scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                    ui.await {
                        var landscape = false
                        scenario.onActivity { landscape = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
                        landscape
                    }
                    indexNode()
                    ui.await { !ui.visible("P") }
                    // Rotation may have cancelled the injected stream before this cleanup event.
                    send(start, MotionEvent.ACTION_CANCEL, x, y, requireDelivery = false)
                    assertEquals(1, requests.get())
                } finally {
                    scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
                    ui.await {
                        var portrait = false
                        scenario.onActivity { portrait = it.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
                        portrait
                    }
                }
            }
        } finally {
            app.stationRepositoryForTest = previous
        }
    }

    @Test
    fun touchHoldReverseReleaseAndCancellationKeepTheIndexStable() {
        val countries = listOf("Argentina", "Poland", "Sweden").flatMapIndexed { group, name ->
            List(18) { index -> Country("${'A' + group}${'A' + index}", "$name ${index + 1}") }
        }
        val opened = AtomicInteger()
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    TuneScapeTheme {
                        Box(Modifier.semantics { testTagsAsResourceId = true }) {
                            CountryDirectory(countries, rememberLazyListState(), { opened.incrementAndGet() }) {}
                        }
                    }
                }
            }
            ui.text("Argentina 1")
            awaitFocus(scenario)
            val bounds = Rect().also { indexNode().getBoundsInScreen(it) }
            val x = bounds.centerX().toFloat()
            val upper = (bounds.top + bounds.height() / 6).toFloat()
            val middle = bounds.centerY().toFloat()
            val lower = (bounds.bottom - bounds.height() / 6).toFloat()
            val evidence = InstrumentationRegistry.getArguments().getString("stage1i2aEvidence") == "true"
            if (evidence) ui.capture("country-index-normal", "stage-1i2a")
            var start = SystemClock.uptimeMillis()
            send(start, MotionEvent.ACTION_DOWN, x, middle)
            ui.text("Poland 1")
            awaitPreview(true)
            if (evidence) ui.capture("country-index-hold", "stage-1i2a")
            val interactions = if (evidence) 52 else 4
            repeat(interactions) { step ->
                send(start, MotionEvent.ACTION_MOVE, x, if (step % 2 == 0) lower else upper)
            }
            ui.text("Argentina 1")
            assertEquals(bounds, Rect().also { indexNode().getBoundsInScreen(it) })
            send(start, MotionEvent.ACTION_UP, x - 100, upper)
            awaitPreview(false)

            start = SystemClock.uptimeMillis()
            send(start, MotionEvent.ACTION_DOWN, x, lower)
            ui.text("Sweden 1")
            awaitPreview(true)
            send(start, MotionEvent.ACTION_CANCEL, x, lower)
            awaitPreview(false)
            assertEquals(0, opened.get())
            assertEquals(3, indexNode().actionList.count { it.label?.startsWith("Jump to ") == true })
        }
    }

    private fun indexNode(): android.view.accessibility.AccessibilityNodeInfo {
        ui.await {
            refreshPlayerViewport()
            ui.nodes().any { it.contentDescription == "Country alphabetical index" }
        }
        return ui.nodes().first { it.contentDescription == "Country alphabetical index" }
    }

    private fun awaitPreview(visible: Boolean) = ui.await {
        refreshPlayerViewport()
        ui.nodes().any { it.viewIdResourceName == "country-index-preview" } == visible
    }

    private fun awaitFocus(scenario: ActivityScenario<*>) = ui.await {
        var focused = false
        scenario.onActivity { focused = it.hasWindowFocus() }
        focused
    }

    private fun send(start: Long, action: Int, x: Float, y: Float, requireDelivery: Boolean = true) {
        val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0)
        try {
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            val delivered = instrumentation.uiAutomation.injectInputEvent(event, true)
            if (requireDelivery) assertTrue("MotionEvent $action was rejected", delivered)
        } finally {
            event.recycle()
        }
    }
}
