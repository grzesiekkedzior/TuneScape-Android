package io.github.grzesiekkedzior.tunescape.ui

import android.app.Instrumentation
import android.graphics.Color
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Window
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkVariant
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.playback.ControlledRadio
import io.github.grzesiekkedzior.tunescape.playback.ExoPlayerPlaybackEngine
import io.github.grzesiekkedzior.tunescape.playback.PlaybackOutputEvidence
import io.github.grzesiekkedzior.tunescape.playback.PlaybackPhase
import io.github.grzesiekkedzior.tunescape.playback.awaitProgressive
import io.github.grzesiekkedzior.tunescape.playback.onProgressiveMain
import io.github.grzesiekkedzior.tunescape.playback.playbackIdentity
import io.github.grzesiekkedzior.tunescape.playback.progressiveAsset
import io.github.grzesiekkedzior.tunescape.ui.components.StationListItem
import io.github.grzesiekkedzior.tunescape.ui.components.stationLogo
import io.github.grzesiekkedzior.tunescape.ui.discover.CatalogStationList
import io.github.grzesiekkedzior.tunescape.ui.discover.CountryDirectory
import io.github.grzesiekkedzior.tunescape.ui.discover.StationRows
import io.github.grzesiekkedzior.tunescape.ui.nowplaying.MiniPlayer
import io.github.grzesiekkedzior.tunescape.ui.nowplaying.NowPlaying
import io.github.grzesiekkedzior.tunescape.ui.navigation.AdaptiveLayoutPolicy
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerStatus
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import io.github.grzesiekkedzior.tunescape.ui.theme.TuneScapeTheme
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeSpecifications
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.surfaceDetails
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import okio.Buffer

private const val TAG = "TuneScapeStationScroll"

private data class ScrollFixture(
    val list: LazyListState,
    val rows: StationRows,
    val whole: Boolean,
    val artwork: StationArtworkStore?,
    val playing: Boolean,
    val countries: List<Country> = emptyList(),
    val paused: Boolean = false,
)

/** Opt-in platform frame measurements with the production list, row and local artwork path. */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
internal fun runStationScrollProbe(instrumentation: Instrumentation) = runBlocking {
    check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
    val png = artworkFixture(88, 52, Color.MAGENTA, transparent = true)
    val directory = File(instrumentation.targetContext.cacheDir, "station-scroll-probe-${SystemClock.elapsedRealtime()}")
    val fixture = mutableStateOf<ScrollFixture?>(null)
    val arguments = androidx.test.platform.app.InstrumentationRegistry.getArguments()
    val withMiniPlayer = arguments.getString("stationScrollMiniPlayer") == "true"
    val adaptive = arguments.getString("stationScrollAdaptive") == "true"
    val selectedTheme = arguments.getString("stationScrollTheme")?.let { id ->
        ThemeId.entries.single { it.id == id }
    } ?: ThemeId.Dark
    val systemDark = arguments.getString("stationScrollSystemDark") == "true"
    val original = ThemeSpecifications.resolve(selectedTheme, systemDark)
    val diagnostic = arguments.getString("stationScrollDiagnostic")
    // Controlled isolation of expensive layers. These variants exist only in the probe.
    val specification = if (diagnostic == null) original else {
        check(selectedTheme == ThemeId.LastSignal)
        val components = original.visuals.components
        val isolated = when (diagnostic) {
            "screen-grain" -> components.copy(screen = components.screen.copy(texture = null))
            "row-grain" -> components.copy(
                playbackButton = components.playbackButton.copy(texture = null),
                favoriteButton = components.favoriteButton.copy(texture = null),
            )
            "row-borders" -> components.copy(
                playbackButton = components.playbackButton.copy(directOutline = true),
                favoriteButton = components.favoriteButton.copy(directOutline = true),
                artwork = components.artwork.copy(directOutline = true),
            )
            else -> error("Unknown diagnostic: $diagnostic")
        }
        original.copy(visuals = original.visuals.copy(components = isolated))
    }
    val compareArtwork = arguments.getString("stationScrollCompareArtwork") == "true"
    val comparePaused = withMiniPlayer && arguments.getString("stationScrollComparePaused") == "true"
    val compositions = AtomicInteger()
    val plays = AtomicInteger()
    val countryRows = (0 until 120).map {
        Country("${'A' + it / 26}${'A' + it % 26}", "Country ${it.toString().padStart(3, '0')}")
    }
    val listenerThread = HandlerThread("Station frame metrics").apply { start() }
    try {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            val tone = progressiveAsset("radio-tone.mp3")
            server.enqueue(MockResponse.Builder().addHeader("Content-Type", "audio/mpeg")
                .body(Buffer().apply { repeat(180) { write(tone) } })
                .throttleBody(8192, 300, TimeUnit.MILLISECONDS).build())
            val stations = List(600) { index ->
                RadioStation("scroll-$index", "Station ${index.toString().padStart(3, '0')}",
                    radio.url(server, "live"), faviconUrl = "https://artwork.example.org/$index.png",
                    tags = listOf("jazz", "local"), codec = "MP3", bitrate = 128)
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var window: Window
                lateinit var engine: ExoPlayerPlaybackEngine
                var rate = 0f
                val output = PlaybackOutputEvidence()
                scenario.onActivity { activity ->
                    window = activity.window
                    rate = checkNotNull(window.decorView.display).refreshRate
                    engine = ExoPlayerPlaybackEngine(activity, network = radio.client())
                    engine.addDiagnostics(output, muted = true)
                    activity.setContent {
                        TuneScapeTheme(specification) {
                            val listContent: @androidx.compose.runtime.Composable () -> Unit = {
                                fixture.value?.let { sample ->
                                    if (sample.countries.isNotEmpty()) {
                                        CountryDirectory(sample.countries, sample.list, open = {}) {}
                                    } else {
                                        CatalogStationList(sample.rows, { station, visible ->
                                            SideEffect { compositions.incrementAndGet() }
                                            val selected = (sample.playing || sample.paused) && station.id == stations[2].id
                                            StationListItem(station.playbackIdentity(), selected, selected && sample.playing,
                                                favorite = false, artwork = null, onFavorite = {},
                                                onPlayback = { plays.incrementAndGet() },
                                                logo = stationLogo(sample.artwork, station.faviconUrl, visible),
                                                playbackStatus = if (selected && sample.paused) PlayerStatus.Paused else null,
                                                control = when {
                                                    selected && sample.paused -> StationControl.Resume
                                                    selected && sample.playing -> StationControl.Pause
                                                    else -> StationControl.Play
                                                },
                                                onRowTap = if (sample.whole && !selected) {
                                                    { plays.incrementAndGet() }
                                                } else null)
                                        }, sample.list, heading = {}, onMore = {}) {}
                                    }
                                }
                            }
                            if (adaptive) {
                                BoxWithConstraints(Modifier.fillMaxSize().background(UiColors.background)
                                    .surfaceDetails(UiVisuals.components.screen, UiColors.divider)
                                    .windowInsetsPadding(WindowInsets.safeDrawing)) {
                                    val width = maxWidth - UiVisuals.dividerWidth
                                    val dual = AdaptiveLayoutPolicy.isDualPane(width.value, maxHeight.value, LocalDensity.current.fontScale)
                                    val sample = fixture.value
                                    if (dual) {
                                        Row(Modifier.fillMaxSize()) {
                                            Box(Modifier.width(AdaptiveLayoutPolicy.catalogWidth(width.value).dp).fillMaxHeight()) { listContent() }
                                            androidx.compose.material3.VerticalDivider(Modifier.fillMaxHeight(), UiVisuals.dividerWidth, UiColors.divider)
                                            if (sample != null) Box(Modifier.weight(1f).fillMaxHeight()) {
                                                NowPlaying(stations[2].playbackIdentity(), if (sample.playing) "LIVE" else "Paused",
                                                    "Controlled audio", streamInfo = null, production = true, countryName = null,
                                                    artwork = null, logo = stationLogo(sample.artwork, stations[2].faviconUrl, true, ArtworkVariant.Large),
                                                    favorite = false, onBack = null, onTag = null, onFavorite = {},
                                                    control = if (sample.playing) StationControl.Pause else StationControl.Resume,
                                                    toggle = {}, stop = {}, animateWaveform = sample.playing,
                                                    allowExpandedFallback = sample.artwork != null, persistentPane = true)
                                            }
                                        }
                                    } else {
                                        Column(Modifier.fillMaxSize()) {
                                            Box(Modifier.weight(1f)) { listContent() }
                                            if (sample != null) MiniPlayer(stations[2].playbackIdentity(),
                                                if (sample.playing) "Now playing · LIVE" else "Paused", "Controlled audio", artwork = null,
                                                open = {}, control = if (sample.playing) StationControl.Pause else StationControl.Resume,
                                                toggle = {}, stop = {}, logo = stationLogo(sample.artwork, stations[2].faviconUrl, true),
                                                animateWaveform = sample.playing)
                                        }
                                    }
                                }
                            } else if (withMiniPlayer) {
                                val screen = if (comparePaused) Modifier.background(UiColors.background)
                                    .surfaceDetails(UiVisuals.components.screen, UiColors.divider) else Modifier
                                Column(Modifier.fillMaxSize().then(screen)) {
                                    Box(Modifier.weight(1f), content = { listContent() })
                                    val sample = fixture.value
                                    if (sample != null && (sample.playing || sample.paused)) {
                                        val playing = sample.playing
                                        MiniPlayer(stations[2].playbackIdentity(), if (playing) "Now playing · LIVE" else "Paused",
                                            if (playing) "Controlled audio" else null, artwork = null, open = {},
                                            control = if (playing) StationControl.Pause else StationControl.Resume,
                                            toggle = {}, stop = {}, animateWaveform = playing)
                                    }
                                }
                            } else {
                                Box(Modifier.fillMaxSize(), content = { listContent() })
                            }
                        }
                    }
                }
                try {
                    Log.i(TAG, "display_hz=$rate theme=${selectedTheme.id} system_dark=$systemDark diagnostic=$diagnostic")
                    val reduced = arguments.getString("stationScrollQuick") == "true"
                    val sizes = if (reduced || withMiniPlayer) listOf(200) else listOf(50, 200, 600)
                    suspend fun exercise(sample: ScrollFixture, name: String) {
                        onProgressiveMain { fixture.value = sample }
                        delay(450)
                        val height = onProgressiveMain { window.decorView.height }
                        val width = onProgressiveMain { window.decorView.width }
                        val resources = instrumentation.targetContext.resources
                        val startX = (width * .37f).roundToInt()
                        val startY = (height * .64f).roundToInt()
                        val mixedDx = (42 * resources.displayMetrics.density).roundToInt()
                        val finish = (height * .27f).roundToInt()
                        for (path in listOf("vertical", "turn")) {
                            repeat(if (reduced) 2 else 3) { run ->
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    sample.list.scrollToItem(0)
                                }
                                delay(180)
                                val stats = mutableListOf<ScrollFrame>()
                                val dropped = AtomicInteger()
                                val before = compositions.get()
                                val startIndex = onProgressiveMain { sample.list.firstVisibleItemIndex }
                                val listener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
                                    dropped.addAndGet(lost)
                                    if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) {
                                        val frame = ScrollFrame(metrics.getMetric(FrameMetrics.TOTAL_DURATION),
                                            metrics.getMetric(FrameMetrics.DEADLINE),
                                            metrics.getMetric(FrameMetrics.INPUT_HANDLING_DURATION),
                                            metrics.getMetric(FrameMetrics.ANIMATION_DURATION) +
                                                metrics.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) +
                                                metrics.getMetric(FrameMetrics.DRAW_DURATION))
                                        synchronized(stats) { stats.add(frame) }
                                    }
                                }
                                onProgressiveMain {
                                    window.addOnFrameMetricsAvailableListener(listener, Handler(listenerThread.looper))
                                }
                                val dx = if (path == "turn") mixedDx else 0
                                dragStationList(instrumentation, startX, startY, dx, finish)
                                delay(600)
                                val (index, offset) = onProgressiveMain {
                                    window.removeOnFrameMetricsAvailableListener(listener)
                                    sample.list.firstVisibleItemIndex to sample.list.firstVisibleItemScrollOffset
                                }
                                val drained = java.util.concurrent.CountDownLatch(1)
                                Handler(listenerThread.looper).post { drained.countDown() }
                                check(drained.await(3, TimeUnit.SECONDS))
                                // The platform may deliver a late callback after listener removal.
                                // Snapshot once so counts, percentiles and raw samples agree.
                                val captured = synchronized(stats) { stats.toList() }
                                val ordered = captured.map { it.total }.sorted()
                                fun percentile(p: Double) = if (ordered.isEmpty()) 0L else
                                    ordered[(ceil(ordered.size * p).toInt() - 1).coerceAtLeast(0)] / 1000
                                val fallback = (1_000_000_000.0 / rate).toLong()
                                val jank = captured.count { it.total > (it.deadline.takeIf { d -> d > 0 } ?: fallback) }
                                Log.i(TAG, "scenario=$name path=$path run=${run + 1} start_index=$startIndex index=$index offset=$offset" +
                                    " frames=${captured.size} jank=$jank p50_us=${percentile(.5)}" +
                                    " p95_us=${percentile(.95)} p99_us=${percentile(.99)}" +
                                    " input_us=${captured.sumOf { it.input } / 1000} main_ui_us=${captured.sumOf { it.ui } / 1000}" +
                                    " row_commits=${compositions.get() - before} dropped=$dropped")
                                Log.i(TAG, "samples=$name path=$path run=${run + 1} durations_us=" +
                                    ordered.joinToString(",") { (it / 1000).toString() })
                                check(plays.get() == 0) { "A scroll attempted to play a station" }
                            }
                        }
                    }
                    if (!withMiniPlayer) {
                        exercise(ScrollFixture(LazyListState(), StationRows(emptyList()), false, null, false, countryRows),
                            "countries-120")
                    }
                    val artworkOptions = if (withMiniPlayer && !compareArtwork) listOf(false) else listOf(false, true)
                    val playbackOptions = when {
                        comparePaused -> listOf(true, false)
                        withMiniPlayer -> listOf(true)
                        reduced -> listOf(false)
                        else -> listOf(false, true)
                    }
                    for (playing in playbackOptions) {
                        val paused = comparePaused && !playing
                        if (playing) {
                            onProgressiveMain { engine.play(stations[2]) }
                            engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                        } else if (paused) {
                            onProgressiveMain(engine::pause)
                            engine.awaitProgressive { it.phase == PlaybackPhase.Paused }
                            // Pause retires the decoder asynchronously. Measure the settled state
                            // only after its current counters and source call have been released.
                            withTimeout(10_000) {
                                while (output.currentRendered != 0 || radio.started.size != radio.finished.size) {
                                    delay(20)
                                }
                            }
                            delay(100)
                        }
                        for (size in sizes) for (artwork in artworkOptions) for (whole in listOf(false, true)) {
                            val statsDir = File(directory, "$playing-$size-$artwork-$whole")
                            val store = if (artwork) StationArtworkStore(statsDir, fetch = { _, request, bytes ->
                                request()
                                bytes(png.size.toLong())
                                EncodedArtwork(png, "image/png")
                            }) else null
                            try {
                                val name = "stations-$size-whole-$whole-art-$artwork-playing-$playing"
                                val cpuStart = Process.getElapsedCpuTime()
                                val timeStart = SystemClock.elapsedRealtime()
                                val nativeStart = Debug.getNativeHeapAllocatedSize()
                                val runtime = Runtime.getRuntime()
                                val javaStart = runtime.totalMemory() - runtime.freeMemory()
                                val retiredBefore = output.rendered.get()
                                val advancesBefore = output.advancing.get()
                                exercise(ScrollFixture(LazyListState(), StationRows(stations.take(size)), whole, store,
                                    playing, paused = paused),
                                    name)
                                val stats = store?.stats()
                                Log.i(TAG, "resources=$name pss_kib=${Debug.getPss()}" +
                                    " threads=${File("/proc/self/task").list()?.size}" +
                                    " fd=${File("/proc/self/fd").list()?.size}" +
                                    " art_requests=${stats?.requests ?: 0} art_decoded=${stats?.decoded ?: 0}" +
                                    " art_active=${stats?.queue?.active ?: 0} art_peak=${stats?.queue?.peakActive ?: 0}" +
                                    " playback_requests=${server.requestCount} owners=1" +
                                    " active_calls=${radio.started.size - radio.finished.size}" +
                                    " output=${output.currentRendered}" +
                                    " retired_output=${output.rendered.get()} advances=${output.advancing.get()}" +
                                    " phase=${engine.state.value.phase}" +
                                    " native_heap_bytes=${Debug.getNativeHeapAllocatedSize()}" +
                                    " native_delta_bytes=${Debug.getNativeHeapAllocatedSize() - nativeStart}" +
                                    " java_heap_bytes=${runtime.totalMemory() - runtime.freeMemory()}" +
                                    " java_delta_bytes=${runtime.totalMemory() - runtime.freeMemory() - javaStart}" +
                                    " cpu_ms=${Process.getElapsedCpuTime() - cpuStart}" +
                                    " wall_ms=${SystemClock.elapsedRealtime() - timeStart}")
                                if (playing) check(engine.state.value.phase == PlaybackPhase.Playing &&
                                    server.requestCount == 1 && output.currentRendered > 0)
                                if (paused) check(engine.state.value.phase == PlaybackPhase.Paused &&
                                    server.requestCount == 1 && radio.started.size == radio.finished.size &&
                                    output.currentRendered == 0 && output.rendered.get() == retiredBefore &&
                                    output.advancing.get() == advancesBefore) {
                                    "Paused scrolling resumed output or opened another source call"
                                }
                            } finally {
                                onProgressiveMain { fixture.value = null }
                                store?.setEnabled(false)
                            }
                        }
                    }
                } finally {
                    onProgressiveMain(engine::releaseImmediately)
                }
            }
        }
    } finally {
        listenerThread.quitSafely()
        listenerThread.join(3000)
    }
}

private data class ScrollFrame(val total: Long, val deadline: Long, val input: Long, val ui: Long)

private fun dragStationList(instrumentation: Instrumentation, x: Int, y: Int, dx: Int, endY: Int) {
    val start = SystemClock.uptimeMillis()
    fun inject(action: Int, px: Float, py: Float) {
        val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, px, py, 0)
        try {
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            check(instrumentation.uiAutomation.injectInputEvent(event, true))
        } finally {
            event.recycle()
        }
    }
    inject(MotionEvent.ACTION_DOWN, x.toFloat(), y.toFloat())
    for (step in 1..16) {
        val turn = minOf(step, 3) / 3f
        val vertical = (step - 3).coerceAtLeast(0) / 13f
        SystemClock.sleep(12)
        inject(MotionEvent.ACTION_MOVE, x + dx * turn, y + (endY - y) * vertical)
    }
    inject(MotionEvent.ACTION_UP, (x + dx).toFloat(), endY.toFloat())
}
