package io.github.grzesiekkedzior.tunescape.playback

import android.app.Instrumentation
import android.content.Intent
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.test.core.app.ActivityScenario
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import java.io.File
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
private const val SOAK_MS = 30 * 60 * 1_000L

/** Host-armed process and soak probes reuse the production service and the controlled test transport. */
@OptIn(markerClass = [UnstableApi::class])
internal fun runPlaybackLifecycleProbe(instrumentation: Instrumentation, mode: String) = runBlocking {
    require(mode in setOf("Connecting", "Buffering", "Playing", "Paused", "Soak"))
    val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
    val decoder = ProbeDecoder()
    val engines = mutableListOf<ExoPlayerPlaybackEngine>()
    ControlledRadio().use { radio ->
        val server = radio.server()
        server.enqueue(probeResponse(instrumentation, mode))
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
                if (mode == "Soak") logPlaybackProbeResources("soak-before", 1, 0)
                onProbeMain { controller.play(RadioStation("probe", "Controlled radio", radio.url(server, "on-air"))) }
                if (mode == "Paused") {
                    withTimeout(20_000) { controller.state.first { it.phase == PlaybackPhase.Playing } }
                    onProbeMain { controller.pause() }
                }
                val wanted = if (mode == "Soak") PlaybackPhase.Playing else PlaybackPhase.valueOf(mode)
                withTimeout(25_000) { controller.state.first { it.phase == wanted } }
                val engine = onProbeMain { engines.single() }
                if (mode == "Soak") {
                    try {
                        scenario.moveToState(Lifecycle.State.CREATED)
                        runProbeShell(instrumentation, "input keyevent KEYCODE_SLEEP")
                        val power = app.getSystemService(PowerManager::class.java)
                        withTimeout(8_000) { while (power.isInteractive) delay(50) }
                        Log.i(PROBE_TAG, "READY mode=Soak phase=Playing screenInteractive=false")
                        runSoak(engine, radio, decoder)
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
                    Log.i(PROBE_TAG, "READY mode=$mode phase=${engine.state.value.phase}")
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

private fun probeResponse(instrumentation: Instrumentation, mode: String): MockResponse {
    val response = MockResponse.Builder().addHeader("Content-Type", "audio/mpeg")
    if (mode == "Connecting") return response.onResponseStart(SocketEffect.Stall).build()
    val sample = instrumentation.context.assets.open("radio-tone.mp3").use { it.readBytes() }
    val body = Buffer()
    repeat(if (mode == "Soak") 260 else 8) { body.write(sample) }
    response.body(body).throttleBody(4_096, 460, TimeUnit.MILLISECONDS)
    if (mode == "Buffering") response.bodyDelay(65, TimeUnit.SECONDS)
    return response.build()
}

private suspend fun runSoak(engine: ExoPlayerPlaybackEngine, radio: ControlledRadio, decoder: ProbeDecoder) = coroutineScope {
    val transitions = AtomicInteger()
    val collector = launch {
        engine.state.collect { if (it.phase != PlaybackPhase.Playing) transitions.incrementAndGet() }
    }
    try {
        val start = SystemClock.elapsedRealtime()
        val initialBuffers = decoder.renderedBuffers
        repeat(30) { interval ->
            delay((start + (interval + 1) * 60_000L - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            val seconds = (SystemClock.elapsedRealtime() - start) / 1_000
            val active = radio.started.size - radio.finished.size
            Log.i(PROBE_TAG, "SOAK seconds=$seconds phase=${engine.state.value.phase} active=$active buffers=${decoder.renderedBuffers} underruns=${decoder.underruns.get()}")
            if (interval in setOf(0, 14, 29)) logPlaybackProbeResources("soak-$seconds", 1, active)
            check(engine.state.value.phase == PlaybackPhase.Playing && active == 1) { "Stream interrupted during soak" }
        }
        val elapsed = SystemClock.elapsedRealtime() - start
        check(elapsed >= SOAK_MS)
        check(decoder.renderedBuffers > initialBuffers) { "Decoder output did not advance" }
        check(transitions.get() == 0) { "Observed ${transitions.get()} non-Playing snapshots" }
        Log.i(PROBE_TAG, "SOAK_COMPLETE milliseconds=$elapsed requests=${radio.started.size} buffers=${decoder.renderedBuffers} transitions=${transitions.get()}")
    } finally {
        collector.cancel()
    }
}

internal fun logPlaybackProbeResources(sample: String, owners: Int, activeCalls: Int) {
    val descriptors = File("/proc/self/fd").list()?.size ?: -1
    val threads = File("/proc/self/task").list()?.size ?: -1
    Log.i(PROBE_TAG, "RESOURCE sample=$sample owners=$owners calls=$activeCalls fd=$descriptors threads=$threads pssKb=${Debug.getPss()} nativeBytes=${Debug.getNativeHeapAllocatedSize()} cpuMs=${Process.getElapsedCpuTime()}")
}

private fun runProbeShell(instrumentation: Instrumentation, command: String) {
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
