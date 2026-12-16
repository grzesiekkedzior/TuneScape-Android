package io.github.grzesiekkedzior.tunescape.playback

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.C
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(markerClass = [UnstableApi::class])
class ProgressiveFormatsAndroidTest {
    @Test fun vorbisRendersOverChunkedHttp() = renders("vorbis.ogg", DecoderCodec.Vorbis, false)
    @Test fun vorbisRendersOverChunkedHttps() = renders("vorbis.ogg", DecoderCodec.Vorbis, true)
    @Test fun opusRendersOverChunkedHttp() = renders("opus.ogg", DecoderCodec.Opus, false)
    @Test fun opusRendersOverChunkedHttps() = renders("opus.ogg", DecoderCodec.Opus, true)
    @Test fun flacRendersOverChunkedHttp() = renders("native.flac", DecoderCodec.Flac, false)
    @Test fun flacRendersOverChunkedHttps() = renders("native.flac", DecoderCodec.Flac, true)
    @Test fun oggFlacRendersOverChunkedHttps() = renders("flac.ogg", DecoderCodec.Flac, true)
    @Test fun heAacV1RendersWithImplicitSbr() = renders("he-v1.aac", DecoderCodec.Aac, true)
    @Test fun heAacV2RendersWithImplicitSbrAndPs() = renders("he-v2.aac", DecoderCodec.Aac, true)

    @Test fun leadingAdtsSkipsLegacyMp3SearchOnTheSameHeAacPayload() {
        val bytes = progressiveAsset("he-v2.aac")
        var delivered = 0
        fun input() = DefaultExtractorInput({ target, offset, length ->
            val position = delivered % bytes.size
            val read = minOf(length, bytes.size - position)
            bytes.copyInto(target, offset, position, position + read)
            delivered += read
            read
        }, 0, C.LENGTH_UNSET.toLong())
        val legacy = Mp3Extractor(Mp3Extractor.FLAG_DISABLE_ID3_METADATA or Mp3Extractor.FLAG_DISABLE_ARTWORK_METADATA)
        assertTrue(!legacy.sniff(input()))
        val legacyBytes = delivered
        delivered = 0
        val guardedInput = input()
        val selected = ProgressiveStreamExtractors.createExtractors().first {
            val matched = it.sniff(guardedInput)
            guardedInput.resetPeekPosition()
            matched
        }
        assertEquals("AdtsExtractor", selected.underlyingImplementation.javaClass.simpleName)
        assertTrue(legacyBytes >= 128 * 1024)
        assertTrue(delivered < 4096)
        Log.i(PROGRESSIVE_TEST_TAG, "case=he-v2-sniff legacy_bytes=$legacyBytes current_bytes=$delivered")
    }

    @Test fun contentRecognizesHlsWithoutFollowingIt() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            server.enqueue(MockResponse.Builder().addHeader("Content-Type", "audio/aacp")
                .body("#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXT-X-KEY:METHOD=AES-128,URI=\"key\"\n" +
                    "#EXTINF:5,\nsecret-segment.aac\n").build())
            withProgressiveEngine(radio) { engine, _ ->
                onProgressiveMain { engine.play(station("hls", radio.url(server, "extensionless"))) }
                val result = engine.awaitProgressive { it.phase == PlaybackPhase.Error }
                assertEquals(Kind.EncryptedStream, result.failure?.kind)
                assertEquals(1, server.requestCount)
            }
        }
    }

    @Test fun malformedAndTruncatedHeadersAreTerminal() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server()
            val samples = listOf(
                "native" to "fLaC".encodeToByteArray(),
                "ogg" to progressiveAsset("vorbis.ogg").copyOf(80),
                "unknown-ogg-codec" to progressiveAsset("vorbis.ogg").apply {
                    // Keep the Ogg framing and replace just the codec identifier in the first packet.
                    "Unknown".encodeToByteArray().copyInto(this, 28)
                },
                "html" to "<html>station unavailable</html>".encodeToByteArray(),
            )
            withProgressiveEngine(radio) { engine, _ ->
                for ((index, sample) in samples.withIndex()) {
                    val (label, bytes) = sample
                    server.enqueue(chunked(bytes, "audio/mpeg"))
                    onProgressiveMain { engine.play(station(label, radio.url(server, label))) }
                    val result = engine.awaitProgressive { it.station?.id == label && it.phase == PlaybackPhase.Error }
                    val expected = if (label in setOf("html", "unknown-ogg-codec")) Kind.UnsupportedMedia else Kind.InvalidMedia
                    assertEquals(expected, result.failure?.kind)
                    assertEquals(index + 1, server.requestCount)
                }
            }
        }
    }

    @Test fun slowAdtsWithId3AndZeroIcyIntervalReachesAudioBeforePreparationDeadline() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            val id3 = byteArrayOf(73, 68, 51, 4, 0, 0, 0, 0, 0, 0)
            val bytes = id3 + progressiveAsset("radio-tone.aac")
            server.enqueue(MockResponse.Builder().addHeader("Content-Type", "audio/aacp")
                .addHeader("icy-metaint", "0").chunkedBody(Buffer().write(bytes), 37)
                .throttleBody(1_200, 125, TimeUnit.MILLISECONDS).build())
            withProgressiveEngine(radio, StreamNetworkPolicy(preparationMillis = 6_000)) { engine, audio ->
                val time = TimeSource.Monotonic.markNow()
                onProgressiveMain { engine.play(station("slow-adts", radio.url(server, "no-extension"))) }
                val playing = engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                assertEquals(DecoderCodec.Aac, playing.streamInfo?.decoderCodec)
                val startupMs = time.elapsedNow().inWholeMilliseconds
                val position = audio.awaitPosition()
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                audio.report("slow-adts-zero-icy", startupMs, position)
                assertEquals(1, server.requestCount)
            }
        }
    }

    @Test fun newFormatsReconnectAndRetireWhenPausedResumedOrSwitched() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build())
            repeat(2) { server.enqueue(chunked(progressiveAsset("opus.ogg"), "audio/mpeg", throttle = true)) }
            server.enqueue(chunked(progressiveAsset("native.flac"), "audio/aacp", throttle = true))
            withProgressiveEngine(radio) { engine, audio ->
                val opus = station("opus", radio.url(server, "opus"))
                onProgressiveMain { engine.play(opus) }
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                audio.awaitPosition()
                onProgressiveMain(engine::pause)
                engine.awaitProgressive { it.phase == PlaybackPhase.Paused }
                onProgressiveMain(engine::resume)
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                audio.awaitPosition()
                onProgressiveMain { engine.play(station("flac", radio.url(server, "flac"))) }
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing && it.station?.id == "flac" }
                val position = audio.awaitPosition()
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                audio.report("reconnection-pause-resume-switch", 0, position)
                withContext(Dispatchers.IO) { repeat(4) { radio.finished.nextEvent() } }
                assertEquals(4, server.requestCount)
            }
        }
    }

    @Test fun icyIntervalVariantsKeepAudioAndBoundMetadata() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            val aac = progressiveAsset("radio-tone.aac")
            val variants = listOf(
                IcyVariant("absent", null, aac),
                IcyVariant("negative", "-1", aac),
                IcyVariant("malformed", "bad", aac),
                IcyVariant("empty", "2048", interleaveIcy(aac, byteArrayOf())),
                IcyVariant("oversized-title", "2048",
                    interleaveIcy(aac, ("StreamTitle='" + "a".repeat(4_000) + "';").encodeToByteArray()),
                    "a".repeat(256)),
                IcyVariant("malformed-title", "2048",
                    interleaveIcy(aac, "StreamTitle without delimiters".encodeToByteArray())),
            )
            withProgressiveEngine(radio) { engine, audio ->
                for (variant in variants) {
                    server.enqueue(MockResponse.Builder().addHeader("Content-Type", "audio/aacp")
                        .apply { variant.interval?.let { addHeader("icy-metaint", it) } }
                        .chunkedBody(Buffer().write(variant.bytes), 71).build())
                    val time = TimeSource.Monotonic.markNow()
                    onProgressiveMain { engine.play(station(variant.name, radio.url(server, variant.name))) }
                    engine.awaitProgressive { it.station?.id == variant.name && it.phase == PlaybackPhase.Playing }
                    if (variant.title != null) engine.awaitProgressive { it.metadata?.title == variant.title }
                    val position = audio.awaitPosition()
                    assertEquals(variant.title, engine.state.value.metadata?.title)
                    onProgressiveMain(engine::stop)
                    engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                    audio.report("icy-${variant.name}", time.elapsedNow().inWholeMilliseconds, position)
                }
                assertEquals(variants.size, server.requestCount)
            }
        }
    }

    private data class IcyVariant(val name: String, val interval: String?, val bytes: ByteArray, val title: String? = null)

    private fun interleaveIcy(bytes: ByteArray, metadata: ByteArray): ByteArray = Buffer().apply {
        val interval = 2048
        val units = (metadata.size + 15) / 16
        var index = 0
        while (index + interval <= bytes.size) {
            write(bytes, index, interval)
            if (index == 0) writeByte(units).write(metadata.copyOf(units * 16)) else writeByte(0)
            index += interval
        }
        write(bytes, index, bytes.size - index)
    }.readByteArray()

    private fun renders(asset: String, codec: DecoderCodec, tls: Boolean) = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(tls)
            val bytes = progressiveAsset(asset)
            // STREAMINFO advertises an unknown sample count without changing the PCM frames.
            if (asset == "native.flac") {
                bytes[21] = (bytes[21].toInt() and 0xf0).toByte()
                bytes.fill(0, 22, 26)
            }
            val response = if (asset.startsWith("he-")) {
                MockResponse.Builder().addHeader("Content-Type", "audio/aacp").addHeader("icy-metaint", "0")
                    .chunkedBody(Buffer().write(bytes), 37).throttleBody(800, 120, TimeUnit.MILLISECONDS).build()
            } else chunked(bytes, "text/plain", throttle = true)
            server.enqueue(response)
            withProgressiveEngine(radio) { engine, audio ->
                val time = TimeSource.Monotonic.markNow()
                onProgressiveMain { engine.play(station("a", radio.url(server, "mislabeled"))) }
                val playing = engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                val startupMs = time.elapsedNow().inWholeMilliseconds
                assertEquals(codec, playing.streamInfo?.decoderCodec)
                assertEquals(if (tls) StreamTransport.Https else StreamTransport.Http, playing.transport)
                val position = audio.awaitPosition()
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                audio.report("$asset-${if (tls) "https" else "http"}", startupMs, position)
                withContext(Dispatchers.IO) { radio.finished.nextEvent() }
                assertEquals(1, server.requestCount)
            }
        }
    }

    private fun station(id: String, address: String) = RadioStation(id, "Controlled selection", address, codec = "WMA")
}

internal fun progressiveAsset(name: String): ByteArray =
    InstrumentationRegistry.getInstrumentation().context.assets
        .open(if (name.startsWith("radio-tone")) name else "progressive/$name").use { it.readBytes() }

internal fun chunked(bytes: ByteArray, mime: String, throttle: Boolean = false): MockResponse =
    MockResponse.Builder()
        .addHeader("Content-Type", mime)
        .chunkedBody(Buffer().write(bytes), 113)
        .apply { if (throttle) throttleBody(2_048, 20, TimeUnit.MILLISECONDS) }
        .build()

internal suspend fun <T> onProgressiveMain(block: () -> T): T = withContext(Dispatchers.Main) { block() }

internal suspend fun ExoPlayerPlaybackEngine.awaitProgressive(accept: (PlaybackState) -> Boolean): PlaybackState =
    withTimeout(20_000) { state.first(accept) }

@OptIn(markerClass = [UnstableApi::class])
internal suspend fun withProgressiveEngine(
    radio: ControlledRadio,
    policy: StreamNetworkPolicy = StreamNetworkPolicy(),
    dns: Dns = Dns { listOf(radio.publicAddress) },
    block: suspend (ExoPlayerPlaybackEngine, ProgressiveAudioEvidence) -> Unit,
) {
    ActivityScenario.launch(MainActivity::class.java).use {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val audio = ProgressiveAudioEvidence()
        val engine = onProgressiveMain {
            ExoPlayerPlaybackEngine(context, policy, radio.client(policy, dns)).apply { addDiagnostics(audio, muted = true) }
        }
        try {
            block(engine, audio)
        } finally {
            onProgressiveMain(engine::release)
            engine.awaitProgressive { it.failure?.kind == Kind.Released }
        }
    }
}

@OptIn(markerClass = [UnstableApi::class])
internal class ProgressiveAudioEvidence : AnalyticsListener {
    var player: Player? = null
    @Volatile var format: Format? = null
    @Volatile var decoder: String? = null
    @Volatile var outputBuffers = 0
    @Volatile var inputBuffers = 0

    override fun onEvents(player: Player, events: AnalyticsListener.Events) { this.player = player }
    override fun onAudioInputFormatChanged(time: AnalyticsListener.EventTime, format: Format, reuse: DecoderReuseEvaluation?) {
        this.format = format
    }
    override fun onAudioDecoderInitialized(time: AnalyticsListener.EventTime, name: String, at: Long, elapsed: Long) {
        decoder = name
        outputBuffers = 0
        inputBuffers = 0
    }
    override fun onAudioDisabled(time: AnalyticsListener.EventTime, counters: DecoderCounters) {
        counters.ensureUpdated()
        inputBuffers = counters.queuedInputBufferCount
        outputBuffers = counters.renderedOutputBufferCount
    }

    suspend fun awaitPosition(): Long = withTimeout(4_000) {
        var position: Long
        do {
            position = onProgressiveMain { player?.currentPosition ?: 0L }
            if (position < 200) delay(20)
        } while (position < 200)
        position
    }

    suspend fun report(label: String, startupMs: Long, position: Long) {
        withTimeout(4_000) { while (outputBuffers <= 0) delay(20) }
        assertTrue(inputBuffers > 0 && decoder != null)
        val audio = format
        Log.i(PROGRESSIVE_TEST_TAG, "case=$label decoder=$decoder mime=${audio?.sampleMimeType} " +
            "container=${audio?.containerMimeType} rate=${audio?.sampleRate} channels=${audio?.channelCount} " +
            "codecs=${audio?.codecs} startup_ms=$startupMs pos_ms=$position input=$inputBuffers output=$outputBuffers")
    }
}

internal const val PROGRESSIVE_TEST_TAG = "TuneScapeProgressive"
