package io.github.grzesiekkedzior.tunescape.ui

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkUrl
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test

/** One opt-in public page and its initial viewport. Identifiers and URLs stay out of diagnostics. */
class ArtworkLiveProbe {
    @Test
    fun observesRealLogosThroughDiscover() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveArtwork") == "true")
        withCache { directory ->
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
            val captured = CompletableDeferred<List<RadioStation>>()
            val repo = app.productionCatalog()
            app.stationRepositoryForTest = object : StationRepository by repo {
                override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage = try {
                    repo.getStationPage(query, limit, offset).also {
                        if (query == StationQuery.Popular && offset == 0) captured.complete(it.stations)
                    }
                } catch (failure: Exception) {
                    captured.completeExceptionally(failure)
                    throw failure
                }
            }
            val store = StationArtworkStore(directory)
            val automation = instrumentation.uiAutomation
            val started = SystemClock.elapsedRealtime()
            try {
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    val stations = runBlocking { withTimeout(24_000) { captured.await() } }
                    val names = stations.map(RadioStation::name).toSet()
                    val visible = awaitViewport(names)
                    val rowsMs = SystemClock.elapsedRealtime() - started
                    val baseline = checkNotNull(automation.takeScreenshot())
                    try {
                        app.stationArtworkForTest = store
                        scenario.recreate()
                        val logosStarted = SystemClock.elapsedRealtime()
                        val regions = awaitViewport(names)
                        val deadline = logosStarted + 12_000
                        var firstLogoMs: Long? = null
                        var displayed = 0
                        do {
                            val frame = automation.takeScreenshot()
                            if (frame != null) {
                                displayed = regions.values.count { changed(baseline, frame, it) }
                                if (displayed > 0 && firstLogoMs == null) {
                                    firstLogoMs = SystemClock.elapsedRealtime() - logosStarted
                                }
                                frame.recycle()
                            }
                            val queue = store.stats().queue
                            if (firstLogoMs != null && queue.active == 0 && queue.pending == 0) break
                            SystemClock.sleep(120)
                        } while (SystemClock.elapsedRealtime() < deadline)
                        val stats = store.stats()
                        Log.i(TAG, "records=${stations.size} with_favicon=${stations.count { it.faviconUrl != null }}" +
                            " missing=${stations.count { it.faviconUrl == null }}" +
                            " https=${stations.count { it.faviconUrl?.startsWith("https:", true) == true }}" +
                            " http=${stations.count { it.faviconUrl?.startsWith("http:", true) == true }}" +
                            " visible=${visible.size} visible_eligible=${stations.count { it.name in visible && artworkUrl(it.faviconUrl) != null }}" +
                            " displayed=$displayed rows_ms=$rowsMs logo_ms=${firstLogoMs ?: -1} stats=$stats")
                        val result = checkNotNull(automation.takeScreenshot())
                        try {
                            val output = File(app.filesDir, "stage-1f2a").apply { mkdirs() }
                            File(output, "live-instrumented.png").outputStream().use {
                                check(result.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                        } finally {
                            result.recycle()
                        }
                        check(displayed > 0 && stats.decoded > 0) { "No public artwork displayed in the initial viewport" }
                    } finally {
                        baseline.recycle()
                    }
                }
            } finally {
                app.stationArtworkForTest = null
                app.stationRepositoryForTest = null
            }
        }
    }

    private fun awaitViewport(names: Set<String>): Map<String, Rect> {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val density = instrumentation.targetContext.resources.displayMetrics.density
        val deadline = SystemClock.elapsedRealtime() + 6_000
        do {
            val root = instrumentation.uiAutomation.rootInActiveWindow
            val matches = root?.let(::tree).orEmpty().filter {
                it.isVisibleToUser && it.text?.toString() in names
            }.associate { node ->
                val title = Rect().also(node::getBoundsInScreen)
                val left = title.left - (53 * density).toInt()
                node.text.toString() to Rect(
                    left, title.top, left + (40 * density).toInt(), title.bottom + (23 * density).toInt(),
                )
            }
            if (matches.isNotEmpty()) {
                instrumentation.waitForIdleSync()
                SystemClock.sleep(170)
                return matches
            }
            SystemClock.sleep(50)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("No public station rows in Discover")
    }

    private fun tree(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        repeat(node.childCount) { index -> node.getChild(index)?.let { yieldAll(tree(it)) } }
    }

    private fun changed(baseline: Bitmap, current: Bitmap, region: Rect): Boolean {
        var differences = 0
        for (x in region.left.coerceAtLeast(0) until region.right.coerceAtMost(current.width) step 4) {
            for (y in region.top.coerceAtLeast(0) until region.bottom.coerceAtMost(current.height) step 4) {
                if (baseline.getPixel(x, y) != current.getPixel(x, y)) differences++
            }
        }
        return differences > 50
    }

    private companion object {
        const val TAG = "TuneScapeArtworkLive"
    }
}
