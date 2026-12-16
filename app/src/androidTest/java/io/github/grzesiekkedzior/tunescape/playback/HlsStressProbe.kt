package io.github.grzesiekkedzior.tunescape.playback

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okio.Buffer

@OptIn(markerClass = [UnstableApi::class])
internal fun runHlsStressProbe() = runBlocking {
    val progressive = progressiveAsset("radio-tone.aac")
    val manifest = "#EXTM3U\n#EXT-X-TARGETDURATION:3\n#EXTINF:3,\nsegment.aac\n#EXT-X-ENDLIST\n".encodeToByteArray()
    val manifests = AtomicInteger()
    val segments = AtomicInteger()
    val hlsStarts = mutableListOf<Long>()
    val progressiveStarts = mutableListOf<Long>()
    val cancels = mutableListOf<Long>()
    ControlledRadio().use { radio ->
        val server = radio.server(true)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val data = when (request.url.encodedPath) {
                    "/list" -> manifest.also { manifests.incrementAndGet() }
                    "/segment.aac" -> progressive.also { segments.incrementAndGet() }
                    else -> progressive
                }
                return MockResponse.Builder()
                    .apply { if (request.url.encodedPath == "/pending") headersDelay(3, TimeUnit.SECONDS) }
                    .body(Buffer().write(data)).build()
            }
        }
        var index = 0
        var filtered = 0
        fun station(path: String) = RadioStation("stress-${++index}", "Controlled stream", radio.url(server, path))
        fun activeCalls() = radio.started.size + filtered - radio.finished.size
        fun sample(label: String) {
            logPlaybackProbeResources(label, owners = 1, activeCalls = activeCalls())
            Log.i(HLS_AUDIT_TAG, "sample=$label manifests=${manifests.get()} segments=${segments.get()}" +
                " response_bytes=${radio.receivedBytes.get()} dns_workers=${dnsWorkerCount()}")
        }
        withProgressiveEngine(radio) { engine, audio ->
            val output = PlaybackOutputEvidence()
            onProgressiveMain { engine.addDiagnostics(output) }
            suspend fun play(path: String) {
                val station = station(path)
                val began = TimeSource.Monotonic.markNow()
                val advances = output.advancing.get()
                onProgressiveMain { engine.play(station) }
                engine.awaitProgressive { it.station?.id == station.id && it.phase == PlaybackPhase.Playing }
                withTimeout(5_000) {
                    while (output.advancing.get() <= advances || output.currentRendered == 0) delay(20)
                }
                val list = if (path == "list") hlsStarts else progressiveStarts
                list.add(began.elapsedNow().inWholeMilliseconds)
            }
            suspend fun stop() {
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
            }
            suspend fun drained() = withTimeout(8_000) {
                while (activeCalls() > 0) delay(25)
            }
            sample("hls-before")
            for (path in listOf("progressive", "list")) {
                play(path)
                val position = audio.awaitPosition()
                sample("hls-active-$path")
                stop()
                audio.report("stress-$path", if (path == "list") hlsStarts.last() else progressiveStarts.last(), position)
                drained()
            }
            play("progressive")
            repeat(30) {
                play(if (it % 2 == 0) "list" else "progressive")
                if ((it + 1) % 10 == 0) sample("hls-switches-${it + 1}")
            }
            stop()
            repeat(30) {
                play(if (it % 2 == 0) "list" else "progressive")
                stop()
                if ((it + 1) % 10 == 0) {
                    drained()
                    sample("hls-play-stop-${it + 1}")
                }
            }
            drained()
            filtered += radio.started.size
            radio.started.clear()
            radio.canceled.clear()
            repeat(20) { index ->
                val pending = station("pending")
                onProgressiveMain { engine.play(pending) }
                val call = withContext(Dispatchers.IO) { radio.started.nextEvent() }.also { filtered++ }
                val began = TimeSource.Monotonic.markNow()
                stop()
                val canceled = withContext(Dispatchers.IO) { radio.canceled.nextEvent() }
                check(canceled === call && canceled.isCanceled())
                cancels += began.elapsedNow().inWholeMilliseconds
                drained()
                if ((index + 1) % 10 == 0) sample("hls-cancels-${index + 1}")
            }
            sample("hls-idle")
        }
        withTimeout(5_000) { while (dnsWorkerCount() > 0) delay(25) }
        check(activeCalls() == 0)
        logPlaybackProbeResources("hls-released", owners = 0, activeCalls = activeCalls())
    }
    logPlaybackProbeResources("hls-server-closed", owners = 0, activeCalls = 0)
    Log.i(HLS_AUDIT_TAG, "switches=30 play_stop=30 preparation_cancel=20" +
        " hls_median_ms=${hlsStarts.sorted()[hlsStarts.size / 2]} progressive_median_ms=${progressiveStarts.sorted()[progressiveStarts.size / 2]}" +
        " max_cancel_ms=${cancels.max()} dns_workers=${dnsWorkerCount()}")
}

private fun dnsWorkerCount(): Int = Thread.getAllStackTraces().keys.count { it.name == "TuneScape stream DNS" }
