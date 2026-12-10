package io.github.grzesiekkedzior.tunescape.playback

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.Intent
import android.content.res.Configuration
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import io.github.grzesiekkedzior.tunescape.ui.reveal
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

@OptIn(markerClass = [UnstableApi::class])
class CatalogPlaybackAndroidTest {
    private val ui = SearchUiDriver()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ui.app
    private val automation get() = instrumentation.uiAutomation

    @Test
    fun explicitPlaySharesServiceStateAcrossCatalogMiniPlayerAndSystemControls() = runBlocking {
        ControlledRadio().use { radio ->
            val http = radio.server()
            val https = radio.server(tls = true)
            http.enqueue(toneResponse(false, delayMs = 1_800, title = "Synthetic live title"))
            http.enqueue(toneResponse(false, title = "Synthetic resumed title"))
            https.enqueue(toneResponse(true))
            val first = RadioStation("first", "Fixture Radio One", radio.url(http, "first"), codec = "MP3")
            val second = RadioStation("second", "Fixture Radio Two", radio.url(https, "second"), codec = "AAC")
            val rejected = RadioStation("rejected", "Fixture Unavailable", "http://127.0.0.1/stream")
            val diagnostics = PlaybackOutputEvidence()
            withPlayback(radio, CatalogFixture(listOf(first), listOf(first, second, rejected)), diagnostics) { scenario, engines ->
                ui.text(first.name)
                assertTrue(main { engines.isEmpty() })
                assertEquals(0, http.requestCount)
                assertTrue(notifications().isEmpty())
                capture("01-idle-popular")
                val before = resources()

                val began = SystemClock.elapsedRealtime()
                ui.click("Play")
                ui.await { ui.visible("Connecting to player") || ui.visible("Connecting") || ui.visible("Buffering") }
                capture("02-connecting")
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                ui.text("Now playing · LIVE · Synthetic live title")
                val startupMs = SystemClock.elapsedRealtime() - began
                assertTrue(diagnostics.advancing.get() > 0)
                assertEquals("audio/mpeg", diagnostics.format)
                assertEquals("/first", http.takeRequest(3, TimeUnit.SECONDS)?.url?.encodedPath)
                capture("03-selected-playing")
                ui.click("Settings")
                ui.text(first.name)
                capture("04-mini-playing")
                ui.click("Pause")
                awaitEngine(engines, first.id, PlaybackPhase.Paused)
                ui.text("Paused")
                awaitCondition { diagnostics.rendered.get() > 0 }
                assertNotNull(radio.finished.poll(5, TimeUnit.SECONDS))
                capture("06-mini-paused")
                ui.click("Discover")
                ui.text(first.name)
                capture("05-selected-paused")

                shell("cmd media_session dispatch play")
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                assertEquals("/first", http.takeRequest(4, TimeUnit.SECONDS)?.url?.encodedPath)
                assertEquals(2, http.requestCount)
                ui.replace("radio")
                ui.text("Search results")
                ui.text(second.name)
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                capture("07-search-playback")

                ui.click("Countries")
                ui.click("Poland")
                ui.text(second.name)
                capture("08-country-playback")
                clickRowControl(second.name, "Play")
                awaitEngine(engines, second.id, PlaybackPhase.Playing)
                assertEquals("audio/mp4a-latm", diagnostics.format)
                assertEquals("/second", https.takeRequest(4, TimeUnit.SECONDS)?.url?.encodedPath)
                awaitCondition { radio.finished.isNotEmpty() }
                assertEquals(1, main { engines.size })

                if (evidenceEnabled) {
                    try {
                        shell("wm user-rotation lock 1")
                        awaitCondition { orientation(scenario) == Configuration.ORIENTATION_LANDSCAPE }
                        awaitEngine(engines, second.id, PlaybackPhase.Playing)
                    } finally {
                        shell("wm user-rotation lock 0")
                    }
                    awaitCondition { orientation(scenario) == Configuration.ORIENTATION_PORTRAIT }
                    evidence("rotation=landscape_and_portrait playback=retained")
                }
                scenario.recreate()
                ui.text("Now playing · LIVE")
                capture("11-restored")
                assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME))
                awaitEngine(engines, second.id, PlaybackPhase.Playing)
                shell("am start -f 0x24000000 -n ${app.packageName}/.MainActivity")
                ui.text("Now playing · LIVE")
                assertEquals(1, main { engines.size })

                awaitCondition { notifications().isNotEmpty() }
                if (evidenceEnabled) {
                    try {
                        shell("cmd statusbar expand-notifications")
                        ui.await {
                            ui.nodes().any { it.packageName?.toString() == "com.android.systemui" &&
                                (it.text?.toString()?.contains(second.name) == true ||
                                    it.contentDescription?.toString()?.contains(second.name) == true) }
                        }
                        capture("10-notification")
                    } finally {
                        shell("cmd statusbar collapse")
                    }
                }
                ui.click("Settings")
                ui.click("Stop")
                awaitCondition { main { engines.all { it.state.value.phase == PlaybackPhase.Idle ||
                    it.state.value.failure?.kind == PlaybackFailure.Kind.Released } } }
                awaitCondition { notifications().isEmpty() }
                ui.await { !ui.visible(second.name) }
                capture("12-stopped")
                assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
                ui.replace("failure")
                ui.text(rejected.name)
                clickRowControl(rejected.name, "Play")
                ui.text("Stream address rejected")
                capture("09-playback-failure")
                ui.click("Stop")
                ui.text(rejected.name)
                ui.await { !ui.visible("Stream address rejected") }
                ui.await { ui.nodes().any { it.contentDescription == "Play" && it.isEnabled } }
                assertTrue(notifications().isEmpty())
                evidence("http_mp3_startup_ms=$startupMs https_aac_requests=${https.requestCount}" +
                    " advancing=${diagnostics.advancing.get()} rendered=${diagnostics.rendered.get()}" +
                    " before={$before} after={${resources()}}")
            }
        }
    }

    @Test
    fun paginationKeepsPlaybackAndStopRetiresAPendingStationSwitch() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.enqueue(toneResponse(false))
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            val first = RadioStation("base", "Fixture Base", radio.url(server, "base"))
            val next = RadioStation("next", "Fixture Next", radio.url(server, "next"))
            val initial = listOf(first) + (2..50).map { first.copy(id = "page-$it", name = "Fixture Row $it") }
            val repository = CatalogFixture(initial, listOf(first), listOf(next))
            withPlayback(radio, repository, PlaybackOutputEvidence()) { _, engines ->
                ui.text(first.name)
                clickRowControl(first.name, "Play")
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                reveal(ui, next.name, (initial + next).map(RadioStation::name))
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                assertEquals("/base", server.takeRequest(3, TimeUnit.SECONDS)?.url?.encodedPath)
                clickRowControl(next.name, "Play")
                assertEquals("/next", server.takeRequest(4, TimeUnit.SECONDS)?.url?.encodedPath)
                ui.click("Settings")
                ui.click("Stop")
                awaitCondition { main { engines.single().state.value.failure?.kind == PlaybackFailure.Kind.Released } }
                assertEquals(2, server.requestCount)
                assertTrue((1..2).mapNotNull { radio.finished.poll(4, TimeUnit.SECONDS) }.any { it.isCanceled() })
                assertTrue(notifications().isEmpty())
                assertEquals(listOf(0, 50), repository.popularOffsets)
                evidence("switch_requests=${server.requestCount} retained_engines=${main { engines.size }} stopped=true")
            }
        }
    }

    private suspend fun withPlayback(
        radio: ControlledRadio,
        repository: CatalogFixture,
        diagnostics: PlaybackOutputEvidence,
        run: suspend (ActivityScenario<MainActivity>, List<ExoPlayerPlaybackEngine>) -> Unit,
    ) {
        val engines = mutableListOf<ExoPlayerPlaybackEngine>()
        main {
            app.stationRepositoryForTest = repository
            app.engineForTest = {
                val policy = StreamNetworkPolicy()
                ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also {
                    it.addDiagnostics(diagnostics)
                    engines.add(it)
                }
            }
        }
        try {
            shell("cmd statusbar collapse")
            ActivityScenario.launch(MainActivity::class.java).use { run(it, engines) }
        } finally {
            main {
                app.stationRepositoryForTest = null
                app.engineForTest = null
                app.stopService(Intent(app, PlaybackSessionService::class.java))
            }
            awaitCondition { main { engines.all { it.state.value.failure?.kind == PlaybackFailure.Kind.Released } } }
        }
    }

    private suspend fun awaitEngine(engines: List<ExoPlayerPlaybackEngine>, id: String, phase: PlaybackPhase) {
        awaitCondition { main { engines.lastOrNull()?.state?.value?.let { it.station?.id == id && it.phase == phase } == true } }
    }

    private fun notifications() = app.getSystemService(NotificationManager::class.java).activeNotifications
    private fun orientation(scenario: ActivityScenario<MainActivity>): Int {
        var observed = Configuration.ORIENTATION_UNDEFINED
        scenario.onActivity { observed = it.resources.configuration.orientation }
        return observed
    }

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
        .bufferedReader().use { it.readText() }

    private fun clickRowControl(station: String, control: String) {
        ui.await {
            val nodes = ui.nodes().toList()
            val label = nodes.firstOrNull { it.text?.toString() == station } ?: return@await false
            val bounds = android.graphics.Rect().also(label::getBoundsInScreen)
            val candidate = nodes.firstOrNull {
                it.isEnabled && it.contentDescription?.toString() == control &&
                    android.graphics.Rect().also(it::getBoundsInScreen).let { rect ->
                        rect.top <= bounds.centerY() && rect.bottom >= bounds.centerY()
                    }
            }
            candidate?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    private fun toneResponse(aac: Boolean, delayMs: Long = 0, title: String? = null): MockResponse {
        val audio = instrumentation.context.assets.open(if (aac) "radio-tone.aac" else "radio-tone.mp3")
            .use { it.readBytes() }
        val response = MockResponse.Builder().addHeader("Content-Type", if (aac) "audio/aac" else "audio/mpeg")
        val body = Buffer()
        if (title == null) repeat(16) { body.write(audio) } else {
            val interval = 2_048
            val bytes = ByteArray(audio.size * 16) { audio[it % audio.size] }
            val metadata = "StreamTitle='$title';".encodeToByteArray()
            val units = (metadata.size + 15) / 16
            var start = 0
            while (start + interval <= bytes.size) {
                body.write(bytes, start, interval)
                if (start == 0) body.writeByte(units).write(metadata.copyOf(units * 16)) else body.writeByte(0)
                start += interval
            }
            body.write(bytes, start, bytes.size - start)
            response.addHeader("icy-metaint", interval.toString())
        }
        return response.body(body).bodyDelay(delayMs, TimeUnit.MILLISECONDS)
            .throttleBody(4_096, 170, TimeUnit.MILLISECONDS).build()
    }

    private val evidenceEnabled get() = InstrumentationRegistry.getArguments().getString("playbackEvidence") == "true"

    private fun capture(name: String) {
        if (evidenceEnabled) ui.capture(name, "stage-1f5b")
    }

    private fun evidence(message: String) {
        if (evidenceEnabled) Log.i("TuneScapePlaybackUi", message)
    }

    private fun resources() = "pss_kib=${Debug.getPss()} fds=${File("/proc/self/fd").list()?.size}" +
        " threads=${File("/proc/self/task").list()?.size}"

    private suspend fun awaitCondition(condition: suspend () -> Boolean) = withTimeout(12_000) {
        while (!condition()) delay(50)
    }

    private suspend fun <T> main(block: () -> T) = withContext(Dispatchers.Main) { block() }

    private class CatalogFixture(
        private val popular: List<RadioStation>,
        private val search: List<RadioStation>,
        private val next: List<RadioStation> = emptyList(),
    ) : FixtureStationRepository {
        val popularOffsets = java.util.concurrent.CopyOnWriteArrayList<Int>()
        override suspend fun getPopularStations(limit: Int, offset: Int): List<RadioStation> {
            popularOffsets += offset
            return if (offset == 0) popular else next
        }
        override suspend fun searchStations(query: String, limit: Int, offset: Int) = search
        override suspend fun getCountries() = listOf(Country("PL", "Poland"))
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = search
        override suspend fun getTags() = listOf(StationTag("jazz"))
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = search
    }
}

@OptIn(markerClass = [UnstableApi::class])
internal class PlaybackOutputEvidence : AnalyticsListener {
    val advancing = AtomicInteger()
    val rendered = AtomicInteger()
    @Volatile var format: String? = null
        private set

    override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
        advancing.incrementAndGet()
    }

    override fun onAudioInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
    ) {
        this.format = format.sampleMimeType
    }

    override fun onAudioDisabled(eventTime: AnalyticsListener.EventTime, counters: DecoderCounters) {
        counters.ensureUpdated()
        rendered.addAndGet(counters.renderedOutputBufferCount)
    }
}
