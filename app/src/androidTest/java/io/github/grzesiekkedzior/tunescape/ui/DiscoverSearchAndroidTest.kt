package io.github.grzesiekkedzior.tunescape.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.*
import org.junit.Test

class DiscoverSearchAndroidTest {
    private val ui = SearchUiDriver()

    @Test
    fun rendersSearchWithKeyboardAndSharedArtworkThenRestoresPopularOnClear() = withCache { directory ->
        val release = CompletableDeferred<Unit>()
        val started = AtomicLong()
        val completed = AtomicLong()
        val png = artworkFixture(88, 52, Color.MAGENTA, transparent = true)
        val store = StationArtworkStore(directory, fetch = { _, request, bytes ->
            request()
            bytes(png.size.toLong())
            EncodedArtwork(png, "image/png")
        })
        val repo = SearchFixture { query ->
            check(query == "Jazz")
            started.set(SystemClock.elapsedRealtime())
            release.await()
            completed.set(SystemClock.elapsedRealtime())
            listOf(station("same", "Jazz shared artwork"), station("long", LONG_NAME, null)) +
                (1..14).map { station("overflow-$it", "Jazz fixture $it", null) }
        }
        withActivity(repo, store) { scenario ->
            ui.text("Fixture Popular")
            ui.await { store.stats().decoded == 1 }
            ui.captureFixture("01-popular")
            ui.focusField()
            ui.await { scenario.keyboardVisible() }
            val input = SystemClock.elapsedRealtime()
            ui.replace("Jazz")
            ui.text("Searching stations…")
            ui.captureFixture("02-input-with-keyboard")
            scenario.onActivity { activity ->
                val info = EditorInfo()
                val inputConnection = checkNotNull(activity.currentFocus?.onCreateInputConnection(info))
                assertEquals(EditorInfo.IME_ACTION_SEARCH, info.imeOptions and EditorInfo.IME_MASK_ACTION)
                assertTrue(inputConnection.performEditorAction(EditorInfo.IME_ACTION_SEARCH))
            }
            ui.await { !scenario.keyboardVisible() }
            ui.await { started.get() != 0L }
            assertEquals(1, repo.queries.size)
            ui.captureFixture("03-search-loading")
            release.complete(Unit)
            ui.text("Jazz shared artwork")
            val visible = SystemClock.elapsedRealtime()
            ui.text(LONG_NAME)
            ui.await { store.stats().memoryHits >= 1 }
            assertEquals(1, store.stats().requests)
            ui.captureFixture("04-search-results")
            scenario.recreate()
            ui.text("Jazz shared artwork")
            assertEquals("Jazz", ui.editor().text.toString())
            assertFalse(ui.visible("Fixture Popular"))
            ui.captureFixture("08-search-after-recreation")
            ui.scrollForward()
            ui.await { !ui.visible("Jazz shared artwork") && ui.nodes().any { it.text?.startsWith("Jazz fixture ") == true } }
            ui.click("Clear search")
            ui.text("Fixture Popular")
            assertFalse(ui.visible("Jazz shared artwork"))
            assertEquals(1, repo.popularCalls.get())
            assertEquals(listOf("Jazz"), repo.queries.toList())
            ui.captureFixture("07-popular-restored")
            ui.logFixture("request_from_input_ms=${started.get() - input} repository_ms=${completed.get() - started.get()}" +
                " result_to_visible_ms=${visible - completed.get()} input_to_visible_ms=${visible - input}" +
                " artwork_requests=${store.stats().requests} memory_hits=${store.stats().memoryHits}")
        }
    }

    @Test
    fun separatesEmptyFromFailureAndRetryRecoversTheCurrentQuery() {
        val failures = AtomicInteger()
        val repo = SearchFixture { query ->
            when (query) {
                "empty" -> emptyList()
                "error" -> if (failures.incrementAndGet() == 1) {
                    throw RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.DISCOVERY)
                } else listOf(station("recovered", "Recovered Search Station", null))
                else -> error("Unexpected query")
            }
        }
        withActivity(repo) {
            ui.text("Fixture Popular")
            ui.replace("empty")
            ui.text("No stations found\nTry a different station name.")
            assertFalse(ui.visible("Retry"))
            ui.captureFixture("05-search-empty")
            ui.replace("error")
            ui.text("Could not reach the station directory.")
            ui.captureFixture("06-search-error")
            ui.click("Retry")
            ui.text("Recovered Search Station")
            assertEquals(listOf("empty", "error", "error"), repo.queries.toList())
            ui.click("Clear search")
            ui.text("Fixture Popular")
            assertEquals(1, repo.popularCalls.get())
        }
    }

    @Test
    fun cancelsReplacedAndBackgroundWorkAndRestoresTheSelectedCategory() {
        val cancelled = AtomicInteger()
        val newestCalls = AtomicInteger()
        val repo = SearchFixture { query ->
            if (query == "Newest" && newestCalls.incrementAndGet() == 2) {
                listOf(station("new", "Newest Result", null))
            } else {
                try {
                    awaitCancellation()
                } finally {
                    cancelled.incrementAndGet()
                }
            }
        }
        withActivity(repo) { scenario ->
            ui.text("Fixture Popular")
            ui.click("Countries")
            ui.text("Countries")
            ui.replace("Obsolete")
            ui.await { repo.queries.contains("Obsolete") }
            ui.replace("Newest")
            ui.await { cancelled.get() == 1 && newestCalls.get() == 1 }
            scenario.moveToState(Lifecycle.State.CREATED)
            ui.await { cancelled.get() == 2 }
            scenario.moveToState(Lifecycle.State.RESUMED)
            ui.text("Newest Result")
            ui.click("Settings")
            ui.text("GPL-3.0-only")
            ui.click("Discover")
            ui.text("Newest Result")
            assertEquals(listOf("Obsolete", "Newest", "Newest"), repo.queries.toList())
            ui.click("Clear search")
            ui.text("Poland")
            assertEquals(1, repo.popularCalls.get())
            assertFalse(ui.visible("Newest Result"))
            ui.logFixture("replacement_requests=${repo.queries.size} cancelled=${cancelled.get()} obsolete_visible=0")
        }
    }

    @Test
    fun publicDraftWaitsThroughRecreationAndWarmReplacement() {
        val repository = SearchFixture { emptyList() }
        fun intentFor(name: String) = android.content.Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .setPackage(ui.app.packageName)
            .putExtra(android.app.SearchManager.QUERY, name)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
        ui.app.stationRepositoryForTest = repository
        try {
            ActivityScenario.launch<MainActivity>(intentFor("Cold Radio")).use { scenario ->
                ui.await { runCatching { ui.editor().text.toString() }.getOrNull() == "Cold Radio" }
                SystemClock.sleep(650)
                assertTrue(repository.queries.isEmpty())
                scenario.recreate()
                ui.await { runCatching { ui.editor().text.toString() }.getOrNull() == "Cold Radio" }
                SystemClock.sleep(650)
                assertTrue(repository.queries.isEmpty())
                scenario.onActivity { it.startActivity(intentFor("Warm Radio")) }
                ui.await { runCatching { ui.editor().text.toString() }.getOrNull() == "Warm Radio" }
                SystemClock.sleep(650)
                assertTrue(repository.queries.isEmpty())
                ui.focusField()
                ui.await { scenario.keyboardVisible() }
                scenario.onActivity { activity ->
                    val connection = checkNotNull(activity.currentFocus?.onCreateInputConnection(EditorInfo()))
                    assertTrue(connection.performEditorAction(EditorInfo.IME_ACTION_SEARCH))
                }
                ui.await { repository.queries.isNotEmpty() }
                SystemClock.sleep(650)
                assertEquals(listOf("Warm Radio"), repository.queries.toList())
                assertFalse(ui.app.hasRetainedPlaybackSession)
            }
        } finally {
            ui.app.stationRepositoryForTest = null
        }
    }

    private fun withActivity(
        repository: SearchFixture,
        store: StationArtworkStore? = null,
        block: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        ui.app.stationRepositoryForTest = repository
        ui.app.stationArtworkForTest = store
        try {
            ActivityScenario.launch(MainActivity::class.java).use(block)
        } finally {
            ui.app.stationArtworkForTest = null
            ui.app.stationRepositoryForTest = null
        }
    }

    private fun ActivityScenario<MainActivity>.keyboardVisible(): Boolean {
        var visible = false
        onActivity {
            visible = ViewCompat.getRootWindowInsets(it.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        return visible
    }

    private class SearchFixture(private val search: suspend (String) -> List<RadioStation>) : FixtureStationRepository {
        val queries = CopyOnWriteArrayList<String>()
        val popularCalls = AtomicInteger()

        override suspend fun getPopularStations(limit: Int, offset: Int): List<RadioStation> {
            popularCalls.incrementAndGet()
            return listOf(station("same", "Fixture Popular"))
        }

        override suspend fun searchStations(query: String, limit: Int, offset: Int): List<RadioStation> {
            check(limit == 50 && offset == 0)
            queries += query
            return search(query)
        }

        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = error("Unexpected countries")
        override suspend fun getCountries() = listOf(Country("PL", "Poland"))
        override suspend fun getTags() = error("Unexpected tags")
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = error("Unexpected tag stations")
    }

    private companion object {
        const val LONG_NAME = "Żółć 東京 — The International Alternative Music and Independent Radio Broadcast"

        fun station(id: String, name: String, favicon: String? = "https://fixture.example/search-art.png") =
            RadioStation(id, name, "https://fixture.example/live", faviconUrl = favicon,
                tags = listOf("Alternative", "Community"), codec = "MP3", bitrate = 128)
    }
}

internal class SearchUiDriver {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
    private val evidence get() = InstrumentationRegistry.getArguments().getString("searchEvidence") == "true"

    fun nodes(): Sequence<AccessibilityNodeInfo> =
        automation.rootInActiveWindow?.let(::tree).orEmpty().filter { it.isVisibleToUser }

    fun visible(label: String) = nodes().any { it.text?.toString() == label }
    fun text(label: String) = await { visible(label) }
    // Compose exposes the description on a separate node inside the editor.
    fun editor(): AccessibilityNodeInfo = nodes().first {
        it.className?.toString() == "android.widget.EditText" &&
            it.actionList.any { action -> action.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
    }

    fun replace(value: String) {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        await { runCatching { editor().performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false) }
    }

    fun focusField() {
        await { runCatching { editor().performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false) }
    }

    fun click(label: String) {
        await {
            val node = nodes().firstOrNull { it.text?.toString() == label || it.contentDescription?.toString() == label }
            val clickable = generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
            clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    fun scrollForward() {
        val action = AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD.id
        await { nodes().firstOrNull { node -> node.actionList.any { it.id == action } }?.performAction(action) == true }
    }

    fun captureFixture(name: String) {
        if (evidence) capture(name)
    }

    fun capture(name: String, folder: String = "stage-1f3") {
        instrumentation.waitForIdleSync()
        SystemClock.sleep(120)
        val directory = File(app.filesDir, folder).apply { mkdirs() }
        val image = checkNotNull(automation.takeScreenshot())
        try {
            File(directory, "$name.png").outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            image.recycle()
        }
    }

    fun logFixture(message: String) {
        if (evidence) Log.i("TuneScapeSearchFixture", message)
    }

    fun await(timeout: Long = 10_000, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeout
        do {
            if (condition()) return
            SystemClock.sleep(45)
        } while (SystemClock.uptimeMillis() < deadline)
        error("Timed out waiting for the search UI")
    }

    private fun tree(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        repeat(node.childCount) { index -> node.getChild(index)?.let { yieldAll(tree(it)) } }
    }
}
