package io.github.grzesiekkedzior.tunescape.playback

import android.app.Instrumentation
import android.content.Intent
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.test.core.app.ActivityScenario
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.fixtureStationPage
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okio.Buffer

private const val PROBE_TAG = "TuneScapeLifecycleProbe"
private const val MINUTE_MS = 60_000L
private const val SOAK_LONG_MODE = "Soak60"

/** Host-armed process and soak probes reuse the production service and the controlled test transport. */
@OptIn(markerClass = [UnstableApi::class])
internal fun runPlaybackLifecycleProbe(instrumentation: Instrumentation, mode: String) = runBlocking {
    val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
    if (mode in setOf("Idle", "CatalogLoading", "ArtworkLoading")) {
        runIdleProcessProbe(app, mode)
        return@runBlocking
    }
    require(mode in setOf("Connecting", "Buffering", "Playing", "Paused", "Reconnect", "Soak", SOAK_LONG_MODE))
    val soak = mode == "Soak" || mode == SOAK_LONG_MODE
    val decoder = ProbeDecoder()
    val engines = mutableListOf<ExoPlayerPlaybackEngine>()
    ControlledRadio().use { radio ->
        val server = radio.server()
        repeat(if (mode == "Reconnect") 4 else 1) { server.enqueue(probeResponse(instrumentation, mode)) }
        val policy = if (mode == "Connecting" || mode == "Buffering") {
            StreamNetworkPolicy(headersMillis = 75_000, preparationMillis = 90_000, readMillis = 75_000)
        } else StreamNetworkPolicy()

        onProbeMain {
            app.engineForTest = {
                ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also {
                    engines.add(it)
                    it.addDiagnostics(decoder, muted = true)
                }
            }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var controller: SessionPlaybackController
                scenario.onActivity { controller = SessionPlaybackController(it, it.lifecycle) }
                withTimeout(15_000) { controller.connection.first { it == SessionPlaybackController.Connection.Connected } }
                if (soak) logPlaybackProbeResources("soak-before", 1, 0)
                onProbeMain { controller.play(RadioStation("probe", "Controlled radio", radio.url(server, "on-air"))) }
                if (mode == "Paused") {
                    withTimeout(20_000) { controller.state.first { it.phase == PlaybackPhase.Playing } }
                    onProbeMain { controller.pause() }
                }
                withTimeout(25_000) {
                    controller.state.first {
                        when {
                            soak -> it.phase == PlaybackPhase.Playing
                            mode == "Reconnect" -> it.phase == PlaybackPhase.Connecting && it.failure?.httpStatus == 503
                            else -> it.phase == PlaybackPhase.valueOf(mode)
                        }
                    }
                }
                val engine = onProbeMain { engines.single() }
                if (soak) {
                    try {
                        val power = app.getSystemService(PowerManager::class.java)
                        suspend fun turnScreenOff() {
                            scenario.moveToState(Lifecycle.State.CREATED)
                            runProbeShell(instrumentation, "input keyevent KEYCODE_SLEEP")
                            withTimeout(8_000) { while (power.isInteractive) delay(50) }
                        }
                        if (mode == "Soak") turnScreenOff()
                        Log.i(PROBE_TAG, "READY mode=$mode phase=Playing screenInteractive=${power.isInteractive}")
                        if (mode == SOAK_LONG_MODE) check(power.isInteractive) { "Expected screen on at start" }
                        runSoak(engine, radio, decoder, power, if (mode == SOAK_LONG_MODE) 60 else 30) {
                            if (mode == SOAK_LONG_MODE) turnScreenOff()
                        }
                        onProbeMain { controller.stop() }
                        withTimeout(15_000) { controller.state.first { it.phase == PlaybackPhase.Idle } }
                        val finishedCall = checkNotNull(radio.finished.poll(8, TimeUnit.SECONDS)) {
                            "Missing canceled stream completion"
                        }
                        check(radio.started.single() === finishedCall) { "Unexpected stream call completed" }
                        check(server.requestCount == 1) { "Unexpected stream replacement" }
                        logPlaybackProbeResources("soak-stopped", 1, 0)
                        onProbeMain { controller.close() }
                        withTimeout(15_000) { engine.state.first { it.failure?.kind == PlaybackFailure.Kind.Released } }
                        logPlaybackProbeResources("soak-released", 0, 0)
                    } finally {
                        runProbeShell(instrumentation, "input keyevent KEYCODE_WAKEUP")
                        runProbeShell(instrumentation, "wm dismiss-keyguard")
                    }
                } else {
                    checkNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "Missing controlled stream request" }
                    val phase = if (mode == "Reconnect") mode else engine.state.value.phase.name
                    Log.i(PROBE_TAG, "READY mode=$mode phase=$phase")
                    awaitCancellation()
                }
            }
        } finally {
            onProbeMain {
                app.stopService(Intent(app, PlaybackSessionService::class.java))
                app.engineForTest = null
            }
        }
    }
}

private suspend fun runIdleProcessProbe(app: PlaybackTestApplication, mode: String) {
    val base = app.stationRepository
    val fixtureStation = RadioStation("artwork-probe", "Controlled artwork", "https://radio.audit.test/live",
        faviconUrl = "https://radio.audit.test/logo")
    val cache = File(app.cacheDir, "stage-1f6-process-artwork")
    if (mode == "ArtworkLoading") {
        app.stationArtworkForTest = StationArtworkStore(cache, fetch = { _, request, _ ->
            request()
            Log.i(PROBE_TAG, "READY mode=$mode phase=$mode")
            awaitCancellation()
        })
    }
    app.stationRepositoryForTest = object : StationRepository by base {
        override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
            if (mode == "CatalogLoading") {
                Log.i(PROBE_TAG, "READY mode=$mode phase=$mode")
                awaitCancellation()
            }
            val page = if (mode == "ArtworkLoading") listOf(fixtureStation) else emptyList()
            return fixtureStationPage(page, limit, offset)
        }
    }
    try {
        ActivityScenario.launch(MainActivity::class.java).use {
            if (mode == "Idle") Log.i(PROBE_TAG, "READY mode=$mode phase=$mode")
            awaitCancellation()
        }
    } finally {
        app.stationRepositoryForTest = null
        app.stationArtworkForTest = null
    }
}

private fun probeResponse(instrumentation: Instrumentation, mode: String): MockResponse {
    val response = MockResponse.Builder().addHeader("Content-Type", "audio/mpeg")
    if (mode == "Connecting") return response.onResponseStart(SocketEffect.Stall).build()
    if (mode == "Reconnect") return response.code(503).addHeader("Retry-After", "4").build()
    val sample = instrumentation.context.assets.open("radio-tone.mp3").use { it.readBytes() }
    val body = Buffer()
    val toneCopies = when (mode) {
        SOAK_LONG_MODE -> 530
        "Soak" -> 260
        else -> 8
    }
    repeat(toneCopies) { body.write(sample) }
    response.body(body).throttleBody(4_096, 460, TimeUnit.MILLISECONDS)
    if (mode == "Buffering") response.bodyDelay(65, TimeUnit.SECONDS)
    return response.build()
}

private suspend fun runSoak(
    engine: ExoPlayerPlaybackEngine,
    radio: ControlledRadio,
    decoder: ProbeDecoder,
    power: PowerManager,
    minutes: Int,
    afterFiveMinutes: suspend () -> Unit,
) = coroutineScope {
    val transitions = AtomicInteger()
    val collector = launch {
        engine.state.collect { if (it.phase != PlaybackPhase.Playing) transitions.incrementAndGet() }
    }
    try {
        val start = SystemClock.elapsedRealtime()
        val initialBuffers = decoder.renderedBuffers
        var previousBuffers = initialBuffers
        repeat(minutes) { interval ->
            val minute = interval + 1
            delay((start + minute * MINUTE_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            val seconds = (SystemClock.elapsedRealtime() - start) / 1_000
            val active = radio.started.size - radio.finished.size
            val buffers = decoder.renderedBuffers
            Log.i(PROBE_TAG, "SOAK seconds=$seconds phase=${engine.state.value.phase} active=$active buffers=$buffers underruns=${decoder.underruns.get()} screenInteractive=${power.isInteractive}")
            if (minute == 1 || minute % 5 == 0) logPlaybackProbeResources("soak-$seconds", 1, active)
            if (minute == 5) afterFiveMinutes()
            check(engine.state.value.phase == PlaybackPhase.Playing && active == 1) { "Stream interrupted during soak" }
            check(buffers > previousBuffers) { "Decoder output stalled in minute $minute" }
            previousBuffers = buffers
        }
        val elapsed = SystemClock.elapsedRealtime() - start
        check(elapsed >= minutes * MINUTE_MS)
        check(decoder.renderedBuffers > initialBuffers) { "Decoder output did not advance" }
        check(transitions.get() == 0) { "Observed ${transitions.get()} non-Playing snapshots" }
        Log.i(PROBE_TAG, "SOAK_COMPLETE milliseconds=$elapsed requests=${radio.started.size} buffers=${decoder.renderedBuffers} transitions=${transitions.get()}")
    } finally {
        collector.cancel()
    }
}

internal fun logPlaybackProbeResources(sample: String, owners: Int, activeCalls: Int) {
    val descriptors = File("/proc/self/fd").listFiles().orEmpty().mapNotNull { descriptor ->
        try {
            val target = Os.readlink(descriptor.path)
            when {
                target.startsWith("socket:") -> "socket"
                target.startsWith("pipe:") -> "pipe"
                target.startsWith("anon_inode:") -> "anon"
                target.contains("/station-artwork-") -> "artwork"
                target.startsWith("/dev/") -> "device"
                target.startsWith("/") -> "path"
                else -> "other"
            }
        } catch (_: ErrnoException) {
            // A descriptor may close while the snapshot is being read.
            null
        }
    }
    val counts = descriptors.groupingBy { it }.eachCount().toSortedMap()
    val threads = File("/proc/self/task").listFiles().orEmpty()
    val threadTypes = threads.mapNotNull { task ->
        try {
            val name = File(task, "comm").readText().trim()
            when {
                name.startsWith("ExoPlayer") || name.startsWith("MediaCodec") || name.startsWith("Audio") -> "media"
                name.startsWith("binder") || name.startsWith("HwBinder") -> "binder"
                name.startsWith("OkHttp") || name.startsWith("TuneScape") || name.startsWith("MockWebServer") -> "network"
                name.startsWith("DefaultDispatch") || name.startsWith("kotlinx") -> "coroutine"
                name.startsWith("RenderThread") -> "render"
                else -> "other"
            }
        } catch (_: IOException) {
            null
        }
    }.groupingBy { it }.eachCount().toSortedMap()
    val runtime = Runtime.getRuntime()
    val javaBytes = runtime.totalMemory() - runtime.freeMemory()
    val graphicsKb = Debug.MemoryInfo().also(Debug::getMemoryInfo).getMemoryStat("summary.graphics")
    Log.i(PROBE_TAG,
        "RESOURCE sample=$sample owners=$owners calls=$activeCalls fd=${descriptors.size} fdTypes=$counts" +
            " threads=${threads.size} pssKb=${Debug.getPss()} nativeBytes=${Debug.getNativeHeapAllocatedSize()}" +
            " javaBytes=$javaBytes cpuMs=${Process.getElapsedCpuTime()} graphicsKb=$graphicsKb threadTypes=$threadTypes")
}

internal fun runProbeShell(instrumentation: Instrumentation, command: String) {
    ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
        .bufferedReader().use { it.readText() }
}

private suspend fun <T> onProbeMain(action: () -> T): T = withContext(Dispatchers.Main) { action() }

@OptIn(markerClass = [UnstableApi::class])
private class ProbeDecoder : AnalyticsListener {
    private val counters = AtomicReference<DecoderCounters>()
    val underruns = AtomicInteger()
    val renderedBuffers: Int get() = counters.get()?.let { it.ensureUpdated(); it.renderedOutputBufferCount } ?: 0

    override fun onAudioEnabled(eventTime: AnalyticsListener.EventTime, decoderCounters: DecoderCounters) {
        counters.set(decoderCounters)
    }

    override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime, bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
        underruns.incrementAndGet()
    }
}
