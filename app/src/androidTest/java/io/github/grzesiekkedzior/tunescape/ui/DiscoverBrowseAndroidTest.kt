package io.github.grzesiekkedzior.tunescape.ui

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationTag
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.*
import org.junit.Test

class DiscoverBrowseAndroidTest {
    private val ui = SearchUiDriver()

    @Test
    fun countriesLoadOnDemandAndGlobalSearchRestoresACachedNestedPage() = withCache { directory ->
        val release = CompletableDeferred<Unit>()
        val repo = BrowseFixture().apply {
            countries = {
                release.await()
                listOf(Country("PL", "Poland", 74), Country("DE", "Germany", 102))
            }
        }
        val png = artworkFixture(92, 48, Color.MAGENTA, transparent = true)
        val artwork = StationArtworkStore(directory, fetch = { _, request, bytes ->
            request()
            bytes(png.size.toLong())
            EncodedArtwork(png, "image/png")
        })
        withActivity(repo, artwork) { scenario ->
            ui.text("Browse Fixture Popular")
            ui.await { artwork.stats().decoded == 1 }
            assertEquals(listOf("popular"), repo.calls)
            val began = SystemClock.elapsedRealtime()
            ui.click("Countries")
            ui.text("Loading countries…")
            capture("03-country-loading")
            release.complete(Unit)
            ui.text("Poland")
            val directoryMs = SystemClock.elapsedRealtime() - began
            ui.text("74 stations")
            capture("01-countries")
            val countryBegan = SystemClock.elapsedRealtime()
            ui.click("Poland")
            ui.text("Country Fixture PL")
            val countryMs = SystemClock.elapsedRealtime() - countryBegan
            val initialBounds = bounds("Country Fixture PL")
            ui.text("Long country fixture radio with metadata")
            ui.await { artwork.stats().memoryHits >= 1 }
            assertEquals(1, artwork.stats().requests)
            assertEquals(initialBounds, bounds("Country Fixture PL"))
            capture("02-country-detail")
            ui.replace("jazz")
            ui.text("Global Browse Search")
            capture("10-nested-search")
            ui.click("Clear search")
            ui.text("Country Fixture PL")
            capture("11-nested-restored")
            scenario.recreate()
            ui.text("Country Fixture PL")
            capture("12-recreated")
            back()
            ui.text("74 stations")
            assertEquals(listOf("popular", "countries", "country:PL", "search:jazz"), repo.calls)
            evidence("country_directory_ms=$directoryMs country_page_ms=$countryMs artwork_requests=${artwork.stats().requests}" +
                " artwork_memory_hits=${artwork.stats().memoryHits} peak_artwork_active=${artwork.stats().queue.peakActive}")
        }
    }

    @Test
    fun countriesExposeAnErrorAndRetryTheSameDirectory() {
        val failures = AtomicInteger()
        val repo = BrowseFixture().apply {
            countries = {
                if (failures.incrementAndGet() == 1) throw RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.DISCOVERY)
                listOf(Country("PL", "Poland"))
            }
        }
        withActivity(repo) {
            ui.text("Browse Fixture Popular")
            ui.click("Countries")
            ui.text("Could not reach the station directory.")
            capture("04-country-error")
            ui.click("Retry")
            ui.text("Poland")
            ui.click("Popular")
            ui.text("Browse Fixture Popular")
            assertEquals(2, repo.calls.count { it == "countries" })
            assertEquals(1, repo.calls.count { it == "popular" })
        }
    }

    @Test
    fun curatedGridRequestsEachExactFilterAndRetainsTheAllPage() {
        val retired = AtomicInteger()
        val repo = BrowseFixture().apply {
            tags = { tag ->
                if (tag == "bebop") {
                    try {
                        awaitCancellation()
                    } finally {
                        retired.incrementAndGet()
                    }
                }
                listOf(station("tag-$tag", "Genre Fixture $tag", null))
            }
        }
        withActivity(repo) {
            ui.text("Browse Fixture Popular")
            ui.click("Genres")
            ui.text("Browse genres")
            capture("05-genres")
            val begin = SystemClock.elapsedRealtime()
            ui.click("Jazz")
            ui.text("Genre Fixture jazz")
            val genreMs = SystemClock.elapsedRealtime() - begin
            capture("06-genre-detail")
            val subBegin = SystemClock.elapsedRealtime()
            ui.click("Smooth Jazz")
            ui.text("Genre Fixture smooth jazz")
            val subgenreMs = SystemClock.elapsedRealtime() - subBegin
            capture("07-subgenre")
            ui.click("Bebop")
            ui.await { "tag:bebop" in repo.calls }
            ui.click("Swing")
            ui.text("Genre Fixture swing")
            ui.await { retired.get() == 1 }
            assertFalse(ui.visible("Genre Fixture bebop"))
            ui.click("All")
            ui.text("Genre Fixture jazz")
            ui.click("Back")
            ui.text("Browse genres")
            assertEquals(listOf("popular", "tag:jazz", "tag:smooth jazz", "tag:bebop", "tag:swing"), repo.calls)
            evidence("genre_page_ms=$genreMs subgenre_page_ms=$subgenreMs retired_subgenres=${retired.get()}")
        }
    }

    @Test
    fun tagDirectoryRemainsBoundedAndExactTagsHandleEmptyErrorAndRetention() {
        val attempts = AtomicInteger()
        val repo = BrowseFixture().apply {
            tagDirectory = {
                listOf(StationTag("amber", 5), StationTag("empty"), StationTag("Électro", 29))
            }
            tags = { name ->
                when (name) {
                    "empty" -> emptyList()
                    "Électro" -> if (attempts.incrementAndGet() == 1) {
                        throw RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.DISCOVERY)
                    } else listOf(station("exact", "Exact Unicode Tag Fixture", null))
                    else -> error("Unexpected tag")
                }
            }
        }
        withActivity(repo) {
            ui.text("Browse Fixture Popular")
            ui.click("Genres")
            val directoryBegan = SystemClock.elapsedRealtime()
            reveal(ui, "All Tags")
            ui.click("All Tags")
            ui.text("Partial directory · limit 500")
            ui.text("Électro")
            val directoryMs = SystemClock.elapsedRealtime() - directoryBegan
            capture("08-tags")
            replaceTagFilter(ui, "empty")
            ui.await { !ui.visible("amber") }
            clickTagRow(ui, "empty")
            ui.text("No matching stations.")
            back()
            ui.text("Partial directory · limit 500")
            replaceTagFilter(ui, "élec")
            val tagBegan = SystemClock.elapsedRealtime()
            clickTagRow(ui, "Électro")
            ui.text("Could not reach the station directory.")
            ui.click("Retry")
            ui.text("Exact Unicode Tag Fixture")
            val tagMs = SystemClock.elapsedRealtime() - tagBegan
            capture("09-tag-detail")
            ui.click("Back")
            ui.text("Partial directory · limit 500")
            assertEquals(listOf("popular", "tags", "tag:empty", "tag:Électro", "tag:Électro"), repo.calls)
            evidence("tag_directory_with_grid_scroll_ms=$directoryMs tag_page_with_retry_ms=$tagMs " +
                "threads=${File("/proc/self/task").list()?.size} fds=${File("/proc/self/fd").list()?.size} pss_kib=${Debug.getPss()}")
        }
    }

    private fun bounds(label: String) = Rect().also { rect ->
        ui.nodes().first { it.text?.toString() == label }.getBoundsInScreen(rect)
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("browseEvidence") == "true") ui.capture(name, "stage-1f4")
    }

    private fun evidence(message: String) {
        if (InstrumentationRegistry.getArguments().getString("browseEvidence") == "true") Log.i("TuneScapeBrowseFixture", message)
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
            ui.app.stationArtworkForTest = null
            ui.app.stationRepositoryForTest = null
        }
    }

    private class BrowseFixture : FixtureStationRepository {
        val calls = CopyOnWriteArrayList<String>()
        var countries: suspend () -> List<Country> = { listOf(Country("PL", "Poland")) }
        var tagDirectory: suspend () -> List<StationTag> = { emptyList() }
        var tags: suspend (String) -> List<RadioStation> = { emptyList() }

        override suspend fun getPopularStations(limit: Int, offset: Int) =
            listOf(station("popular", "Browse Fixture Popular")).also { calls += "popular" }
        override suspend fun searchStations(query: String, limit: Int, offset: Int) =
            listOf(station("global", "Global Browse Search", null)).also { calls += "search:$query" }
        override suspend fun getCountries(): List<Country> {
            calls += "countries"
            return countries()
        }
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) =
            listOf(station("shared", "Country Fixture ${country.code}"),
                station("long", "Long country fixture radio with metadata", null)).also { calls += "country:${country.code}" }
        override suspend fun getTags(): List<StationTag> {
            calls += "tags"
            return tagDirectory()
        }
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int): List<RadioStation> {
            calls += "tag:$tag"
            return tags(tag)
        }
    }

    private companion object {
        fun station(id: String, name: String, url: String? = "https://fixture.example/browse.png") =
            RadioStation(id, name, "https://fixture.example/live", faviconUrl = url,
                tags = listOf("Alternative", "Community"), codec = "MP3", bitrate = 128)
    }
}

internal fun reveal(ui: SearchUiDriver, label: String, orderedLabels: List<String> = emptyList(), maximumScrolls: Int = 56) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val wantedIndex = orderedLabels.indexOf(label)
    repeat(maximumScrolls) {
        if (ui.visible(label)) return
        val visible = ui.nodes().toList()
        val firstIndex = visible.mapNotNull { node ->
            node.text?.toString()?.let(orderedLabels::indexOf)?.takeIf { it >= 0 }
        }.minOrNull()
        val forward = firstIndex == null || wantedIndex < 0 || firstIndex <= wantedIndex
        val viewport = visible.filter(AccessibilityNodeInfo::isScrollable)
            .map { node -> Rect().also(node::getBoundsInScreen) }
            .maxByOrNull { it.height() }?.takeIf { it.height() > 200 }
        val bounds = viewport ?: Rect().also(checkNotNull(automation.rootInActiveWindow)::getBoundsInScreen)
        val x = bounds.centerX()
        val upper = if (viewport == null) bounds.top + bounds.height() * 43 / 100 else bounds.top + bounds.height() / 8
        val lower = if (viewport == null) bounds.top + bounds.height() * 82 / 100 else bounds.bottom - bounds.height() / 8
        val start = if (forward) lower else upper
        val end = if (forward) upper else lower
        android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(
            "input swipe $x $start $x $end 360",
        )).use { it.readBytes() }
        SystemClock.sleep(250)
    }
    ui.text(label)
}

internal fun replaceTagFilter(ui: SearchUiDriver, value: String) {
    val args = Bundle().apply {
        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
    }
    ui.await {
        val label = ui.nodes().firstOrNull { it.contentDescription?.toString() == "Find a tag" }
        val editor = generateSequence(label) { it.parent }.firstOrNull { it.className?.toString() == "android.widget.EditText" }
        editor?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) == true
    }
}

internal fun clickTagRow(ui: SearchUiDriver, label: String) {
    ui.await {
        ui.nodes().filter { it.text?.toString() == label }.any { node ->
            val ancestry = generateSequence(node) { it.parent }.toList()
            ancestry.none { it.className?.toString() == "android.widget.EditText" } &&
                ancestry.firstOrNull(AccessibilityNodeInfo::isClickable)
                    ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }
}

private fun back() {
    assertTrue(InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
}
