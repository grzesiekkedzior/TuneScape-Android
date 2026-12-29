package io.github.grzesiekkedzior.tunescape.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Window
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.playback.refreshPlayerViewport
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppContent
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.Detail
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerStatus
import io.github.grzesiekkedzior.tunescape.ui.navigation.TuneScapeAppShell
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackPresentation
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemePalettes
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeSpecification
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeSpecifications
import io.github.grzesiekkedzior.tunescape.ui.theme.StandardVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.ChamferedCornerShape
import io.github.grzesiekkedzior.tunescape.ui.theme.FallbackArtwork
import io.github.grzesiekkedzior.tunescape.ui.theme.IconArtwork
import io.github.grzesiekkedzior.tunescape.ui.theme.IconOutline
import io.github.grzesiekkedzior.tunescape.ui.theme.WaveformDrawing
import io.github.grzesiekkedzior.tunescape.ui.theme.WaveformStyle
import io.github.grzesiekkedzior.tunescape.ui.theme.SurfaceTexture
import io.github.grzesiekkedzior.tunescape.ui.components.Glyph
import io.github.grzesiekkedzior.tunescape.ui.components.IconAction
import io.github.grzesiekkedzior.tunescape.ui.theme.TuneScapeTheme
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniPlayerAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation = instrumentation.uiAutomation
    private val ui = SearchUiDriver()
    private val nav = AppViewModel()
    private val station = PlaybackStation("mini-fixture", "Radio Monte Carlo")
    private val playing = PlaybackPresentation(station, PlayerStatus.Playing, StationControl.Pause,
        canStop = true, canRetryFromPlayer = true, liveTitle = "Miles Davis — Blue in Green", isActivelyPlaying = true)
    private val presentation = mutableStateOf(playing)
    private val theme = mutableStateOf(ThemeId.Dark to false)
    private val visuals = mutableStateOf(StandardVisuals)
    private val font = mutableFloatStateOf(1f)
    private val art = mutableStateOf(true)
    private val actions = mutableListOf<String>()
    private lateinit var window: Window
    private val capture get() = InstrumentationRegistry.getArguments().getString("miniPlayerEvidence") == "true"

    @Test fun customVisualRolesReachSharedComponentsWithoutChangingTransportOrExpansion() = show {
        val initialHeight = panel().height()
        val defaults = StandardVisuals
        val fallbackColor = Color.Magenta
        val textureColor = Color.Yellow
        val colors = ThemePalettes.resolve(ThemeId.Dark, false)
        instrumentation.runOnMainSync {
            visuals.value = defaults.copy(
                typography = defaults.typography.copy(heading = defaults.typography.heading.copy(
                    fontFamily = FontFamily.Monospace, fontSize = 29.sp, lineHeight = 35.sp)),
                components = defaults.components.copy(miniPlayer = defaults.components.miniPlayer.copy(
                    shape = ChamferedCornerShape(8.dp), outlineWidth = 2.dp,
                    texture = SurfaceTexture { {
                        drawRect(textureColor, Offset(4.dp.toPx(), size.height / 2f), Size(5.dp.toPx(), 5.dp.toPx()))
                    } })),
                artwork = defaults.artwork.copy(fallback = FallbackArtwork { _, _ ->
                    Box(Modifier.fillMaxSize().background(fallbackColor))
                }),
                icons = defaults.icons.copy(artwork = IconArtwork { glyph ->
                    if (glyph == Glyph.Pause) IconOutline("M6 6 H18 V18 H6 Z", solid = true) else null
                }),
                miniWaveform = WaveformStyle(WaveformDrawing { _, ink -> drawRect(ink) }, useAccent = true),
            )
            art.value = false
            presentation.value = playing.copy(isActivelyPlaying = false)
        }
        ui.await {
            val bounds = panel()
            val wave = waveform()
            val pause = control("Pause")
            val image = screenshot()
            try {
                bounds.height() > initialHeight &&
                    image.getPixel(wave.centerX(), wave.centerY()) == colors.accent.toArgb() &&
                    image.getPixel(pause.centerX(), pause.centerY()) == colors.text.toArgb() &&
                    (bounds.top until bounds.bottom step 4).any { y ->
                        (bounds.left until bounds.right step 4).any { x -> image.getPixel(x, y) == textureColor.toArgb() }
                    } &&
                    (bounds.top until bounds.bottom step 4).any { y ->
                        (bounds.left until bounds.right step 4).any { x -> image.getPixel(x, y) == fallbackColor.toArgb() }
                    }
            } finally {
                image.recycle()
            }
        }
        val pause = control("Pause")
        shell("input tap ${pause.centerX()} ${pause.centerY()}")
        control("Resume")
        assertEquals(null, nav.state.value.detail)
        val expand = node { it.actionList.any { action -> action.label == "Open Now Playing" } }
        assertTrue(expand.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        fullPlayer()
        shell("input keyevent KEYCODE_BACK")
        val stop = control("Stop")
        shell("input tap ${stop.centerX()} ${stop.centerY()}")
        ui.await { !hasPanel() }
        instrumentation.runOnMainSync { assertEquals(listOf("toggle", "stop"), actions) }
    }

    @Test fun panelExpandsFromEachRegionAndTransportActionsStayIndependent() = show {
        val open = node { it.actionList.any { action -> action.label == "Open Now Playing" } }
        assertTrue(open.isClickable && open.stateDescription.toString().contains("LIVE"))
        val opens = listOf<(Rect) -> Pair<Int, Int>>(
            { b -> b.left + b.width() / 4 to b.top + b.height() / 5 },
            { b -> b.right - b.width() / 14 to b.top + b.height() / 5 },
            { b -> b.left + b.width() / 12 to b.centerY() },
            { b -> b.left + b.width() / 3 to b.centerY() },
            { b -> b.centerX() to b.bottom - b.height() / 10 },
        )
        for (target in opens) {
            val (x, y) = target(panel())
            shell("input tap $x $y")
            fullPlayer()
            shell("input keyevent KEYCODE_BACK")
            panel()
            assertEquals(null, nav.state.value.detail)
        }
        val expansion = node { it.actionList.any { action -> action.label == "Open Now Playing" } }
        assertTrue(expansion.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        fullPlayer()
        shell("input keyevent KEYCODE_BACK")
        val pause = control("Pause")
        shell("input tap ${pause.centerX()} ${pause.centerY()}")
        control("Resume")
        assertEquals(null, nav.state.value.detail)
        val resume = control("Resume")
        shell("input tap ${resume.centerX()} ${resume.centerY()}")
        control("Pause")
        instrumentation.runOnMainSync {
            presentation.value = playing.copy(status = PlayerStatus.Buffering, control = null, isActivelyPlaying = false)
        }
        val disabledPlay = control("Play")
        shell("input tap ${disabledPlay.centerX()} ${disabledPlay.centerY()}")
        assertEquals(null, nav.state.value.detail)
        instrumentation.runOnMainSync { presentation.value = playing }
        control("Pause")
        val stop = control("Stop")
        shell("input tap ${stop.centerX()} ${stop.centerY()}")
        ui.await { !hasPanel() }
        assertEquals(null, nav.state.value.detail)
        instrumentation.runOnMainSync { assertEquals(listOf("toggle", "toggle", "stop"), actions) }
    }

    @Test fun waveformFollowsPlaybackReducedMotionAndPanelVisibility() = show {
        val scale = shell("settings get global animator_duration_scale").trim()
        val power = instrumentation.targetContext.getSystemService(PowerManager::class.java)
        try {
            shell("settings put global animator_duration_scale 1")
            moving()
            recordFrames("playing")
            capture("01-playing")
            shell("settings put global animator_duration_scale 0")
            val reduced = static()
            shell("settings put global animator_duration_scale 1")
            ui.await { sample() != reduced }
            shell("input keyevent KEYCODE_SLEEP")
            ui.await { !power.isInteractive }
            SystemClock.sleep(650)
            recordFrames("screen-off")
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
            ui.await { power.isInteractive && hasPanel() }
            moving()
            for (status in listOf(PlayerStatus.Connecting, PlayerStatus.Buffering, PlayerStatus.Paused,
                PlayerStatus.Disconnected, PlayerStatus.StreamFailed)) {
                instrumentation.runOnMainSync {
                    presentation.value = playing.copy(status = status, isActivelyPlaying = false, liveTitle = null,
                        control = if (status == PlayerStatus.Paused) StationControl.Resume else null)
                }
                static()
                if (status == PlayerStatus.Paused) {
                    recordFrames("paused")
                    capture("02-paused")
                }
                if (status == PlayerStatus.Buffering) capture("05-buffering")
            }
            instrumentation.runOnMainSync { presentation.value = playing }
            moving()
            val b = panel()
            shell("input tap ${b.left + b.width() / 4} ${b.top + b.height() / 5}")
            fullPlayer()
            ui.await { !hasPanel() }
            shell("input keyevent KEYCODE_BACK")
            panel()
            moving()
            shell("input keyevent KEYCODE_HOME")
            ui.await { !hasPanel() }
            SystemClock.sleep(650)
            recordFrames("background")
            shell("am start -n ${instrumentation.targetContext.packageName}/.MainActivity -f 0x10020000")
            panel()
            moving()
            instrumentation.runOnMainSync { presentation.value = PlaybackPresentation() }
            ui.await { !hasPanel() }
            recordFrames("stopped")
        } finally {
            if (scale == "null") shell("settings delete global animator_duration_scale")
            else shell("settings put global animator_duration_scale $scale")
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
        }
    }

    @Test fun themesUseTheirAccentAndExpandedFontKeepsStatusAndControlsReadable() = show {
        for (choice in ThemeId.entries.flatMap { if (it == ThemeId.System) listOf(it to false, it to true) else listOf(it to false) }) {
            instrumentation.runOnMainSync {
                theme.value = choice
                presentation.value = playing.copy(isActivelyPlaying = false)
            }
            val accent = ThemePalettes.resolve(choice.first, choice.second).accent.toArgb()
            ui.await {
                val pixels = screenshot()
                try {
                    val b = waveform()
                    (b.top until b.bottom).any { y -> (b.left until b.right).any { x -> pixels.getPixel(x, y) == accent } }
                } finally {
                    pixels.recycle()
                }
            }
            val b = panel()
            assertTrue(b.contains(control("Pause")) && b.contains(control("Stop")))
            if (choice.first == ThemeId.Ivory) capture("06-ivory")
        }
        val longName = "Radio Monte Carlo — International late night music and news from around the world"
        val longTitle = "Miles Davis — Blue in Green, live from the studio, with an extended introduction and credits"
        instrumentation.runOnMainSync {
            theme.value = ThemeId.Dark to false
            font.floatValue = 1.65f
            presentation.value = playing.copy(station = station.copy(name = longName), liveTitle = longTitle)
        }
        node { it.text?.toString()?.contains(longName) == true }
        node { it.text?.toString()?.contains("Now playing · LIVE · $longTitle") == true }
        assertTrue(panel().contains(control("Pause")) && panel().contains(control("Stop")))
        capture("03-long-metadata-large-font")
        instrumentation.runOnMainSync {
            presentation.value = playing.copy(status = PlayerStatus.StreamFailed, control = StationControl.Play,
                liveTitle = null, failure = Kind.RetryExhausted, lastFailure = Kind.DnsFailure, isActivelyPlaying = false)
            art.value = false
        }
        val description = instrumentation.targetContext.getString(R.string.playback_reconnect_exhausted_with_reason,
            instrumentation.targetContext.getString(R.string.playback_dns_failed))
        capture("07-error")
        node { it.text?.toString()?.contains(description) == true || it.stateDescription?.toString() == description }
        instrumentation.runOnMainSync {
            font.floatValue = 1f
            presentation.value = playing
        }
        node { it.text?.toString()?.contains(station.name) == true }
        capture("04-initials")
    }

    @Test fun lastSignalRetainsInternationalLabelsAndFullTouchTargetsAtLargeFontScale() =
        checkInternationalLabelsAndTouchTargets(ThemeId.LastSignal)

    @Test fun odysseyRetainsInternationalLabelsAndFullTouchTargetsAtLargeFontScale() =
        checkInternationalLabelsAndTouchTargets(ThemeId.Odyssey)

    @Test fun phosphorRetainsInternationalLabelsAndFullTouchTargetsAtLargeFontScale() =
        checkInternationalLabelsAndTouchTargets(ThemeId.Phosphor)

    @Test fun amberRetainsInternationalLabelsAndFullTouchTargetsAtLargeFontScale() =
        checkInternationalLabelsAndTouchTargets(ThemeId.Amber)

    @Test fun standardPalettesRetainInternationalLabelsAndTouchTargetsAtLargeFontScale() = show {
        val standard = listOf(ThemeId.System, ThemeId.Dark, ThemeId.Classic, ThemeId.Cyberpunk,
            ThemeId.Nordic, ThemeId.Graphite, ThemeId.Ivory, ThemeId.Obsidian)
        for (choice in standard) verifyInternationalLabelsAndTouchTargets(choice, systemDark = false)
        verifyInternationalLabelsAndTouchTargets(ThemeId.System, systemDark = true)
    }

    @Test fun everyPaletteShowsFocusAndPressedFeedbackWithoutActivatingTransport() {
        val selected = mutableStateOf(ThemeId.Dark to false)
        val focused = AtomicBoolean()
        val clicks = AtomicInteger()
        val originalScale = shell("settings get global animator_duration_scale").trim()
        val idleFocus = FocusRequester()
        val buttonFocus = FocusRequester()
        try {
            shell("settings put global animator_duration_scale 1")
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        val (choice, dark) = selected.value
                        TuneScapeTheme(ThemeSpecifications.resolve(choice, dark)) {
                            Box(Modifier.fillMaxSize().background(UiColors.background), contentAlignment = Alignment.Center) {
                                // An inert second target permits an explicit unfocused-button
                                // state while the fixture remains in keyboard input mode.
                                Box(Modifier.align(Alignment.TopStart).size(1.dp).focusRequester(idleFocus).focusable())
                                IconAction(Glyph.Play, "Theme feedback", UiColors.action, { clicks.incrementAndGet() },
                                    Modifier.focusRequester(buttonFocus).onFocusChanged { focused.set(it.hasFocus) })
                            }
                        }
                    }
                }
                instrumentation.waitForIdleSync()
                node { it.contentDescription == "Theme feedback" && it.isClickable }
                fun pixels(bounds: Rect): IntArray {
                    val image = screenshot()
                    return try {
                        IntArray(bounds.width() * bounds.height()).also {
                            image.getPixels(it, 0, bounds.width(), bounds.left, bounds.top, bounds.width(), bounds.height())
                        }
                    } finally { image.recycle() }
                }
                fun touch(action: Int, down: Long, bounds: Rect) {
                    val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                        bounds.exactCenterX(), bounds.exactCenterY(), 0)
                    try {
                        event.source = InputDevice.SOURCE_TOUCHSCREEN
                        assertTrue(automation.injectInputEvent(event, true))
                    } finally { event.recycle() }
                }
                val choices = ThemeId.entries.map { it to false } + (ThemeId.System to true)
                for (choice in choices) {
                    instrumentation.runOnMainSync { selected.value = choice }
                    instrumentation.waitForIdleSync()
                    val target = bounds(node { it.contentDescription == "Theme feedback" && it.isClickable })
                    shell("input keyevent KEYCODE_TAB")
                    instrumentation.runOnMainSync { idleFocus.requestFocus() }
                    ui.await { !focused.get() }
                    val idle = pixels(target)
                    instrumentation.runOnMainSync { buttonFocus.requestFocus() }
                    ui.await { focused.get() && !idle.contentEquals(pixels(target)) }
                    instrumentation.runOnMainSync { idleFocus.requestFocus() }
                    ui.await { !focused.get() }
                    SystemClock.sleep(500)
                    val released = pixels(target)
                    val down = SystemClock.uptimeMillis()
                    touch(MotionEvent.ACTION_DOWN, down, target)
                    try {
                        ui.await { !released.contentEquals(pixels(target)) }
                    } finally { touch(MotionEvent.ACTION_CANCEL, down, target) }
                    assertEquals(0, clicks.get())
                    Log.i("TuneScapeThemeFeedback", "theme=${choice.first.id} system_dark=${choice.second} focus=true press=true actions=0")
                }
            }
        } finally {
            if (originalScale == "null") shell("settings delete global animator_duration_scale")
            else shell("settings put global animator_duration_scale $originalScale")
        }
    }

    private fun checkInternationalLabelsAndTouchTargets(choice: ThemeId) = show {
        verifyInternationalLabelsAndTouchTargets(choice, systemDark = false)
    }

    private fun verifyInternationalLabelsAndTouchTargets(choice: ThemeId, systemDark: Boolean) {
        val name = "Żółć 東京 — International long name for live radio and regional broadcasts"
        val title = "Łódź — Extended multilingual studio session with credits"
        instrumentation.runOnMainSync {
            nav.closeNowPlaying()
            theme.value = choice to systemDark
            font.floatValue = 1.65f
            presentation.value = playing.copy(station = station.copy(name = name), liveTitle = title)
        }
        node { it.text?.toString()?.contains(name) == true }
        node { it.text?.toString()?.contains(title) == true }
        val minimum = (48 * instrumentation.targetContext.resources.displayMetrics.density).toInt()
        val pause = control("Pause")
        val stop = control("Stop")
        assertTrue(panel().contains(pause) && panel().contains(stop))
        assertTrue(pause.width() >= minimum && pause.height() >= minimum)
        assertTrue(stop.width() >= minimum && stop.height() >= minimum)
        node { it.contentDescription == "Pause" && it.isEnabled && it.isClickable }
        node { it.contentDescription == "Stop" && it.isEnabled && it.isClickable }
        val expand = node { it.actionList.any { action -> action.label == "Open Now Playing" } }
        assertTrue(expand.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        fullPlayer()
        val fullPause = bounds(node { it.contentDescription == "Pause" && it.isEnabled && it.isClickable })
        val fullStop = bounds(node { it.contentDescription == "Stop" && it.isEnabled && it.isClickable })
        assertTrue(fullPause.width() >= minimum && fullPause.height() >= minimum)
        assertTrue(fullStop.width() >= minimum && fullStop.height() >= minimum)
    }

    private fun show(test: () -> Unit) {
        val rows = listOf("Radio Monte Carlo", "Jazz Horizon", "Blue Resonance", "Coastline Radio", "Vinyl Loom", "Ambient Valley")
            .mapIndexed { index, name -> RadioStation("sample-$index", name, "https://fixture.invalid/$index",
                codec = if (index % 2 == 0) "AAC" else "MP3", bitrate = 128 + index * 32) }
        val png = artworkFixture(80, 80, 0xFF264D76.toInt())
        val store = StationArtworkStore(
            File(instrumentation.targetContext.cacheDir, "mini-player-evidence"),
            fetch = { _, request, _ ->
                request()
                EncodedArtwork(png, "image/png")
            },
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                window = activity.window
                activity.setContent {
                    val (choice, dark) = theme.value
                    val systemDensity = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(systemDensity.density, font.floatValue)) {
                        val specification = ThemeSpecifications.resolve(choice, dark)
                        TuneScapeTheme(if (visuals.value == StandardVisuals) specification
                            else ThemeSpecification(specification.colors, visuals.value)) {
                            Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
                                contentAlignment = Alignment.TopCenter) {
                                Box(Modifier.widthIn(max = if (font.floatValue > 1f) 332.dp else 560.dp)) {
                                    val player = presentation.value
                                    TuneScapeAppShell(nav, AppContent(stations = rows), playback = player.copy(
                                        station = player.station?.copy(faviconUrl = if (art.value) "https://fixture.invalid/mini.png" else null),
                                    ), stationArtwork = store, onPlayerToggle = {
                                        actions.add("toggle")
                                        presentation.value = if (player.status == PlayerStatus.Playing) {
                                            player.copy(status = PlayerStatus.Paused, control = StationControl.Resume, isActivelyPlaying = false)
                                        } else playing
                                    }, onPlayerStop = {
                                        actions.add("stop")
                                        presentation.value = PlaybackPresentation()
                                    })
                                }
                            }
                        }
                    }
                }
            }
            try {
                panel()
                ui.await { store.stats().decoded == 1 || store.stats().diskHits == 1 }
                test()
            } finally {
                store.setEnabled(false)
            }
        }
    }

    private fun hasPanel(): Boolean {
        refreshPlayerViewport()
        return ui.nodes().any { it.viewIdResourceName == "mini-player" }
    }

    private fun fullPlayer() {
        node { it.contentDescription?.toString() == "Close Now Playing" }
        assertEquals(Detail.NowPlaying, nav.state.value.detail)
    }

    private fun panel() = bounds(node { it.viewIdResourceName == "mini-player" })
    private fun waveform() = bounds(node { it.viewIdResourceName == "mini-player-waveform" })
    private fun control(label: String): Rect {
        val panel = panel()
        return bounds(node { candidate ->
            candidate.contentDescription?.toString() == label && panel.contains(bounds(candidate))
        })
    }

    private fun node(match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        var result: AccessibilityNodeInfo? = null
        ui.await {
            refreshPlayerViewport()
            result = ui.nodes().find(match)
            result != null
        }
        return checkNotNull(result)
    }

    private fun bounds(node: AccessibilityNodeInfo) = Rect().also(node::getBoundsInScreen)

    private fun screenshot(): Bitmap {
        val stream = automation.executeShellCommand("screencap -p")
        return ParcelFileDescriptor.AutoCloseInputStream(stream).use { checkNotNull(BitmapFactory.decodeStream(it)) }
    }

    private fun sample(): Int {
        val b = waveform()
        val image = screenshot()
        return try {
            var hash = 1
            for (y in b.top until b.bottom step 3) {
                for (x in b.left until b.right step 3) hash = hash * 31 + image.getPixel(x, y)
            }
            hash
        } finally {
            image.recycle()
        }
    }

    private fun moving() {
        val initial = sample()
        ui.await { sample() != initial }
    }

    private fun static(): Int {
        var latest = 0
        ui.await {
            val first = sample()
            SystemClock.sleep(190)
            val second = sample()
            SystemClock.sleep(190)
            latest = sample()
            first == second && second == latest
        }
        return latest
    }

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(
        automation.executeShellCommand(command),
    ).bufferedReader().use { it.readText() }

    private fun recordFrames(label: String) {
        if (!capture) return
        val source = HandlerThread("Mini Player frame evidence").apply { start() }
        val frames = AtomicInteger()
        val listener = Window.OnFrameMetricsAvailableListener { _, _, _ -> frames.incrementAndGet() }
        instrumentation.runOnMainSync { window.addOnFrameMetricsAvailableListener(listener, Handler(source.looper)) }
        val start = Process.getElapsedCpuTime()
        try {
            SystemClock.sleep(900)
        } finally {
            instrumentation.runOnMainSync { window.removeOnFrameMetricsAvailableListener(listener) }
            source.quitSafely()
            source.join(2000)
        }
        Log.i("TuneScapeMiniPlayer", "state=$label interval_ms=900 frames=${frames.get()}" +
            " process_cpu_ms=${Process.getElapsedCpuTime() - start}")
    }

    private fun capture(name: String) {
        if (!capture) return
        SystemClock.sleep(180)
        val directory = File(instrumentation.targetContext.filesDir, "stage-1i2c").apply { check(isDirectory || mkdirs()) }
        val image = screenshot()
        try {
            File(directory, "$name.png").outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            image.recycle()
        }
    }
}
