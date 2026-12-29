package io.github.grzesiekkedzior.tunescape.playback

import android.app.Instrumentation
import android.app.NotificationManager
import android.content.Intent
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.test.core.app.ActivityScenario
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okio.Buffer

private const val STRESS_TAG = "TuneScapePlaybackStress"

/** Repeated commands through the real private session with no public network or test dependencies added. */
@OptIn(markerClass = [UnstableApi::class])
internal fun runPlaybackStressProbe(instrumentation: Instrumentation) = runBlocking {
    val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
    val notifications = app.getSystemService(NotificationManager::class.java)
    val engines = mutableListOf<ExoPlayerPlaybackEngine>()
    val audioAdvances = AtomicInteger()
    val tone = instrumentation.context.assets.open("radio-tone.mp3").use { it.readBytes() }
    val audio = MockResponse.Builder()
        .addHeader("Content-Type", "audio/mpeg")
        .body(Buffer().apply { repeat(3) { write(tone) } })
        .throttleBody(8_192, 120, TimeUnit.MILLISECONDS)
        .build()
    val pending = MockResponse.Builder()
        .headersDelay(4, TimeUnit.SECONDS)
        .build()
    val unavailable = MockResponse.Builder().code(503).addHeader("Retry-After", "4").build()
    val recoveries = AtomicInteger()

    ControlledRadio().use { radio ->
        val server = radio.server()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/pending" -> pending
                "/unavailable" -> unavailable
                "/recover" -> if (recoveries.incrementAndGet() == 1) {
                    MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()
                } else audio
                "/exhaust" -> MockResponse(code = 502)
                else -> audio
            }
        }
        fun station(id: String) = RadioStation(id, "Controlled $id", radio.url(server, id))
        fun sample(label: String) = logPlaybackProbeResources(
            label, engines.count { it.state.value.failure?.kind != PlaybackFailure.Kind.Released },
            radio.started.size - radio.finished.size,
        )
        try {
            onStressMain {
                app.engineForTest = {
                    val policy = StreamNetworkPolicy()
                    ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also {
                        engines.add(it)
                        it.addDiagnostics(object : AnalyticsListener {
                            override fun onAudioPositionAdvancing(
                                eventTime: AnalyticsListener.EventTime,
                                playoutStartSystemTimeMs: Long,
                            ) {
                                audioAdvances.incrementAndGet()
                            }
                        }, muted = true)
                    }
                }
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                sample("idle")
                val controller = onStressMain { SessionPlaybackController(app) }
                try {
                    withTimeout(12_000) {
                        controller.connection.first { it == SessionPlaybackController.Connection.Connected }
                    }
                    suspend fun expect(phase: PlaybackPhase, id: String? = null) {
                        withTimeout(12_000) {
                            controller.state.first { it.phase == phase && it.station?.id == id }
                        }
                        check(onStressMain { engines.size } == 1) { "Unexpected playback owner count" }
                    }
                    suspend fun select(id: String) = onStressMain { controller.play(station(id)) }
                    suspend fun waitCalls(active: Int) = withTimeout(8_000) {
                        while (radio.started.size - radio.finished.size != active) delay(20)
                    }
                    suspend fun stop() {
                        check(withContext(Dispatchers.Main) {
                            withTimeout(8_000) {
                                suspendCancellableCoroutine { result ->
                                    controller.stopSelection { result.resume(it) }
                                }
                            }
                        }) { "Private Stop was rejected" }
                        expect(PlaybackPhase.Idle)
                        waitCalls(0)
                        withTimeout(8_000) {
                            while (notifications.activeNotifications.isNotEmpty()) delay(30)
                        }
                    }

                    repeat(50) { cycle ->
                        select("play-stop")
                        expect(PlaybackPhase.Playing, "play-stop")
                        waitCalls(1)
                        if (cycle == 0) sample("playing")
                        stop()
                        if ((cycle + 1) % 10 == 0) sample("stop-${cycle + 1}")
                    }
                    Log.i(STRESS_TAG, "PASS batch=play-stop completed=50")

                    select("first")
                    expect(PlaybackPhase.Playing, "first")
                    repeat(50) { cycle ->
                        val next = if (cycle % 2 == 0) "second" else "first"
                        select(next)
                        expect(PlaybackPhase.Playing, next)
                        waitCalls(1)
                        if ((cycle + 1) % 10 == 0) sample("switch-${cycle + 1}")
                    }
                    stop()
                    Log.i(STRESS_TAG, "PASS batch=switch completed=50")

                    select("pause-resume")
                    expect(PlaybackPhase.Playing, "pause-resume")
                    repeat(30) { cycle ->
                        onStressMain { controller.pause() }
                        expect(PlaybackPhase.Paused, "pause-resume")
                        waitCalls(0)
                        if (cycle == 0) sample("paused")
                        onStressMain { controller.resume() }
                        expect(PlaybackPhase.Playing, "pause-resume")
                        waitCalls(1)
                        if ((cycle + 1) % 10 == 0) sample("resume-${cycle + 1}")
                    }
                    scenario.recreate()
                    expect(PlaybackPhase.Playing, "pause-resume")
                    waitCalls(1)
                    sample("recreated")
                    stop()
                    Log.i(STRESS_TAG, "PASS batch=pause-resume completed=30")

                    repeat(20) { cycle ->
                        onStressMain {
                            controller.play(station("retired-first"))
                            controller.play(station("retired-second"))
                            controller.play(station("winner"))
                        }
                        expect(PlaybackPhase.Playing, "winner")
                        waitCalls(1)
                        stop()
                        if ((cycle + 1) % 5 == 0) sample("rapid-${cycle + 1}")
                    }
                    Log.i(STRESS_TAG, "PASS batch=rapid-replacement completed=20")

                    repeat(20) { cycle ->
                        val started = radio.started.size
                        select("pending")
                        expect(PlaybackPhase.Connecting, "pending")
                        withTimeout(8_000) {
                            while (radio.started.size == started) delay(20)
                        }
                        if (cycle == 0) sample("connecting")
                        stop()
                        if ((cycle + 1) % 5 == 0) sample("cancel-${cycle + 1}")
                    }
                    Log.i(STRESS_TAG, "PASS batch=stop-during-connection completed=20")

                    val started = radio.started.size
                    select("unavailable")
                    withTimeout(8_000) {
                        controller.state.first { it.failure?.httpStatus == 503 && it.playRequested }
                    }
                    stop()
                    // This observation window crosses the fixture's Retry-After deadline.
                    delay(4_200)
                    check(radio.started.size == started + 1) { "Stop allowed a scheduled retry" }
                    expect(PlaybackPhase.Idle)
                    check(audioAdvances.get() >= 150) { "Insufficient decoded audio progress" }
                    Log.i(STRESS_TAG, "PASS batch=stop-during-reconnect completed=1 audioAdvances=${audioAdvances.get()}")

                    select("recover")
                    expect(PlaybackPhase.Playing, "recover")
                    check(recoveries.get() == 2) { "The connection did not recover within one retry" }
                    waitCalls(1)
                    stop()
                    Log.i(STRESS_TAG, "PASS batch=recover-after-reset completed=1")

                    val beforeExhaustion = radio.started.size
                    select("exhaust")
                    withTimeout(15_000) {
                        controller.state.first { it.phase == PlaybackPhase.Error &&
                            it.failure?.kind == PlaybackFailure.Kind.RetryExhausted }
                    }
                    waitCalls(0)
                    check(radio.started.size - beforeExhaustion == 4) { "Unexpected total retry attempts" }
                    stop()
                    Log.i(STRESS_TAG, "PASS batch=exhaust-reconnect-budget completed=1")
                } finally {
                    onStressMain { controller.close() }
                }
                withTimeout(12_000) {
                    engines.single().state.first { it.failure?.kind == PlaybackFailure.Kind.Released }
                }
                sample("final-idle")
            }
        } finally {
            onStressMain {
                app.stopService(Intent(app, PlaybackSessionService::class.java))
                app.engineForTest = null
            }
        }
    }
    // Both endpoints are in this process. Compare the same process after closing the fixture server.
    logPlaybackProbeResources("fixture-closed", 0, 0)
}

private suspend fun <T> onStressMain(action: () -> T): T = withContext(Dispatchers.Main) { action() }
