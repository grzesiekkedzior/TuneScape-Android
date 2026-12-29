package io.github.grzesiekkedzior.tunescape.playback

import android.security.NetworkSecurityPolicy
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.remote.CatalogSocketFixture
import io.github.grzesiekkedzior.tunescape.data.remote.COUNTRIES
import io.github.grzesiekkedzior.tunescape.data.remote.MIRROR_A
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.remote.enqueueJson
import io.github.grzesiekkedzior.tunescape.data.remote.recorded
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okhttp3.Dns
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

@OptIn(markerClass = [UnstableApi::class])
class SecurePlaybackAndroidTest {
    @Test
    fun rendersMp3AndIcyOverHttpOnNonstandardPort() = renders(tls = false, aac = false)
    @Test
    fun rendersMp3AndIcyOverHttpsOnNonstandardPort() = renders(tls = true, aac = false)
    @Test
    fun rendersAacOverHttp() = renders(tls = false, aac = true)
    @Test
    fun rendersAacOverHttps() = renders(tls = true, aac = true)

    @Test
    fun upgradesHttpToHttpsAndReachesAudioRenderer() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val http = radio.server()
            val tls = radio.server(tls = true)
            http.enqueue(redirect(radio.url(tls, "next", EDGE), 307))
            tls.enqueue(audioResponse(aac = false))
            withPlayback(radio) { engine, audio ->
                onMain { engine.play(station("a", radio.url(http, "first"))) }
                await(engine) { it.phase == PlaybackPhase.Playing && it.transport == StreamTransport.Https }
                val event = io { audio.playing.nextEvent() }
                assertNotNull(event.generation)
                assertEquals("/first", io { http.recorded() }.url.encodedPath)
                assertEquals(listOf(EDGE), io { tls.recorded() }.handshakeServerNames)
                onMain(engine::stop)
                await(engine) { it.phase == PlaybackPhase.Idle }
                Log.i(TAG, "http_to_https rendered=true")
            }
        }
    }

    @Test
    fun rejectsHttpsDowngradeWithoutContactingTheHttpTarget() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val http = radio.server()
            val tls = radio.server(tls = true)
            tls.enqueue(redirect(radio.url(http, "downgrade")))
            withPlayback(radio) { engine, _ ->
                onMain { engine.play(station("a", radio.url(tls, "source"))) }
                await(engine) { it.failure?.kind == Kind.RedirectPolicy && it.phase == PlaybackPhase.Error }
                assertEquals(1, tls.requestCount)
                assertEquals(0, http.requestCount)
            }
        }
    }

    @Test
    fun pauseClosesBodyAndResumeMakesANewGenerationAndRequest() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val http = radio.server()
            http.enqueue(audioResponse(aac = false, title = "Before pause", slow = true))
            http.enqueue(audioResponse(aac = false, title = "After resume", slow = true))
            withPlayback(radio) { engine, audio ->
                onMain { engine.play(station("a", radio.url(http, "same"))) }
                val first = io { radio.bodyReads.nextEvent() }
                await(engine) { it.phase == PlaybackPhase.Playing && it.metadata?.title == "Before pause" }
                val old = io { audio.playing.nextEvent() }.generation
                onMain(engine::pause)
                val paused = await(engine) { it.phase == PlaybackPhase.Paused }
                assertEquals("a", paused.station?.id)
                assertNull(paused.metadata)
                assertTrue(first.isCanceled())
                assertSame(first, io { radio.finished.nextEvent() })
                onMain(engine::resume)
                val resumed = io { radio.bodyReads.nextEvent() }
                assertNotSame(first, resumed)
                await(engine) { it.phase == PlaybackPhase.Playing && it.metadata?.title == "After resume" }
                assertNotEquals(old, io { audio.playing.nextEvent() }.generation)
                assertEquals(2, http.requestCount)
                onMain(engine::stop)
                await(engine) { it.phase == PlaybackPhase.Idle }
                assertTrue(resumed.isCanceled())
                assertSame(resumed, io { radio.finished.nextEvent() })
                Log.i(TAG, "pause_closed=true resume_new_generation=true stop_body_closed=true")
            }
        }
    }

    @Test
    fun stopDuringPreparationCancelsHeadersAndClearsSelection() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val http = radio.server()
            http.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            withPlayback(radio) { engine, _ ->
                onMain { engine.play(station("a", radio.url(http, "stall"))) }
                val active = io { radio.started.nextEvent() }
                io { http.recorded() }
                assertEquals(PlaybackPhase.Connecting, engine.state.value.phase)
                onMain(engine::stop)
                val idle = await(engine) { it.phase == PlaybackPhase.Idle }
                assertNull(idle.station)
                assertTrue(active.isCanceled())
                assertSame(active, io { radio.finished.nextEvent() })
                assertEquals(1, http.requestCount)
            }
        }
    }

    @Test
    fun stopDuringDnsInvalidatesThePendingAnswerBeforeDialing() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val listener = radio.server()
            val resolving = CountDownLatch(1)
            val releaseAnswer = CountDownLatch(1)
            val dns = Dns {
                resolving.countDown()
                try {
                    releaseAnswer.await(5, TimeUnit.SECONDS)
                } catch (_: InterruptedException) {
                    // A platform lookup may complete as the operation is being canceled.
                }
                listOf(radio.publicAddress)
            }
            try {
                withPlayback(radio, dns = dns) { engine, _ ->
                    onMain { engine.play(station("a", radio.url(listener, "dns"))) }
                    assertTrue(io { resolving.await(4, TimeUnit.SECONDS) })
                    val call = io { radio.started.nextEvent() }
                    onMain(engine::stop)
                    await(engine) { it.phase == PlaybackPhase.Idle }
                    assertTrue(call.isCanceled())
                    assertSame(call, io { radio.finished.nextEvent() })
                    assertTrue(radio.dialed.isEmpty())
                    assertEquals(0, listener.requestCount)
                }
            } finally {
                releaseAnswer.countDown()
            }
        }
    }

    @Test
    fun stopClosesTheSocketDuringTlsNegotiation() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val listener = radio.silentTlsListener()
            withPlayback(radio) { engine, _ ->
                onMain { engine.play(station("a", "https://$RADIO:${listener.localPort}/stalled-tls")) }
                val call = io { radio.started.nextEvent() }
                io { listener.accept() }.use { connection ->
                    connection.soTimeout = 5_000
                    assertTrue(io { connection.getInputStream().read() } >= 0)
                    onMain(engine::stop)
                    await(engine) { it.phase == PlaybackPhase.Idle }
                    assertTrue(call.isCanceled())
                    assertSame(call, io { radio.finished.nextEvent() })
                    val receivedAfterStop = io { connection.getInputStream().readBytes() }
                    assertTrue(receivedAfterStop.size < 65_536)
                }
            }
        }
    }

    @Test
    fun realMedia3SwitchAToBToAKeepsOnlyNewMetadataAndRenderEvents() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val http = radio.server()
            val tls = radio.server(tls = true)
            http.enqueue(audioResponse(aac = false, title = "A original", slow = true))
            tls.enqueue(audioResponse(aac = false, title = "B", slow = true))
            http.enqueue(audioResponse(aac = false, title = "A latest", slow = true))
            val a = station("a", radio.url(http, "a"))
            val b = station("b", radio.url(tls, "b"))
            withPlayback(radio) { engine, audio ->
                onMain { engine.play(a) }
                await(engine) { it.metadata?.title == "A original" && it.phase == PlaybackPhase.Playing }
                val oldA = io { audio.playing.nextEvent() }
                val oldCall = io { radio.bodyReads.nextEvent() }
                onMain { engine.play(b) }
                await(engine) { it.metadata?.title == "B" && it.phase == PlaybackPhase.Playing }
                val playedB = io { audio.playing.nextEvent() }
                val callB = io { radio.bodyReads.nextEvent() }
                onMain { engine.play(a) }
                await(engine) { it.metadata?.title == "A latest" && it.phase == PlaybackPhase.Playing }
                val newA = io { audio.playing.nextEvent() }
                assertEquals(3, setOf(oldA.generation, playedB.generation, newA.generation).size)
                assertNotNull(newA.generation)
                assertTrue(oldCall.isCanceled())
                assertTrue(callB.isCanceled())
                assertEquals("a", engine.state.value.station?.id)
                assertEquals(StreamTransport.Http, engine.state.value.transport)
                assertNull(engine.state.value.failure)
            }
        }
    }

    @Test
    fun reportsUnsupportedMediaWithoutRetry() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val http = radio.server()
            http.enqueue(MockResponse.Builder().addHeader("Content-Type", "audio/mpeg").body("Not a stream.").build())
            withPlayback(radio) { engine, _ ->
                onMain { engine.play(station("a", radio.url(http, "invalid"))) }
                await(engine) { it.phase == PlaybackPhase.Error && it.failure?.kind == Kind.UnsupportedMedia }
                assertEquals(1, http.requestCount)
            }
        }
    }

    @Test
    fun boundedConnectionFailureFromAControlledUnreachablePort() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val port = radio.unreachablePort()
            withPlayback(radio) { engine, _ ->
                val started = TimeSource.Monotonic.markNow()
                onMain { engine.play(station("a", "http://$RADIO:$port/refused")) }
                await(engine) { it.failure?.kind == Kind.ConnectionFailure }
                assertTrue(started.elapsedNow().inWholeMilliseconds < 5_000)
                onMain(engine::stop)
                await(engine) { it.phase == PlaybackPhase.Idle }
                assertEquals(listOf(port), radio.dialed.map { it.port })
            }
        }
    }

    @Test
    fun rejectsTlsHostnameAndUnknownAuthoritySeparately() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val wrongName = radio.server(tls = true, names = listOf(EDGE))
            val untrusted = radio.server(tls = true)
            withPlayback(radio) { engine, _ ->
                onMain { engine.play(station("a", radio.url(wrongName, "name"))) }
                await(engine) { it.phase == PlaybackPhase.Error && it.failure?.kind == Kind.TlsHostname }
                assertEquals(0, wrongName.requestCount)
            }
            withPlayback(radio, trustFixture = false) { engine, _ ->
                onMain { engine.play(station("a", radio.url(untrusted, "trust"))) }
                await(engine) { it.phase == PlaybackPhase.Error && it.failure?.kind == Kind.TlsTrust }
                assertEquals(0, untrusted.requestCount)
            }
        }
    }

    @Test
    fun actualPreparationDeadlineAndReadInactivityCancelTheirOperation() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val http = radio.server()
            http.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            withPlayback(radio, StreamNetworkPolicy(preparationMillis = 900)) { engine, _ ->
                val started = TimeSource.Monotonic.markNow()
                onMain { engine.play(station("a", radio.url(http, "initial"))) }
                val call = io { radio.started.nextEvent() }
                await(engine) { it.failure?.kind == Kind.PreparationTimeout }
                assertTrue(call.isCanceled())
                val elapsed = started.elapsedNow().inWholeMilliseconds
                assertTrue(elapsed in 850..3_000)
                Log.i(TAG, "preparation_watchdog_ms=$elapsed")
            }
            http.enqueue(audioResponse(aac = false, slow = true, gapMillis = 900, initialBytes = 16_384))
            withPlayback(radio, StreamNetworkPolicy(readMillis = 350)) { engine, _ ->
                onMain { engine.play(station("a", radio.url(http, "paused-body"))) }
                await(engine) { it.failure?.kind == Kind.ReadInactivity }
            }
        }
    }

    @Test
    fun releaseClosesTheStreamAndRejectsFuturePlay() = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val tls = radio.server(tls = true)
            tls.enqueue(audioResponse(aac = false, slow = true))
            val station = station("a", radio.url(tls, "release"))
            withPlayback(radio) { engine, audio ->
                onMain { engine.play(station) }
                await(engine) { it.phase == PlaybackPhase.Playing }
                assertNotNull(io { audio.playing.nextEvent() }.generation)
                assertTrue(awaitPlaybackPosition(audio) >= 120)
                val active = io { radio.bodyReads.nextEvent() }
                onMain(engine::release)
                await(engine) { it.failure?.kind == Kind.Released }
                assertTrue(active.isCanceled())
                assertSame(active, io { radio.finished.nextEvent() })
                onMain { engine.play(station) }
                onMain {}
                assertEquals(Kind.Released, engine.state.value.failure?.kind)
                assertEquals(1, tls.requestCount)
            }
        }
    }

    @Test
    fun actualPlatformCleartextKeepsTheProductionCatalogHttpsOnlyAfterPlaybackRelease() = runBlocking<Unit> {
        val security = NetworkSecurityPolicy.getInstance()
        assertTrue(security.isCleartextTrafficPermitted(RADIO))
        assertFalse(security.isCleartextTrafficPermitted(MIRROR_A))
        CatalogSocketFixture().use { catalog ->
            val mirror = catalog.server(MIRROR_A)
            val client = catalog.api(MIRROR_A)
            ControlledRadio().use { radio ->
                val http = radio.server()
                http.enqueue(audioResponse(aac = false, slow = true))
                withPlayback(radio) { engine, _ ->
                    onMain { engine.play(station("a", radio.url(http, "audio"))) }
                    await(engine) { it.phase == PlaybackPhase.Playing }
                    onMain(engine::release)
                    await(engine) { it.failure?.kind == Kind.Released }
                    mirror.enqueue(redirect(radio.url(http, "catalog-bypass")))
                    try {
                        client.get(COUNTRIES, maxResponseBytes = 20)
                        error("Catalog accepted an unauthorized redirect.")
                    } catch (failure: RadioBrowserNetworkException) {
                        assertEquals(302, failure.statusCode)
                    }
                    assertTrue(io { mirror.recorded() }.url.isHttps)
                    assertEquals(1, http.requestCount)
                    mirror.enqueueJson()
                    assertEquals("[]", client.get(COUNTRIES, maxResponseBytes = 20).decodeToString())
                    assertTrue(io { mirror.recorded() }.url.isHttps)
                }
            }
        }
    }

    private fun renders(tls: Boolean, aac: Boolean) = runBlocking<Unit> {
        ControlledRadio().use { radio ->
            val server = radio.server(tls)
            server.enqueue(audioResponse(aac, if (aac) null else "Controlled radio – Ż"))
            withPlayback(radio) { engine, audio ->
                val started = TimeSource.Monotonic.markNow()
                onMain { engine.play(station("a", radio.url(server, "audio"))) }
                val expectedTransport = if (tls) StreamTransport.Https else StreamTransport.Http
                val snapshot = await(engine) { it.phase == PlaybackPhase.Playing && it.transport == expectedTransport }
                assertEquals("Controlled selection", snapshot.station?.name)
                val event = io { audio.playing.nextEvent() }
                assertNotNull(event.generation)
                val decoder = io { audio.decoders.nextEvent() }
                assertTrue(decoder.contains(if (aac) "aac" else "mp3", ignoreCase = true))
                val request = io { server.recorded() }
                assertEquals(server.port, request.url.port)
                assertNotEquals(if (tls) 443 else 80, server.port)
                assertEquals(if (tls) listOf(RADIO) else emptyList<String>(), request.handshakeServerNames.orEmpty())
                assertEquals("1", request.headers["Icy-MetaData"])
                assertTrue(request.headers["User-Agent"].orEmpty().startsWith("TuneScape/"))
                if (!aac) await(engine) { it.metadata?.title == "Controlled radio – Ż" }
                val milliseconds = started.elapsedNow().inWholeMilliseconds
                val position = awaitPlaybackPosition(audio)
                onMain(engine::stop)
                await(engine) { it.phase == PlaybackPhase.Idle }
                val rendered = io { audio.decodedOutput.nextEvent() }
                assertTrue(rendered > 0)
                Log.i(TAG, "scheme=${if (tls) "https" else "http"} port=nonstandard decoder=$decoder " +
                    "startup_ms=$milliseconds position_ms=$position output_buffers=$rendered icy=${!aac}")
            }
        }
    }

    private fun station(id: String, raw: String) = RadioStation(id, "Controlled selection", raw)

    private fun audioResponse(
        aac: Boolean,
        title: String? = null,
        slow: Boolean = false,
        gapMillis: Long = 150,
        initialBytes: Long = 4_096,
    ): MockResponse {
        val name = if (aac) "radio-tone.aac" else "radio-tone.mp3"
        val audio = InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { it.readBytes() }
        val response = MockResponse.Builder()
            .addHeader("Content-Type", "application/octet-stream")
        if (title == null) response.body(Buffer().write(audio)) else {
            val interval = 2_048
            val data = "StreamTitle='$title';".encodeToByteArray()
            val units = (data.size + 15) / 16
            val body = Buffer()
            var index = 0
            while (index + interval <= audio.size) {
                body.write(audio, index, interval)
                if (index == 0) body.writeByte(units).write(data.copyOf(units * 16))
                else body.writeByte(0)
                index += interval
            }
            body.write(audio, index, audio.size - index)
            response.addHeader("icy-name", "Untrusted station identity")
                .addHeader("icy-metaint", interval.toString()).body(body)
        }
        if (slow) response.throttleBody(initialBytes, gapMillis, TimeUnit.MILLISECONDS)
        return response.build()
    }

    private suspend fun withPlayback(
        radio: ControlledRadio,
        policy: StreamNetworkPolicy = StreamNetworkPolicy(),
        trustFixture: Boolean = true,
        dns: Dns = Dns { listOf(radio.publicAddress) },
        test: suspend (ExoPlayerPlaybackEngine, AudioEvents) -> Unit,
    ) {
        ActivityScenario.launch(MainActivity::class.java).use {
            val events = AudioEvents()
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val engine = onMain {
                ExoPlayerPlaybackEngine(context, policy, radio.client(policy, dns, trustFixture)).apply {
                    addDiagnostics(events, muted = true)
                }
            }
            try {
                test(engine, events)
            } finally {
                onMain(engine::release)
                await(engine) { it.failure?.kind == Kind.Released }
            }
        }
    }

    private suspend fun await(engine: ExoPlayerPlaybackEngine, test: (PlaybackState) -> Boolean): PlaybackState =
        withTimeout(15_000) { engine.state.first(test) }

    private suspend fun awaitPlaybackPosition(audio: AudioEvents): Long = withTimeout(3_000) {
        var current = 0L
        while (current < 120) {
            current = onMain { audio.observedPlayer?.currentPosition ?: 0L }
            if (current < 120) delay(15)
        }
        current
    }

    private suspend fun <T> onMain(block: () -> T): T = withContext(Dispatchers.Main) { block() }
    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private class AudioEvents : AnalyticsListener {
        val decoders = LinkedBlockingQueue<String>()
        val playing = LinkedBlockingQueue<PlayEvent>()
        val decodedOutput = LinkedBlockingQueue<Int>()
        var observedPlayer: Player? = null

        override fun onEvents(player: Player, events: AnalyticsListener.Events) {
            observedPlayer = player
        }

        override fun onAudioPositionAdvancing(time: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
            val item = if (time.windowIndex in 0 until time.timeline.windowCount) {
                time.timeline.getWindow(time.windowIndex, Timeline.Window()).mediaItem
            } else null
            playing.add(PlayEvent(item?.mediaId))
        }

        override fun onAudioDecoderInitialized(time: AnalyticsListener.EventTime, name: String, initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) { decoders.add(name) }

        override fun onAudioDisabled(time: AnalyticsListener.EventTime, counters: DecoderCounters) {
            counters.ensureUpdated()
            decodedOutput.add(counters.renderedOutputBufferCount)
        }
    }

    private data class PlayEvent(val generation: String?)
    private companion object { const val TAG = "TuneScapePlaybackTest" }
}
