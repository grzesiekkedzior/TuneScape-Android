package io.github.grzesiekkedzior.tunescape.ui

import android.accessibilityservice.AccessibilityService
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.ui.discover.DiscoverViewModel
import io.github.grzesiekkedzior.tunescape.ui.discover.SearchUiState
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.*
import org.junit.Test

class CatalogPaginationAndroidTest {
    private val ui = SearchUiDriver()

    @Test
    fun popularAppendsKeepsRowsOnFailureAndRetainsPositionAfterRecreation() = withCache { directory ->
        val gate = CompletableDeferred<Unit>()
        val recovery = AtomicInteger()
        val seed = artworkFixture(92, 48, Color.MAGENTA, transparent = true)
        val artwork = StationArtworkStore(directory, fetch = { _, request, bytes ->
            request()
            bytes(seed.size.toLong())
            EncodedArtwork(seed, "image/png")
        })
        val fixture = PaginationFixture { key, offset ->
            check(key == "Popular")
            when (offset) {
                0 -> rows(key, offset, 1..48, art = true)
                50 -> {
                    gate.await()
                    rows(key, offset, 48..97, art = true)
                }
                100 -> if (recovery.incrementAndGet() == 1) {
                    throw RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.HTTP, statusCode = 502)
                } else rows(key, offset, 98..106, raw = 9, art = true)
                else -> error("Unexpected remote offset")
            }
        }
        withActivity(fixture, artwork) { scenario ->
            ui.text("Popular fixture 1")
            capture("01-initial-popular")
            val before = resources()
            assertEquals(listOf(0), fixture.offsets("Popular"))
            revealStation("Popular", 48, 48)
            ui.await { fixture.offsets("Popular") == listOf(0, 50) }
            reveal(ui, "Loading more stations…", maximumScrolls = 5)
            assertTrue(ui.visible("Popular fixture 48"))
            capture("03-append-loading")
            val released = SystemClock.elapsedRealtime()
            gate.complete(Unit)
            ui.await { !ui.visible("Loading more stations…") }
            val appended = visibleAppended("Popular", 49..97)
            evidence("popular_gate_release_to_visible_ms=${SystemClock.elapsedRealtime() - released}")
            capture("02-popular-appended")
            scenario.recreate()
            ui.text(appended)
            assertEquals(listOf(0, 50), fixture.offsets("Popular"))
            reveal(ui, "Retry")
            assertTrue(ui.visible("Popular fixture 97"))
            capture("04-append-error")
            val retry = SystemClock.elapsedRealtime()
            ui.click("Retry")
            ui.await { !ui.visible("Retry") }
            visibleAppended("Popular", 98..106)
            evidence("retry_to_visible_ms=${SystemClock.elapsedRealtime() - retry}")
            capture("05-retry-recovery")
            revealStation("Popular", 106, 106)
            capture("08-completed")
            val after = resources()
            assertEquals(listOf(0, 50, 100, 100), fixture.offsets("Popular"))
            assertFalse(ui.visible("Loading more stations…"))
            assertFalse(ui.visible("Retry"))
            ui.await { artwork.stats().decoded == 1 && artwork.stats().memoryHits > 0 }
            val stats = artwork.stats()
            assertEquals(1, stats.requests)
            assertEquals(1, stats.queue.peakActive)
            evidence("popular_retained_unique=106 cross_page_duplicates=1 artwork_requests=${stats.requests}" +
                " artwork_memory_hits=${stats.memoryHits} artwork_peak=${stats.queue.peakActive} before={$before} after={$after}")
        }
    }

    @Test
    fun searchAppendsAndReplacingTheQueryCancelsItsNextWindow() {
        val retired = AtomicInteger()
        val fixture = PaginationFixture { key, offset ->
            when {
                key == "Popular" || key == "news" -> rows(key, offset, 1..2, raw = 2)
                key == "jazz" && offset == 0 -> rows(key, offset, 1..50)
                key == "jazz" && offset == 50 -> rows(key, offset, 51..100)
                key == "jazz" && offset == 100 -> try {
                    awaitCancellation()
                } finally {
                    retired.incrementAndGet()
                }
                else -> error("Unexpected search window")
            }
        }
        withActivity(fixture) { scenario ->
            ui.text("Popular fixture 1")
            ui.replace("jazz")
            ui.text("jazz fixture 1")
            hideKeyboardBeforeScrolling(scenario)
            scrollToRequestedOffset(fixture, "jazz", 50)
            try {
                visibleAppended("jazz", 51..100, long = true)
            } catch (failure: IllegalStateException) {
                scenario.onActivity { activity ->
                    val search = ViewModelProvider.create(activity)[DiscoverViewModel::class.java].searchState.value
                    val count = (search as? SearchUiState.Content)?.stations?.size
                    val ime = ViewCompat.getRootWindowInsets(activity.window.decorView)
                        ?.isVisible(WindowInsetsCompat.Type.ime())
                    Log.i("TuneScapePaginationFixture",
                        "search_state=${search.javaClass.simpleName} rows=$count keyboard=$ime offsets=${fixture.offsets("jazz")}")
                }
                if (InstrumentationRegistry.getArguments().getString("paginationDiagnostics") == "true") {
                    runCatching { ui.capture("search-viewport-stall", "stage-1f6") }
                }
                throw failure
            }
            capture("06-search-appended")
            reveal(ui, "Loading more stations…")
            ui.replace("news")
            ui.text("news fixture 1")
            ui.await { retired.get() == 1 }
            assertFalse(ui.visible("jazz fixture 100"))
            ui.click("Clear search")
            ui.text("Popular fixture 1")
            assertEquals(listOf(0, 50, 100), fixture.offsets("jazz"))
            assertEquals(listOf(0), fixture.offsets("news"))
            assertEquals(listOf(0), fixture.offsets("Popular"))
            evidence("cancelled_search_appends=${retired.get()}")
        }
    }

    @Test
    fun adaptiveSearchRetainsQueryPagesAndScrollPositionAcrossRotation() {
        val fixture = PaginationFixture { key, offset ->
            when {
                key == "Popular" -> rows(key, offset, 1..2, raw = 2)
                key == "jazz" && offset == 0 -> rows(key, offset, 1..50)
                key == "jazz" && offset == 50 -> rows(key, offset, 51..55, raw = 5)
                else -> error("Unexpected search window $key $offset")
            }
        }
        withActivity(fixture) { scenario ->
            ui.text("Popular fixture 1")
            ui.replace("jazz")
            ui.text("jazz fixture 1")
            hideKeyboardBeforeScrolling(scenario)
            scrollToRequestedOffset(fixture, "jazz", 50)
            visibleAppended("jazz", 51..55, long = true)
            fun assertRetained(orientation: Int, mode: String) {
                ui.await {
                    var sameOrientation = false
                    scenario.onActivity { activity ->
                        sameOrientation = activity.resources.configuration.orientation == orientation
                    }
                    sameOrientation && freshViewportNodes().any { it.viewIdResourceName == mode }
                }
                ui.await { freshViewportNodes().any { node ->
                    node.text?.toString()?.removePrefix("jazz fixture ")?.toIntOrNull()?.let { it >= 40 } == true
                } }
                scenario.onActivity { activity ->
                    val search = ViewModelProvider.create(activity)[DiscoverViewModel::class.java].searchState.value
                    assertEquals(55, (search as SearchUiState.Content).stations.size)
                }
                assertEquals("jazz", ui.editor().text.toString())
                assertEquals(listOf(0, 50), fixture.offsets("jazz"))
            }
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            assertRetained(Configuration.ORIENTATION_LANDSCAPE, "dual-pane-layout")
            scenario.recreate()
            assertRetained(Configuration.ORIENTATION_LANDSCAPE, "dual-pane-layout")
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            assertRetained(Configuration.ORIENTATION_PORTRAIT, "compact-layout")
        }
    }

    @Test
    fun browseWindowsKeepCountryGenreSubgenreAndExactTagCriteria() {
        val retired = AtomicInteger()
        val tagAttempts = AtomicInteger()
        val fixture = PaginationFixture { key, offset ->
            if (key == "Popular") rows(key, offset, 1..2, raw = 2)
            else if (offset == 0) rows(key, offset, 1..50)
            else if (key == "ambient" && tagAttempts.incrementAndGet() == 1) {
                try {
                    awaitCancellation()
                } finally {
                    retired.incrementAndGet()
                }
            } else rows(key, offset, 51..55, raw = 5)
        }
        withActivity(fixture) {
            ui.text("Popular fixture 1")
            ui.click("Countries")
            ui.click("Poland")
            revealStation("PL", 51, 55)
            capture("07-country-appended")
            ui.click("Genres")
            ui.click("Jazz")
            revealStation("jazz", 51, 55)
            systemBack()
            ui.click("Jazz")
            ui.click("Smooth Jazz")
            revealStation("smooth jazz", 51, 55)
            systemBack()
            reveal(ui, "All Tags")
            ui.click("All Tags")
            clickTagRow(ui, "ambient")
            reveal(ui, "Loading more stations…")
            ui.click("Settings")
            ui.text("GPL-3.0-only")
            ui.await { retired.get() == 1 }
            ui.click("Discover")
            revealStation("ambient", 51, 55)
            for (key in listOf("PL", "jazz", "smooth jazz")) assertEquals(listOf(0, 50), fixture.offsets(key))
            assertEquals(listOf(0, 50, 50), fixture.offsets("ambient"))
            evidence("cancelled_navigation_appends=${retired.get()}")
        }
    }

    private fun withActivity(
        repository: StationRepository,
        artwork: StationArtworkStore? = null,
        block: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        ui.app.stationRepositoryForTest = repository
        ui.app.stationArtworkForTest = artwork
        try {
            ActivityScenario.launch(MainActivity::class.java).use(block)
        } finally {
            ui.app.stationRepositoryForTest = null
            ui.app.stationArtworkForTest = null
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("paginationEvidence") == "true") ui.capture(name, "stage-1f5a")
    }

    private fun revealStation(query: String, index: Int, expectedCount: Int) {
        reveal(ui, "$query fixture $index", (1..expectedCount).map { "$query fixture $it" }, maximumScrolls = 24)
    }

    private fun visibleAppended(query: String, expectedIndices: IntRange, long: Boolean = false): String {
        val expected = expectedIndices.map { "$query fixture $it" }.toSet()
        val maximumSwipes = if (long) 12 else 8
        repeat(maximumSwipes + 1) { swipes ->
            freshViewportNodes().mapNotNull { it.text?.toString() }.firstOrNull { it in expected }?.let { return it }
            if (swipes < maximumSwipes) swipeRows(long)
        }
        error("No appended row is visible. Screen text: " +
            freshViewportNodes().mapNotNull { it.text?.toString() }.joinToString())
    }

    private fun scrollToRequestedOffset(fixture: PaginationFixture, query: String, offset: Int) {
        repeat(24) {
            if (offset in fixture.offsets(query)) return
            swipeRows(long = true)
        }
        error("Scrolling $query did not request offset $offset. Requests: ${fixture.offsets(query)}")
    }

    private fun hideKeyboardBeforeScrolling(scenario: ActivityScenario<MainActivity>) {
        val ime = WindowInsetsCompat.Type.ime()
        scenario.onActivity { activity ->
            WindowCompat.getInsetsController(activity.window, activity.window.decorView).hide(ime)
        }
        ui.await {
            var visible = true
            scenario.onActivity { activity ->
                visible = ViewCompat.getRootWindowInsets(activity.window.decorView)?.isVisible(ime) == true
            }
            !visible
        }
    }

    private fun swipeRows(long: Boolean) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val viewport = freshViewportNodes().filter(AccessibilityNodeInfo::isScrollable)
            .map { Rect().also(it::getBoundsInScreen) }.maxByOrNull { it.height() }?.takeIf { it.height() > 200 }
        val bounds = viewport ?: Rect().also(checkNotNull(automation.rootInActiveWindow)::getBoundsInScreen)
        val x = bounds.centerX()
        val bottom = if (viewport == null) bounds.top + bounds.height() * 82 / 100
        else bounds.bottom - bounds.height() / 8
        val upper = when {
            viewport == null -> bounds.top + bounds.height() * 43 / 100
            long -> bounds.top + bounds.height() / 8
            else -> bounds.top + bounds.height() * 5 / 8
        }
        ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand("input swipe $x $bottom $x $upper 380"),
        ).use { it.readBytes() }
        SystemClock.sleep(250)
    }

    private fun freshViewportNodes(): Sequence<AccessibilityNodeInfo> {
        // API 37 can return rows from before the last gesture even after the new rows have drawn.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
        }
        return ui.nodes()
    }

    private fun systemBack() {
        assertTrue(InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
        ui.text("Browse genres")
    }

    private companion object {
        fun rows(key: String, offset: Int, indices: IntRange, raw: Int = 50, art: Boolean = false): StationPage {
            val rows = indices.map {
                RadioStation("$key-$it", "$key fixture $it", "https://fixture.invalid/live",
                    faviconUrl = "https://fixture.invalid/shared.png".takeIf { art })
            }
            return StationPage(rows, offset, 50, raw, raw - rows.size, 0)
        }

        fun resources() = "pss_kib=${Debug.getPss()} threads=${File("/proc/self/task").list()?.size}" +
            " fds=${File("/proc/self/fd").list()?.size}"

        fun evidence(value: String) {
            if (InstrumentationRegistry.getArguments().getString("paginationEvidence") == "true") {
                Log.i("TuneScapePaginationFixture", value)
            }
        }
    }

    private class PaginationFixture(
        private val response: suspend (String, Int) -> StationPage,
    ) : StationRepository {
        private val requests = CopyOnWriteArrayList<Pair<String, Int>>()
        fun offsets(query: String) = requests.filter { it.first == query }.map { it.second }

        override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
            assertEquals(50, limit)
            val key = when (query) {
                StationQuery.Popular -> "Popular"
                is StationQuery.ByName -> query.name
                is StationQuery.ByCountry -> query.country.code
                is StationQuery.ByTag -> query.name
            }
            requests += key to offset
            val started = SystemClock.elapsedRealtime()
            return response(key, offset).also {
                evidence("query=$key offset=$offset limit=$limit raw=${it.rawRecordCount} mapped=${it.stations.size}" +
                    " rejected=${it.rejectedRecordCount} page_duplicates=${it.duplicateRecordCount} next=${it.nextOffset}" +
                    " repository_ms=${SystemClock.elapsedRealtime() - started}")
            }
        }

        override suspend fun getCountries() = listOf(Country("PL", "Poland", 55))
        override suspend fun getTags() = listOf(StationTag("ambient", 55))
        override suspend fun getPopularStations(limit: Int, offset: Int) = error("Unexpected legacy query")
        override suspend fun searchStations(query: String, limit: Int, offset: Int) = error("Unexpected legacy query")
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = error("Unexpected legacy query")
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = error("Unexpected legacy query")
    }
}
