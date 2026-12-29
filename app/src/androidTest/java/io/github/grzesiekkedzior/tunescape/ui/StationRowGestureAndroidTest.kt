package io.github.grzesiekkedzior.tunescape.ui

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.playback.refreshPlayerViewport
import io.github.grzesiekkedzior.tunescape.ui.components.StationListItem
import io.github.grzesiekkedzior.tunescape.ui.theme.TuneScapeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StationRowGestureAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = SearchUiDriver()
    private val density = instrumentation.targetContext.resources.displayMetrics.density
    private val wholeRow = mutableStateOf(true)
    private val selected = mutableStateOf<String?>(null)
    private val list = LazyListState()
    private val actions = mutableListOf<String>()

    @Test fun diagonalDragCanTurnIntoVerticalScrollingWithoutPlayback() = show(50) {
        val center = bounds(content(3)).center()
        gesture(center, listOf(dp(42, 0), dp(42, -72), dp(42, -165)))
        ui.await { visibleIndex() > 0 }
        assertActions()
    }

    @Test fun quickSwipesStartingOverArtworkTextAndActionsScrollWithoutPlayback() = show(50) {
        for (start in listOf("artwork", "text", "Play", "Add to favorites")) {
            instrumentation.runOnMainSync { list.requestScrollToItem(0) }
            ui.await { visibleIndex() == 0 }
            val content = bounds(content(3))
            val origin = when (start) {
                "artwork" -> Offset(content.left.toFloat() + 18 * density, content.exactCenterY())
                "text" -> Offset(content.left.toFloat() + 90 * density, content.exactCenterY())
                else -> bounds(control(3, start)).center()
            }
            gesture(origin, (1..6).map { dp(0, -28 * it) }, stepMs = 12)
            ui.await { visibleIndex() > 0 }
            assertActions()
        }
    }

    @Test fun cancelAndMovementBeyondSlopCannotClickOnSingleRow() = show(1) {
        val center = bounds(content(0)).center()
        gesture(center, emptyList(), cancel = true)
        gesture(center, listOf(dp(32, 0), Offset.Zero))
        gesture(center, listOf(dp(0, 17), Offset.Zero))
        assertActions()
    }

    @Test fun tapsAndAccessibilityKeepRowPlayAndFavoritesIndependent() = show(3) {
        val artwork = bounds(content(0))
        gesture(Offset(artwork.left + 20 * density, artwork.exactCenterY()), emptyList())
        clickAction(content(1))
        gesture(bounds(control(0, "Add to favorites")).center(), emptyList())
        gesture(bounds(control(0, "Play")).center(), emptyList())
        assertActions("row-0", "row-1", "favorite-0", "play-0")
        instrumentation.runOnMainSync { selected.value = "station-0" }
        control(0, "Pause")
        gesture(bounds(content(0)).center(), emptyList())
        clickAction(control(0, "Pause"))
        assertActions("row-0", "row-1", "favorite-0", "play-0", "play-0")
        instrumentation.runOnMainSync { wholeRow.value = false }
        ui.await { !content(1).isClickable }
        gesture(bounds(content(1)).center(), emptyList())
        clickAction(control(1, "Play"))
        assertActions("row-0", "row-1", "favorite-0", "play-0", "play-0", "play-1")
    }

    private fun show(count: Int, run: () -> Unit) {
        val stations = List(count) { PlaybackStation("station-$it", "Fixture station $it") }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    TuneScapeTheme {
                        LazyColumn(
                            Modifier.fillMaxSize().testTag("station-gesture-list")
                                .semantics { testTagsAsResourceId = true },
                            state = list,
                        ) {
                            items(stations, key = { it.id }) { station ->
                                val index = station.id.substringAfterLast('-')
                                val active = selected.value == station.id
                                StationListItem(station, active, active, favorite = false, artwork = null,
                                    onFavorite = { actions.add("favorite-$index") },
                                    onPlayback = { actions.add("play-$index") },
                                    onRowTap = if (wholeRow.value && !active) {
                                        { actions.add("row-$index") }
                                    } else null)
                            }
                        }
                    }
                }
            }
            run()
        }
    }

    private fun visibleIndex(): Int {
        var index = -1
        instrumentation.runOnMainSync { index = list.firstVisibleItemIndex }
        return index
    }

    private fun assertActions(vararg expected: String) {
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { assertEquals(expected.toList(), actions.toList()) }
    }

    private fun content(index: Int) = node { it.viewIdResourceName == "station-content-station-$index" }

    private fun control(index: Int, label: String): AccessibilityNodeInfo {
        val row = bounds(node { it.viewIdResourceName == "station-station-$index" })
        return node { candidate ->
            candidate.contentDescription?.toString() == label &&
                row.contains(bounds(candidate).centerX(), bounds(candidate).centerY())
        }
    }

    private fun node(match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        var found: AccessibilityNodeInfo? = null
        ui.await {
            refreshPlayerViewport()
            found = ui.nodes().find(match)
            found != null
        }
        return checkNotNull(found)
    }

    private fun bounds(node: AccessibilityNodeInfo) = Rect().also(node::getBoundsInScreen)

    private fun Rect.center() = Offset(exactCenterX(), exactCenterY())

    private fun dp(x: Int, y: Int) = Offset(x * density, y * density)

    private fun clickAction(node: AccessibilityNodeInfo) {
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun gesture(origin: Offset, moves: List<Offset>, cancel: Boolean = false, stepMs: Long = 38) {
        val start = SystemClock.uptimeMillis()
        fun inject(action: Int, position: Offset) {
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, position.x, position.y, 0)
            try {
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                assertTrue(instrumentation.uiAutomation.injectInputEvent(event, true))
            } finally {
                event.recycle()
            }
        }
        inject(MotionEvent.ACTION_DOWN, origin)
        for (delta in moves) {
            SystemClock.sleep(stepMs)
            inject(MotionEvent.ACTION_MOVE, origin + delta)
        }
        val end = origin + (moves.lastOrNull() ?: Offset.Zero)
        inject(if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, end)
    }
}
