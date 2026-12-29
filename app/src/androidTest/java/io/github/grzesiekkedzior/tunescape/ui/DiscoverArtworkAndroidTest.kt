package io.github.grzesiekkedzior.tunescape.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkException
import io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkFailure
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.*
import org.junit.Test

class DiscoverArtworkAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
    private val ui get() = instrumentation.uiAutomation

    @Test
    fun rendersInitialsThenFitsBothAspectRatiosWithoutMovingTheRow() = withCache { directory ->
        val release = CompletableDeferred<Unit>()
        val tallPng = artworkFixture(44, 108, Color.MAGENTA)
        val widePng = artworkFixture(108, 40, Color.CYAN, transparent = true)
        val store = StationArtworkStore(directory, fetch = { url, request, bytes ->
            request()
            release.await()
            val png = when (url.encodedPath) {
                "/tall" -> tallPng
                "/wide" -> widePng
                "/unavailable" -> throw ArtworkException(ArtworkFailure.Network)
                else -> error("A missing or rejected URL must not start a request")
            }
            bytes(png.size.toLong())
            EncodedArtwork(png, "image/png")
        })
        val stations = listOf(
            station(1, "Tall Fixture", "/tall"),
            station(2, "Missing Artwork", null),
            station(3, "Unavailable Artwork", "/unavailable"),
            station(4, LONG_STATION, "/wide"),
            station(5, "Rejected Artwork", "http://fixture.example/blocked"),
        )
        val start = SystemClock.elapsedRealtime()
        withActivity(stations, store) { scenario ->
            val initial = bounds("Tall Fixture")
            val rowsMs = SystemClock.elapsedRealtime() - start
            text("Popular stations")
            assertFalse(visible("Top stations"))
            assertTrue(nodes().any { it.contentDescription == "Play" && it.isEnabled })
            assertFalse(hasColor("Tall Fixture", Color.MAGENTA))
            capture("01-initials")
            release.complete(Unit)
            await { hasColor("Tall Fixture", Color.MAGENTA) }
            val artworkMs = SystemClock.elapsedRealtime() - start
            await { hasColor(LONG_STATION, Color.CYAN) }
            await { store.stats().queue.active == 0 }
            assertEquals(initial, bounds("Tall Fixture"))
            assertFalse(hasColor("Missing Artwork", Color.CYAN))
            assertFalse(hasColor("Unavailable Artwork", Color.CYAN))
            assertFalse(hasColor("Rejected Artwork", Color.MAGENTA))
            assertEquals(3, store.stats().requests)
            assertEquals(1, store.stats().failures.getValue(ArtworkFailure.Network))
            capture("02-mixed-aspect-ratios-and-fallbacks")
            scenario.recreate()
            await { hasColor("Tall Fixture", Color.MAGENTA) && hasColor(LONG_STATION, Color.CYAN) }
            assertEquals(3, store.stats().requests)
            assertTrue(store.stats().memoryHits >= 2)
            logEvidence("first_rows_ms=$rowsMs first_logo_ms=$artworkMs stats=${store.stats()}")
        }
    }

    @Test
    fun visibleRowsShareWorkAndReleaseObsoleteWorkOnScrollNavigationAndBackground() = withCache { directory ->
        val sharedStarts = AtomicInteger()
        val sharedStops = AtomicInteger()
        val allowShared = CompletableDeferred<Unit>()
        val firstPng = artworkFixture(48, 48, Color.MAGENTA)
        val otherPng = artworkFixture(48, 48, Color.CYAN)
        val store = StationArtworkStore(directory, fetch = { url, request, bytes ->
            request()
            val png = if (url.encodedPath == "/shared") {
                sharedStarts.incrementAndGet()
                try {
                    if (!allowShared.isCompleted) awaitCancellation()
                } finally {
                    sharedStops.incrementAndGet()
                }
                firstPng
            } else {
                otherPng
            }
            bytes(png.size.toLong())
            EncodedArtwork(png, "image/png")
        })
        val stations = (0 until 50).map {
            station(it, "Scroll station $it", if (it < 2) "/shared" else "/logo-$it")
        }
        withActivity(stations, store) { scenario ->
            await { sharedStarts.get() == 1 && store.stats().queue.shared >= 1 }
            val before = processMeasures()
            scenario.moveToState(Lifecycle.State.CREATED)
            await { sharedStops.get() == 1 }
            scenario.moveToState(Lifecycle.State.RESUMED)
            await { sharedStarts.get() == 2 }
            click("Settings")
            text("GPL-3.0-only")
            await { sharedStops.get() == 2 }
            allowShared.complete(Unit)
            click("Discover")
            await { hasColor("Scroll station 0", Color.MAGENTA) && hasColor("Scroll station 1", Color.MAGENTA) }
            assertEquals(3, sharedStarts.get())
            val attemptsBefore = store.stats().requests
            // Accessibility scroll actions avoid fixed pixel coordinates across emulator sizes.
            repeat(3) { scroll(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD.id) }
            await { !visible("Scroll station 0") && store.stats().requests > attemptsBefore }
            await { store.stats().queue.active == 0 }
            var candidate: String? = null
            await {
                candidate = visibleStationNames().filterNot { it == "Scroll station 0" || it == "Scroll station 1" }
                    .getOrNull(1)
                candidate != null
            }
            val current = checkNotNull(candidate)
            await { hasColor(current, Color.CYAN) }
            assertFalse(hasColor(current, Color.MAGENTA))
            assertTrue(store.stats().requests < stations.size)
            logEvidence("scroll_before=$before scroll_after=${processMeasures()} stats=${store.stats()}")
        }
    }

    private fun withActivity(
        stations: List<RadioStation>,
        store: StationArtworkStore,
        block: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        app.stationRepositoryForTest = object : FixtureStationRepository {
            override suspend fun getPopularStations(limit: Int, offset: Int) = stations
            override suspend fun searchStations(query: String, limit: Int, offset: Int) = error("Unexpected search")
            override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = error("Unexpected country")
            override suspend fun getCountries() = error("Unexpected countries")
            override suspend fun getTags() = error("Unexpected tags")
            override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = error("Unexpected tag stations")
        }
        app.stationArtworkForTest = store
        try {
            ActivityScenario.launch(MainActivity::class.java).use(block)
        } finally {
            app.stationArtworkForTest = null
            app.stationRepositoryForTest = null
        }
    }

    private fun station(id: Int, name: String, icon: String?) = RadioStation(
        id = "artwork-fixture-$id", name = name, streamUrl = "https://fixture.example/audio",
        faviconUrl = icon?.let { if (it.startsWith('/')) "https://fixture.example$it" else it },
        tags = listOf("Alternative", "Community"), codec = "MP3", bitrate = 128,
    )

    private fun nodes(): Sequence<AccessibilityNodeInfo> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ui.clearCache()
        return ui.rootInActiveWindow?.let(::tree) ?: emptySequence()
    }

    private fun visibleStationNames() = nodes().filter { it.isVisibleToUser }
        .mapNotNull { it.text?.toString()?.takeIf { text -> text.startsWith("Scroll station ") } }.toList()

    private fun tree(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        repeat(node.childCount) { index -> node.getChild(index)?.let { yieldAll(tree(it)) } }
    }

    private fun find(label: String) = nodes().firstOrNull { it.isVisibleToUser && it.text?.toString() == label }
    private fun visible(label: String) = find(label) != null
    private fun text(label: String): AccessibilityNodeInfo {
        await { visible(label) }
        return checkNotNull(find(label))
    }

    private fun bounds(label: String): Rect = Rect().apply { text(label).getBoundsInScreen(this) }

    private fun click(label: String) {
        val clickable = generateSequence(text(label)) { it.parent }.firstOrNull { it.isClickable }
        assertTrue(clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private fun scroll(action: Int) {
        val before = visibleStationNames()
        val scrollable = nodes().firstOrNull { node -> node.actionList.any { it.id == action } }
        assertTrue(scrollable?.performAction(action) == true)
        var previous = before
        await {
            val after = visibleStationNames()
            val settled = after.isNotEmpty() && after != before && after == previous
            previous = after
            settled
        }
    }

    private fun hasColor(label: String, color: Int): Boolean {
        val node = find(label) ?: return false
        val title = Rect().also(node::getBoundsInScreen)
        val density = instrumentation.targetContext.resources.displayMetrics.density
        val x = title.left - (33 * density).toInt()
        val image = ui.takeScreenshot() ?: return false
        return try {
            val yRange = title.top.coerceAtLeast(0)..(title.bottom + (22 * density).toInt()).coerceAtMost(image.height - 1)
            x in 0 until image.width && yRange.any { image.getPixel(x, it) == color }
        } finally {
            image.recycle()
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("artworkEvidence") != "true") return
        val directory = File(app.filesDir, "stage-1f2a").apply { mkdirs() }
        val image = checkNotNull(ui.takeScreenshot())
        try {
            File(directory, "$name.png").outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            image.recycle()
        }
    }

    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 10_000
        do {
            if (condition()) return
            SystemClock.sleep(80)
        } while (SystemClock.uptimeMillis() < deadline)
        error("Timed out waiting for Discover artwork state")
    }

    private fun processMeasures() =
        "${Debug.getPss()}KiB,${File("/proc/self/task").list()?.size}threads,${File("/proc/self/fd").list()?.size}fds"

    private fun logEvidence(message: String) {
        if (InstrumentationRegistry.getArguments().getString("artworkEvidence") == "true") Log.i("TuneScapeArtworkAudit", message)
    }

    private companion object {
        const val LONG_STATION = "Żółć 東京 — The International Alternative Music and Independent Radio Broadcast"
    }
}
