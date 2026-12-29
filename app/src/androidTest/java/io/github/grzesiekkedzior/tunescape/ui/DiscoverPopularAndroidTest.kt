package io.github.grzesiekkedzior.tunescape.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.data.remote.CatalogSocketFixture
import io.github.grzesiekkedzior.tunescape.data.remote.COUNTRIES
import io.github.grzesiekkedzior.tunescape.data.remote.MIRROR_A
import io.github.grzesiekkedzior.tunescape.data.remote.STATIONS
import io.github.grzesiekkedzior.tunescape.data.remote.enqueueJson
import io.github.grzesiekkedzior.tunescape.data.remote.recorded
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import org.junit.Assert.*
import org.junit.Test

class DiscoverPopularAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
    private val accessibility get() = instrumentation.uiAutomation

    @Test
    fun loadsControlledHttpsPageAndRetainsItAcrossRecreationAndTabs() = CatalogSocketFixture().use { fixture ->
        val mirror = fixture.server(MIRROR_A)
        mirror.enqueueJson(POPULATED)
        val showPage = CompletableDeferred<Unit>()
        val real = fixture.repository(fixture.api(MIRROR_A))
        val repository = object : StationRepository by real {
            override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
                val mapped = real.getStationPage(query, limit, offset)
                if (query == StationQuery.Popular) showPage.await()
                return mapped
            }
        }

        withActivity(repository) { scenario ->
            text("Loading popular stations…")
            assertFalse(visible("No popular stations are available right now."))
            text("Settings")
            capture("01-loading-fixture")
            val url = mirror.recorded().url
            assertEquals(STATIONS, url.encodedPath)
            assertEquals("50", url.queryParameter("limit"))
            assertEquals("0", url.queryParameter("offset"))
            assertEquals("clickcount", url.queryParameter("order"))
            assertEquals("true", url.queryParameter("reverse"))
            assertEquals("true", url.queryParameter("hidebroken"))

            recreateWhileLoading()
            text("Loading popular stations…")
            assertEquals(1, mirror.requestCount)
            assertTrue(showPage.complete(Unit))
            text("Fixture Radio")
            text("rock · alternative")
            text("MP3 · 192 kbps")
            text(LONG_NAME)
            assertFalse(visible("Retired duplicate"))
            assertFalse(visible("Invalid record"))
            assertFalse(visible("https://fixture.invalid/live"))
            assertTrue(nodes().any { it.contentDescription == "Play" && it.isEnabled })
            assertTrue(nodes().any { it.contentDescription == "Add to favorites" && it.isEnabled })
            assertFalse(nodes().any { it.contentDescription == "Stop" })
            capture("02-mapped-fixture")
            capture("06-long-incomplete-fixture")

            scenario.recreate()
            text("Fixture Radio")
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            text("Fixture Radio")
            click("Favorites")
            text("No favorite stations yet.")
            click("Settings")
            text("GPL-3.0-only")
            click("Discover")
            text("Fixture Radio")
            mirror.enqueueJson("""[{"name":"PL","stationcount":17}]""")
            click("Countries")
            text("Poland")
            assertEquals(COUNTRIES, mirror.recorded().url.encodedPath)
            click("Genres")
            text("Browse genres")
            click("Popular")
            text("Fixture Radio")
            assertEquals(2, mirror.requestCount)
        }
    }

    private fun recreateWhileLoading() {
        val monitor = ActivityLifecycleMonitorRegistry.getInstance()
        val resumed = CountDownLatch(1)
        lateinit var previous: MainActivity
        val callback = ActivityLifecycleCallback { activity, stage ->
            if (stage == Stage.RESUMED && activity is MainActivity && activity !== previous) resumed.countDown()
        }
        // The spinner can keep the main queue busy while ActivityScenario waits for global idleness.
        instrumentation.runOnMainSync {
            previous = monitor.getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().single()
            monitor.addLifecycleCallback(callback)
            previous.recreate()
        }
        try {
            assertTrue("Recreated Popular Activity never resumed", resumed.await(10, TimeUnit.SECONDS))
        } finally {
            instrumentation.runOnMainSync { monitor.removeLifecycleCallback(callback) }
        }
    }

    @Test
    fun showsSuccessfulEmptyPageSeparatelyFromAnError() = CatalogSocketFixture().use { fixture ->
        val mirror = fixture.server(MIRROR_A)
        mirror.enqueueJson()
        withActivity(fixture.repository(fixture.api(MIRROR_A))) {
            text("No popular stations are available right now.")
            assertFalse(visible("Could not reach the station directory."))
            text("Retry")
            assertEquals(1, mirror.requestCount)
            capture("03-empty-fixture")
        }
    }

    @Test
    fun retriesAfterControlledDiscoveryFailureAndRendersRecoveredPage() = CatalogSocketFixture().use { fixture ->
        val mirror = fixture.server(MIRROR_A)
        mirror.enqueueJson("""[{"stationuuid":"${FIRST_ID}","name":"Recovered Fixture Radio","url":"https://fixture.invalid/live"}]""")
        val attempts = AtomicInteger()
        val api = fixture.api(MIRROR_A, resolve = {
            if (attempts.incrementAndGet() == 1) emptyList() else listOf(MIRROR_A)
        })
        withActivity(fixture.repository(api)) {
            text("Could not reach the station directory.")
            assertEquals(0, mirror.requestCount)
            capture("04-network-error-fixture")
            click("Retry")
            text("Recovered Fixture Radio")
            assertEquals(2, attempts.get())
            assertEquals(1, mirror.requestCount)
            assertFalse(visible("Retry"))
            capture("05-retry-recovery-fixture")
        }
    }

    @Test
    fun navigationCancelsPendingHttpsCallAndReturnStartsOneNewRequest() = CatalogSocketFixture().use { fixture ->
        val mirror = fixture.server(MIRROR_A)
        mirror.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
        mirror.enqueueJson(POPULATED)
        val allowRequest = CompletableDeferred<Unit>()
        val real = fixture.repository(fixture.api(MIRROR_A))
        val repository = object : StationRepository by real {
            override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
                if (query == StationQuery.Popular) allowRequest.await()
                return real.getStationPage(query, limit, offset)
            }
        }
        withActivity(repository) {
            text("Loading popular stations…")
            assertTrue(allowRequest.complete(Unit))
            mirror.recorded()
            click("Settings")
            text("GPL-3.0-only")
            val retired = fixture.endedCalls.poll(5, TimeUnit.SECONDS)
            assertNotNull(retired)
            assertTrue(retired?.isCanceled() == true)
            assertEquals(1, mirror.requestCount)
            click("Discover")
            text("Fixture Radio")
            assertEquals(2, mirror.requestCount)
        }
    }

    private fun withActivity(
        repository: StationRepository,
        block: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        app.stationRepositoryForTest = repository
        try {
            ActivityScenario.launch(MainActivity::class.java).use(block)
        } finally {
            app.stationRepositoryForTest = null
        }
    }

    private fun nodes(): Sequence<AccessibilityNodeInfo> {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            accessibility.clearCache()
        }
        return accessibility.rootInActiveWindow?.let(::tree) ?: emptySequence()
    }

    private fun tree(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        for (index in 0 until node.childCount) node.getChild(index)?.let { yieldAll(tree(it)) }
    }

    private fun visible(label: String) = nodes().any { it.isVisibleToUser && it.text?.toString() == label }

    private fun text(label: String): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 14_000
        do {
            nodes().firstOrNull { it.isVisibleToUser && it.text?.toString() == label }?.let { return it }
            SystemClock.sleep(60)
        } while (SystemClock.uptimeMillis() < deadline)
        error("Missing accessibility text: $label")
    }

    private fun click(label: String) {
        val clickable = generateSequence(text(label)) { it.parent }.firstOrNull { it.isClickable }
        assertTrue("Clickable accessibility action for $label",
            clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("discoverEvidence") != "true") return
        val directory = File(app.filesDir, "stage-1f2").apply { mkdirs() }
        instrumentation.waitForIdleSync()
        // The accessibility tree can publish the new text before its frame reaches the display.
        SystemClock.sleep(250)
        val image = checkNotNull(accessibility.takeScreenshot())
        try {
            File(directory, "$name.png").outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            image.recycle()
        }
    }

    private companion object {
        const val FIRST_ID = "a18f24d9-8001-46c1-8c43-404ab0a52225"
        const val LONG_NAME = "Żółć 東京 — The International Alternative Music and Independent Radio Broadcast"
        val POPULATED = """
            [
              {"stationuuid":"$FIRST_ID","name":"Fixture Radio","url":"https://fixture.invalid/live","tags":"Rock,Alternative","codec":"mp3","bitrate":192},
              {"stationuuid":"$FIRST_ID","name":"Retired duplicate","url":"https://fixture.invalid/other"},
              {"stationuuid":"045d80b4-bba4-498c-84de-756d033fadca","name":"$LONG_NAME","url":"https://fixture.invalid/long"},
              {"stationuuid":"9949e240-f64b-4ff9-a349-e3aa9a142421","name":"Invalid record"}
            ]
        """.trimIndent()
    }
}
