package io.github.grzesiekkedzior.tunescape.playback

import android.os.SystemClock
import android.util.Log
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okhttp3.Dns

/** Finite controlled measurements, run separately from the ordinary fixture regression. */
internal fun runProgressiveStressProbe() = runBlocking {
    val assets = listOf("radio-tone.mp3", "vorbis.ogg", "opus.ogg", "native.flac", "flac.ogg")
    val tones = assets.associateWith(::progressiveAsset)
    val payloads = tones + ("chain" to (tones.getValue("vorbis.ogg") + tones.getValue("opus.ogg")))
    val dnsFailures = AtomicInteger()
    ControlledRadio().use { radio ->
        val server = radio.server(true)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath.substringAfterLast('/')
                if (path == "pending") return MockResponse.Builder().headersDelay(3, TimeUnit.SECONDS).build()
                if (path == "malformed") return chunked("<html>closed</html>".encodeToByteArray(), "audio/mpeg")
                val bytes = checkNotNull(payloads[path])
                return chunked(bytes, "application/octet-stream", throttle = true)
            }
        }
        val resolver = Dns {
            if (dnsFailures.getAndUpdate { maxOf(0, it - 1) } > 0) throw UnknownHostException("controlled DNS")
            listOf(radio.publicAddress)
        }
        var id = 0
        val startups = mutableListOf<Long>()
        val cancelTimes = mutableListOf<Long>()
        var startsConsumed = 0
        fun station(asset: String) = RadioStation("stress-${++id}", "Controlled stream", radio.url(server, asset))
        fun dnsWorkers() = Thread.getAllStackTraces().keys.count { it.name == "TuneScape stream DNS" }
        fun activeCalls() = radio.started.size + startsConsumed - radio.finished.size
        withProgressiveEngine(radio, dns = resolver) { engine, audio ->
            suspend fun play(asset: String) {
                val station = station(asset)
                val start = SystemClock.elapsedRealtime()
                onProgressiveMain { engine.play(station) }
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing && it.station?.id == station.id }
                startups += SystemClock.elapsedRealtime() - start
            }
            suspend fun stop() {
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
            }
            suspend fun quiesce() = withTimeout(8_000) {
                while (activeCalls() != 0) delay(25)
            }
            logPlaybackProbeResources("progressive-before", owners = 1, activeCalls = activeCalls())
            for (asset in assets) {
                play(asset)
                audio.awaitPosition()
                delay(3_000)
                val position = onProgressiveMain { checkNotNull(audio.player).currentPosition }
                check(position >= 2_500)
                logPlaybackProbeResources("progressive-active-$asset", owners = 1, activeCalls = activeCalls())
                stop()
                audio.report("sustained-$asset", startups.last(), position)
                quiesce()
            }
            play("chain")
            audio.awaitPosition()
            delay(6_000)
            val chainPosition = onProgressiveMain { audio.player?.currentPosition }
            Log.i(PROGRESSIVE_TEST_TAG, "chain first=vorbis second=opus phase=${engine.state.value.phase} " +
                "decoder=${audio.decoder} position_ms=$chainPosition requests=${activeCalls()}")
            stop()
            play(assets.last())
            repeat(30) { play(assets[it % assets.size]) }
            logPlaybackProbeResources("progressive-after-switches", owners = 1, activeCalls = activeCalls())
            stop()
            repeat(30) {
                play(assets[it % assets.size])
                stop()
            }
            play("opus.ogg")
            repeat(20) {
                onProgressiveMain(engine::pause)
                engine.awaitProgressive { it.phase == PlaybackPhase.Paused }
                quiesce()
                onProgressiveMain(engine::resume)
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
            }
            stop()
            quiesce()
            startsConsumed += radio.started.size
            radio.started.clear()
            radio.canceled.clear()
            repeat(20) {
                val pending = station("pending")
                onProgressiveMain { engine.play(pending) }
                val call = withContext(Dispatchers.IO) { radio.started.nextEvent() }
                startsConsumed++
                val start = SystemClock.elapsedRealtime()
                stop()
                val canceled = withContext(Dispatchers.IO) { radio.canceled.nextEvent() }
                check(canceled === call && canceled.isCanceled())
                cancelTimes += SystemClock.elapsedRealtime() - start
                quiesce()
            }
            repeat(3) {
                dnsFailures.set(2)
                play("vorbis.ogg")
                check(dnsFailures.get() == 0)
                stop()
            }
            repeat(5) {
                val invalid = station("malformed")
                onProgressiveMain { engine.play(invalid) }
                val error = engine.awaitProgressive {
                    it.phase == PlaybackPhase.Error && it.station?.id == invalid.id
                }
                check(error.failure?.kind == PlaybackFailure.Kind.UnsupportedMedia)
            }
            stop()
            quiesce()
            logPlaybackProbeResources("progressive-idle", owners = 1, activeCalls = activeCalls())
            Log.i(PROGRESSIVE_TEST_TAG,
                "stress switches=30 play_stop=30 pause_resume=20 prepare_cancel=20 dns_transient=6 malformed=5" +
                    " startup_min_ms=${startups.min()} startup_median_ms=${startups.sorted()[startups.size / 2]}" +
                    " startup_max_ms=${startups.max()} cancel_max_ms=${cancelTimes.max()} dns_workers=${dnsWorkers()}")
        }
        withTimeout(4_000) { while (dnsWorkers() != 0) delay(25) }
        logPlaybackProbeResources("progressive-released", owners = 0, activeCalls = activeCalls())
        Log.i(PROGRESSIVE_TEST_TAG, "stress released_dns_workers=${dnsWorkers()} calls=${activeCalls()}")
    }
    // Sample after MockWebServer has closed any pipes and accepted sockets owned by the harness.
    logPlaybackProbeResources("progressive-server-closed", owners = 0, activeCalls = 0)
}
