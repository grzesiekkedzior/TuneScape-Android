package io.github.grzesiekkedzior.tunescape.playback

import android.app.Instrumentation
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ActivityScenario
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okio.Buffer

@OptIn(markerClass = [UnstableApi::class])
internal fun runHlsBackgroundProbe(instrumentation: Instrumentation) = runBlocking {
    val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
    val power = app.getSystemService(PowerManager::class.java)
    val audio = PlaybackOutputEvidence()
    val manifests = AtomicInteger()
    val segments = AtomicInteger()
    val tone = progressiveAsset("radio-tone.aac")
    ControlledRadio().use { radio ->
        val server = radio.server(true)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val data = if (request.url.encodedPath == "/live") {
                    val sequence = manifests.getAndIncrement()
                    buildString {
                        append("#EXTM3U\n#EXT-X-TARGETDURATION:3\n#EXT-X-MEDIA-SEQUENCE:$sequence\n")
                        repeat(4) { append("#EXTINF:3,\npart-${sequence + it}.aac\n") }
                    }.encodeToByteArray()
                } else tone.also { segments.incrementAndGet() }
                return MockResponse.Builder().body(Buffer().write(data)).build()
            }
        }
        var owners = 0
        onProgressiveMain {
            app.engineForTest = {
                owners++
                ExoPlayerPlaybackEngine(app, network = radio.client())
                    .also { it.addDiagnostics(audio, muted = true) }
            }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var controller: SessionPlaybackController
                scenario.onActivity { controller = SessionPlaybackController(it, it.lifecycle) }
                withTimeout(15_000) { controller.connection.first { it == SessionPlaybackController.Connection.Connected } }
                onProgressiveMain { controller.play(RadioStation("hls-background", "Controlled HLS", radio.url(server, "live"))) }
                withTimeout(20_000) {
                    controller.state.first { it.phase == PlaybackPhase.Playing }
                    while (audio.currentRendered < 20) delay(50)
                }
                scenario.moveToState(Lifecycle.State.CREATED)
                runProbeShell(instrumentation, "input keyevent KEYCODE_SLEEP")
                withTimeout(8_000) { while (power.isInteractive) delay(50) }
                val beforeManifest = manifests.get()
                val beforeSegment = segments.get()
                val beforeBuffers = audio.currentRendered
                withTimeout(18_000) {
                    while (manifests.get() - beforeManifest < 2 || segments.get() <= beforeSegment ||
                        audio.currentRendered - beforeBuffers < 50) delay(50)
                }
                check(!power.isInteractive && owners == 1)
                logPlaybackProbeResources("hls-screen-off", owners, radio.started.size - radio.finished.size)
                Log.i(HLS_AUDIT_TAG, "sample=hls-screen-off interactive=${power.isInteractive}" +
                    " refreshed=${manifests.get() - beforeManifest} segments=${segments.get() - beforeSegment}" +
                    " rendered=${audio.currentRendered - beforeBuffers}")
                runProbeShell(instrumentation, "input keyevent KEYCODE_WAKEUP")
                runProbeShell(instrumentation, "wm dismiss-keyguard")
                scenario.moveToState(Lifecycle.State.RESUMED)
                withTimeout(15_000) { controller.connection.first { it == SessionPlaybackController.Connection.Connected } }
                onProgressiveMain { controller.stop() }
                withTimeout(10_000) { controller.state.first { it.phase == PlaybackPhase.Idle } }
                onProgressiveMain { controller.close() }
            }
        } finally {
            runProbeShell(instrumentation, "input keyevent KEYCODE_WAKEUP")
            runProbeShell(instrumentation, "wm dismiss-keyguard")
            onProgressiveMain {
                app.stopService(Intent(app, PlaybackSessionService::class.java))
                app.engineForTest = null
            }
        }
    }
}
