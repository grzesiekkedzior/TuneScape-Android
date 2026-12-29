package io.github.grzesiekkedzior.tunescape.ui

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.refreshPlayerViewport
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppContent
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.Category
import io.github.grzesiekkedzior.tunescape.ui.navigation.Detail
import io.github.grzesiekkedzior.tunescape.ui.navigation.Genre
import io.github.grzesiekkedzior.tunescape.ui.navigation.Primary
import io.github.grzesiekkedzior.tunescape.ui.navigation.TuneScapeAppShell
import io.github.grzesiekkedzior.tunescape.ui.theme.TuneScapeTheme
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.roundToInt

class UiFoundationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val accessibility get() = instrumentation.uiAutomation

    @Test
    fun realActivityRendersEmptyDiscoverAndRetainsDestinationOnRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            text("TuneScape")
            selected("Discover")
            selected("Popular")
            text("No popular stations are available right now.")
            assertFalse(visibleNodes().any { it.contentDescription == "Stop" })
            clickText("Favorites")
            text("No favorite stations yet.")
            clickText("Settings")
            text("GPL-3.0-only")
            scenario.recreate()
            selected("Settings")
            text("GPL-3.0-only")
            back()
            selected("Discover")
        }
    }

    @Test
    fun genresAndTagsUseNestedAndroidBackAndAccessibleSelection() = show(UiFixture.content) { _ ->
        clickText("Genres")
        selected("Genres")
        clickText("Jazz")
        clickText("Smooth Jazz")
        selected("Smooth Jazz")
        text("Smooth Jazz Radio")
        back()
        scrollGenresToEnd()
        clickText("All Tags")
        enter("tag-search", "Ambient")
        clickText("Ambient")
        text("SomaFM Groove Salad")
        back()
        text("All Tags")
    }

    @Test
    fun countrySelectionAndLocalSearchDisplayMatchingFixtureRows() = show(UiFixture.content) { _ ->
        clickText("Countries")
        selected("Countries")
        clickText("Switzerland")
        text("Radio Swiss Pop")
        text("Radio Swiss Jazz")
        enter("station-search", "jazz")
        text("Search results")
        text("Jazz24")
    }

    @Test
    fun selectedAndLongIncompleteRowsKeepAccessibleActions() {
        val longName = "Żółć 東京 — A very long station name that must leave room for both row actions"
        val station = RadioStation("long", longName, "https://fixture.invalid/long")
        val requests = AtomicInteger()
        show(
            AppContent(stations = listOf(station), player = UiFixture.content.player?.copy(station = station)),
            fontScale = 1.4f, onStation = { requests.incrementAndGet() },
        ) { _ ->
            val row = node("station-long") { it.viewIdResourceName == "station-long" }
            assertTrue("Selected station", isSelected(row))
            assertTrue(tree(row).any { it.text?.toString()?.contains("Żółć 東京") == true })
            assertFalse(tree(row).any { it.text?.toString()?.contains("kbps") == true })
            val pause = tree(row).first { it.contentDescription == "Pause" }
            assertTrue(pause.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            instrumentation.waitForIdleSync()
            assertEquals(1, requests.get())
        }
    }

    @Test
    fun miniPlayerExposesIndependentActionsAndNowPlayingTags() {
        val toggles = AtomicInteger()
        val stops = AtomicInteger()
        show(UiFixture.content, onToggle = { toggles.incrementAndGet() }, onStop = { stops.incrementAndGet() }) { _ ->
            click("Stop") { it.contentDescription == "Stop" }
            click("open-player") { it.viewIdResourceName == "open-player" }
            text("Now Playing")
            text("Live radio")
            text("MP3 · 128 kbps · USA")
            click("Pause") { it.contentDescription == "Pause" }
            instrumentation.waitForIdleSync()
            assertEquals(1, toggles.get())
            assertEquals(1, stops.get())
            clickText("Rock")
            text("Radio Swiss Pop")
            back()
            text("Now Playing")
            node("Close Now Playing") { it.contentDescription == "Close Now Playing" }
        }
    }

    @Test
    fun nowPlayingUsesSurplusSpaceAndKeepsControlsVisibleWhenDetailsScroll() {
        val station = RadioStation("spacing", "Spacing fixture", "https://fixture.invalid/live")
        val player = requireNotNull(UiFixture.content.player).copy(station = station, liveTitle = "Track 1")
        val initial = UiFixture.content.copy(player = player)
        val fixture = mutableStateOf(initial)
        val stops = AtomicInteger()
        show(initial, fixture = fixture, onStop = { stops.incrementAndGet() }) { scenario ->
            click("open-player") { it.viewIdResourceName == "open-player" }
            text("Now Playing")
            node("Now Playing content") { it.viewIdResourceName == "now-playing-content" }
            awaitLayoutFrame(scenario)
            refreshPlayerViewport()
            val nameTop = Rect().also(text(station.name)::getBoundsInScreen).top
            val stopBounds = Rect().also(node("Stop") { it.contentDescription == "Stop" }::getBoundsInScreen)
            var maximumSpacing = 0
            scenario.onActivity { maximumSpacing = (36 * it.resources.displayMetrics.density).roundToInt() }

            var sawPartialSpacing = false
            var title = ""
            for (lines in 2..18) {
                title = (1..lines).joinToString("\n") { "Track $it" }
                scenario.onActivity { fixture.value = initial.copy(player = player.copy(liveTitle = title)) }
                refreshPlayerViewport()
                text(title)
                awaitLayoutFrame(scenario)
                refreshPlayerViewport()
                val currentTop = Rect().also(text(station.name)::getBoundsInScreen).top
                val removed = nameTop - currentTop
                assertTrue("Removed $removed px with $lines lines, maximum $maximumSpacing px",
                    removed in 0..maximumSpacing)
                if (removed in 1 until maximumSpacing) sawPartialSpacing = true
            }
            assertTrue("Spacing passes through an intermediate size", sawPartialSpacing)
            assertEquals(maximumSpacing, nameTop - Rect().also(text(station.name)::getBoundsInScreen).top)

            val tag = "End of details"
            scenario.onActivity {
                fixture.value = initial.copy(player = player.copy(station = station.copy(tags = listOf(tag)), liveTitle = title))
            }
            instrumentation.waitForIdleSync()
            refreshPlayerViewport()
            assertFalse(visibleNodes().any { it.isVisibleToUser && it.text == tag })
            val viewport = node("Now Playing content") { it.viewIdResourceName == "now-playing-content" }
            val bounds = Rect().also(viewport::getBoundsInScreen)
            repeat(3) {
                if (visibleNodes().none { it.isVisibleToUser && it.text == tag }) {
                    shellInput("swipe ${bounds.centerX()} ${bounds.bottom - 12} ${bounds.top + 12} 300")
                    accessibility.waitForIdle(350, 5_000)
                    refreshPlayerViewport()
                }
            }
            text(tag)
            val stop = node("Stop") { it.contentDescription == "Stop" }
            assertEquals(stopBounds, Rect().also(stop::getBoundsInScreen))
            if (InstrumentationRegistry.getArguments().getString("stage1i2aEvidence") == "true") {
                val captures = File(instrumentation.targetContext.filesDir, "stage-1i2a")
                    .apply { check(isDirectory || mkdirs()) }
                ParcelFileDescriptor.AutoCloseInputStream(accessibility.executeShellCommand("screencap -p")).use { source ->
                    File(captures, "now-playing-long-metadata.png").outputStream().use { source.copyTo(it) }
                }
            }
            assertTrue(stop.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            instrumentation.waitForIdleSync()
            assertEquals(1, stops.get())
        }
    }

    private fun awaitLayoutFrame(scenario: ActivityScenario<ComponentActivity>) {
        val drawn = CountDownLatch(1)
        scenario.onActivity { activity ->
            val view = activity.window.decorView
            view.postOnAnimation { view.postOnAnimation { drawn.countDown() } }
        }
        assertTrue("The updated viewport did not receive a layout frame", drawn.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun captureReferenceCases() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("visualEvidence") == "true")
        val directory = File(instrumentation.targetContext.filesDir, "stage-1f1").apply { mkdirs() }
        val model = AppViewModel()
        val base = UiFixture.content
        val content = mutableStateOf(base.copy(player = null))
        val scale = mutableFloatStateOf(1f)
        show(content.value, model, fixture = content, scale = scale) { scenario ->
            var previous: List<Int>? = null
            fun signature(image: Bitmap): List<Int> = buildList {
                for (y in 9..92 step 3) {
                    for (x in 3..96 step 3) add(image.getPixel(image.width * x / 100, image.height * y / 100))
                }
            }

            fun capture(name: String, imageReady: (Bitmap) -> Boolean = { true }) {
                val committedFrames = CountDownLatch(1)
                scenario.onActivity { activity ->
                    val view = activity.window.decorView
                    view.postOnAnimation { view.postOnAnimation { committedFrames.countDown() } }
                }
                check(committedFrames.await(5, TimeUnit.SECONDS))
                accessibility.waitForIdle(300, 6_000)
                val deadline = SystemClock.uptimeMillis() + 6_000
                var image = checkNotNull(accessibility.takeScreenshot())
                while ((!imageReady(image) || signature(image) == previous) && SystemClock.uptimeMillis() < deadline) {
                    image.recycle()
                    SystemClock.sleep(120)
                    image = checkNotNull(accessibility.takeScreenshot())
                }
                val current = signature(image)
                check(imageReady(image) && current != previous) { "Android had not composited $name" }
                previous = current
                File(directory, "$name.png").outputStream().use {
                    check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                image.recycle()
            }

            text("Radio Paradise")
            capture("01-popular-fixture")
            scenario.onActivity { content.value = base }
            node("mini-player") { it.viewIdResourceName == "mini-player" }
            capture("08-active-mini-fixture")
            clickText("Countries")
            text("Poland")
            capture("02-countries-fixture") { image ->
                image.getPixel(image.width * 38 / 100, image.height * 225 / 1000) == 0xFF294B7B.toInt()
            }
            clickText("Genres")
            text("Browse genres")
            capture("03-genres-fixture")
            scrollGenresToEnd()
            capture("03b-genres-scrolled-fixture")
            clickText("All Tags")
            text("Alternative")
            capture("05-all-tags-fixture")
            scenario.onActivity { model.open(Detail.GenreStations(Genre.Jazz)) }
            text("Smooth Jazz")
            capture("04-genre-filters-fixture")
            scenario.onActivity { model.category(Category.Popular); model.query("jazz") }
            text("Search results")
            capture("06-search-fixture")
            scenario.onActivity { model.primary(Primary.Favorites) }
            text("1 station")
            capture("07-favorites-fixture")
            scenario.onActivity {
                model.primary(Primary.Discover)
                model.open(Detail.NowPlaying)
            }
            text("Now Playing")
            capture("09-now-playing-fixture") { image ->
                // Guard against SurfaceFlinger returning the preceding screen after the navigation event.
                image.getPixel(image.width * 31 / 100, image.height * 32 / 100) == 0xFF506A7F.toInt()
            }
            scenario.onActivity { model.primary(Primary.Settings) }
            text("GPL-3.0-only")
            capture("10-settings-fixture")
            scenario.onActivity {
                model.category(Category.Popular)
                scale.floatValue = 1.4f
            }
            text("Popular stations")
            capture("12-large-font-fixture")
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test
    fun idleSettingsStartsReplacesAndCancelsServiceTimerAcrossRecreation() {
        val app = instrumentation.targetContext.applicationContext as io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            clickText("Settings")
            click("sleep-timer") { it.viewIdResourceName == "sleep-timer" }
            text("Off")
            clickText("5 min")
            clickText("Start")
            node("five minute timer") { app.sleepDeadline.value != null && it.viewIdResourceName == "sleep-timer" }
            val first = requireNotNull(app.sleepDeadline.value)
            assertTrue(first.remainingSeconds(SystemClock.elapsedRealtime()) in 290L..300L)
            assertFalse(app.hasRetainedPlaybackSession)
            scenario.recreate()
            assertEquals(first, app.sleepDeadline.value)
            click("sleep-timer") { it.viewIdResourceName == "sleep-timer" }
            clickText("15 min")
            clickText("Replace")
            node("replacement") { app.sleepDeadline.value?.elapsedMillis?.let { end ->
                end >= first.elapsedMillis + 600_000L
            } == true && it.viewIdResourceName == "sleep-timer" }
            click("sleep-timer") { it.viewIdResourceName == "sleep-timer" }
            clickText("Cancel timer")
            node("inactive") { app.sleepDeadline.value == null && it.viewIdResourceName == "sleep-timer" }
            assertFalse(app.hasRetainedPlaybackSession)
        }
    }

    @Test
    fun settingsAndPlayerShareTimerControlsAndHideInactiveIndicator() {
        val model = AppViewModel()
        model.primary(Primary.Settings)
        show(UiFixture.content, model) { scenario ->
            click("sleep-timer") { it.viewIdResourceName == "sleep-timer" }
            clickText("15 min")
            clickText("Start")
            node("active timer") { it.text?.toString()?.matches(Regex("1[45]:[0-5][0-9]")) == true }
            click("open-player") { it.viewIdResourceName == "open-player" }
            click("sleep-indicator") { it.viewIdResourceName == "sleep-indicator" }
            clickText("Replace")
            click("sleep-indicator") { it.viewIdResourceName == "sleep-indicator" }
            clickText("Cancel timer")
            awaitLayoutFrame(scenario)
            text("Now Playing")
            assertTrue(visibleNodes().none { it.viewIdResourceName == "sleep-indicator" })
        }
    }

    private fun show(
        content: AppContent,
        navigation: AppViewModel = AppViewModel(),
        fontScale: Float = 1f,
        fixture: androidx.compose.runtime.State<AppContent> = mutableStateOf(content),
        scale: androidx.compose.runtime.FloatState = mutableFloatStateOf(fontScale),
        onStation: (RadioStation) -> Unit = {},
        onToggle: () -> Unit = {},
        onStop: () -> Unit = {},
        verify: (ActivityScenario<ComponentActivity>) -> Unit,
    ) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                activity.enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                activity.setContent {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, scale.floatValue)) {
                        TuneScapeTheme {
                            Box(Modifier.semantics { testTagsAsResourceId = true }) {
                                val timer = androidx.compose.runtime.remember {
                                    mutableStateOf<io.github.grzesiekkedzior.tunescape.playback.SleepDeadline?>(null)
                                }
                                TuneScapeAppShell(navigation, fixture.value, onStation, {}, onToggle, onStop,
                                    sleepDeadline = timer.value,
                                    onSleepTimer = { minutes ->
                                        timer.value = minutes?.let {
                                            io.github.grzesiekkedzior.tunescape.playback.SleepDeadline(
                                                android.os.SystemClock.elapsedRealtime() + it * 60_000L,
                                            )
                                        }
                                    })

                            }
                        }
                    }
                }
            }
            verify(scenario)
        }
    }

    private fun tree(root: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(root)
        for (index in 0 until root.childCount) root.getChild(index)?.let { yieldAll(tree(it)) }
    }

    private fun visibleNodes() = accessibility.rootInActiveWindow?.let(::tree) ?: emptySequence()

    private fun node(label: String, accepts: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 8_000
        do {
            visibleNodes().firstOrNull { it.isVisibleToUser && accepts(it) }?.let { return it }
            SystemClock.sleep(60)
        } while (SystemClock.uptimeMillis() < deadline)
        error("Missing accessibility node: $label. Visible: " +
            visibleNodes().mapNotNull { it.text?.toString() ?: it.contentDescription?.toString() }.take(30).toList())
    }

    private fun text(label: String) = node(label) { it.text?.toString() == label }

    private fun selected(label: String) = node("selected $label") { candidate ->
        candidate.text?.toString() == label && generateSequence(candidate) { it.parent }.any { node ->
            node.refresh() && isSelected(node)
        }
    }

    @Suppress("DEPRECATION")
    private fun isSelected(node: AccessibilityNodeInfo): Boolean {
        val checked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            node.checked == AccessibilityNodeInfo.CHECKED_STATE_TRUE
        } else node.isChecked
        return node.isSelected || checked ||
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && node.stateDescription?.toString() == "Selected"
    }

    private fun clickText(label: String) = click(label) { it.text?.toString() == label }

    private fun click(label: String, matches: (AccessibilityNodeInfo) -> Boolean) {
        var item: AccessibilityNodeInfo? = node(label, matches)
        while (item != null && !item.isClickable) item = item.parent
        assertTrue("Clickable node for $label", item?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private fun enter(tag: String, value: String) {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        assertTrue(node(tag) { it.viewIdResourceName == tag }.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args))
    }

    private fun scrollGenresToEnd() {
        repeat(5) {
            if (visibleNodes().any { it.text?.toString() == "All Tags" && it.isVisibleToUser }) return
            val grid = node("genre-grid") { it.viewIdResourceName == "genre-grid" }
            val bounds = Rect().also(grid::getBoundsInScreen)
            val x = bounds.centerX()
            val start = bounds.bottom - bounds.height() / 8
            val end = bounds.top + bounds.height() / 8
            shellInput("swipe $x $start $x $end 300")
            accessibility.waitForIdle(350, 5_000)
        }
        text("All Tags")
    }

    private fun back() = shellInput("keyevent KEYCODE_BACK")

    private fun shellInput(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(accessibility.executeShellCommand("input $command"))
            .use { it.readBytes() }
    }
}
