package io.github.grzesiekkedzior.tunescape.playback

import android.media.MediaCodecList
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.ts.AdtsExtractor
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamHttpClient
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import java.io.IOException
import java.net.UnknownHostException
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import mockwebserver3.MockResponse
import okhttp3.Dns
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Response
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

@OptIn(UnstableApi::class)
class FormatAuditProbe {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun sourceErrorsFromSyntheticPlaylistsAndExhaustedDns() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server()
            listOf(
                Triple("hls", "application/vnd.apple.mpegurl", "#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXTINF:5,\nsegment.aac\n"),
                Triple("m3u", "audio/x-mpegurl", "#EXTM3U\n#EXTINF:-1,Station\nstream.mp3\n"),
                Triple("pls", "audio/x-scpls", "[playlist]\nNumberOfEntries=1\nFile1=stream.mp3\nVersion=2\n"),
            ).forEach { (label, mime, body) ->
                server.enqueue(MockResponse.Builder().addHeader("Content-Type", mime).body(body).build())
                val before = server.requestCount
                val result = observe(label, radio.url(server, "opaque-$label")) {
                    ExoPlayerPlaybackEngine(instrumentation.targetContext, network = radio.client())
                }
                assertEquals(PlaybackFailure.Kind.UnsupportedMedia, result.failure?.kind)
                assertEquals(before + 1, server.requestCount)
            }
            val calls = AtomicInteger()
            val result = observe("dns-fixture", radio.url(server, "unused")) {
                ExoPlayerPlaybackEngine(instrumentation.targetContext, network = radio.client(dns = Dns {
                    calls.incrementAndGet()
                    throw UnknownHostException("controlled lookup failure")
                }))
            }
            assertEquals(PlaybackFailure.Kind.RetryExhausted, result.failure?.kind)
            assertEquals(PlaybackFailure.Kind.DnsFailure, result.failure?.lastFailure)
            assertEquals(4, calls.get())
            assertEquals(3, server.requestCount)
        }
    }

    @Test
    fun publicStationCandidateWithTheExistingEngine() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val label = checkNotNull(args.getString("audit-label"))
        val url = checkNotNull(args.getString("audit-url"))
        check(label.matches(Regex("[a-z0-9-]{1,32}")))
        observe(label, url) { ExoPlayerPlaybackEngine(instrumentation.targetContext) }
        Unit
    }

    @Test
    fun nativeMedia3ErrorCodesWithTheSameSourceAndExtractors() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.enqueue(MockResponse.Builder().addHeader("Content-Type", "application/vnd.apple.mpegurl")
                .body("#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXTINF:5,\nsegment.aac\n").build())
            val types = mapOf("hls" to radio.client(), "dns" to radio.client(dns = Dns {
                throw UnknownHostException("controlled lookup failure")
            }))
            for ((label, network) in types) {
                network.use {
                    network.openAttempt {}.use { calls ->
                        val evidence = Evidence()
                        val player = withContext(Dispatchers.Main) {
                            ExoPlayer.Builder(instrumentation.targetContext).build().apply {
                                addAnalyticsListener(evidence)
                                val factory = ProgressiveMediaSource.Factory(OkHttpDataSource.Factory(calls),
                                    ExtractorsFactory { arrayOf(Mp3Extractor(Mp3Extractor.FLAG_DISABLE_ID3_METADATA or
                                        Mp3Extractor.FLAG_DISABLE_ARTWORK_METADATA), AdtsExtractor()) })
                                factory.setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(0))
                                setMediaSource(factory.createMediaSource(MediaItem.fromUri(radio.url(server, "opaque-$label"))))
                                prepare()
                            }
                        }
                        try {
                            withTimeout(12_000) { while (evidence.playerErrors.isEmpty()) delay(30) }
                            Log.i(TAG, "media3_fixture=$label errors=${evidence.playerErrors} load=${evidence.loadErrors}")
                            val expected = if (label == "hls") PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
                                else PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                            assertTrue(evidence.playerErrors.first().contains("/$expected/"))
                        } finally {
                            withContext(Dispatchers.Main) { player.release() }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun comparativeLookupAddressWithTheSameProtectedTransport() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val label = checkNotNull(args.getString("audit-label"))
        val url = checkNotNull(args.getString("audit-url"))
        val publicAddress = checkNotNull(args.getString("audit-address"))
        check(label.matches(Regex("[a-z0-9-]{1,32}")))
        val bytes = publicAddress.split('.').map { it.toInt().also { octet -> check(octet in 0..255) }.toByte() }
        check(bytes.size == 4)
        val address = InetAddress.getByAddress(bytes.toByteArray())
        val originalHost = java.net.URI(url).host
        val policy = StreamNetworkPolicy()
        val transport = CopyOnWriteArrayList<String>()
        observe(label, url, maxMillis = 12_500) {
            val network = StreamHttpClient(policy, lookup = Dns { host ->
                if (host == originalHost) listOf(address) else Dns.SYSTEM.lookup(host)
            }, observe = {
                object : EventListener() {
                    override fun responseHeadersEnd(call: Call, response: Response) {
                        transport += "HTTP-${response.code}"
                    }
                    override fun responseBodyStart(call: Call) { transport += "body-start" }
                    override fun callFailed(call: Call, ioe: IOException) { transport += ioe.javaClass.simpleName }
                }
            })
            ExoPlayerPlaybackEngine(instrumentation.targetContext, policy, network)
        }
        Log.i(TAG, "comparative=$label transport=$transport")
        Unit
    }

    @Test
    fun platformDecoderInventory() {
        val interesting = setOf("audio/mpeg", "audio/mp4a-latm", "audio/opus", "audio/vorbis", "audio/flac", "audio/raw", "audio/x-ms-wma")
        for (codec in MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filterNot { it.isEncoder }) {
            for (type in codec.supportedTypes.filter { it in interesting }) {
                val profileIds = codec.getCapabilitiesForType(type).profileLevels.map { it.profile }.distinct().sorted()
                Log.i(TAG, "decoder=${codec.name} mime=$type profiles=$profileIds")
            }
        }
    }

    private suspend fun observe(
        label: String, url: String, maxMillis: Long = 42_000, create: () -> ExoPlayerPlaybackEngine,
    ): PlaybackState {
        val evidence = Evidence()
        val start = SystemClock.elapsedRealtime()
        val engine = withContext(Dispatchers.Main) {
            create().also { it.addDiagnostics(evidence, muted = true); it.play(RadioStation(label, label, url)) }
        }
        val state = try {
            withTimeoutOrNull(maxMillis) {
                while (engine.state.value.phase != PlaybackPhase.Error &&
                    !(evidence.advancing.get() > 0 && evidence.maxPositionMs >= 800 && evidence.rendered > 0)
                ) {
                    withContext(Dispatchers.Main) { evidence.sample() }
                    delay(50)
                }
            }
            // Media3 analytics are dispatched on the main looper after the load policy callback.
            if (engine.state.value.phase == PlaybackPhase.Error) delay(150)
            engine.state.value
        } finally {
            withContext(Dispatchers.Main) { engine.releaseImmediately() }
        }
        Log.i(TAG, "case=$label elapsed_ms=${SystemClock.elapsedRealtime() - start} state=${state.phase}" +
            " failure=${state.failure?.kind} last=${state.failure?.lastFailure} http=${state.failure?.httpStatus}" +
            " player_errors=${evidence.playerErrors.distinct()} load_cause=${evidence.loadErrors.distinct()}" +
            " audio=${evidence.audio} decoder=${evidence.decoder} advancing=${evidence.advancing.get()}" +
            " position_ms=${evidence.maxPositionMs} rendered_buffers=${evidence.rendered}")
        return state
    }

    private class Evidence : AnalyticsListener {
        val playerErrors = CopyOnWriteArrayList<String>()
        val loadErrors = CopyOnWriteArrayList<String>()
        val advancing = AtomicInteger()
        @Volatile var maxPositionMs = 0L
        @Volatile var rendered = 0
        @Volatile var audio = "-"
        @Volatile var decoder = "-"
        private var player: Player? = null
        private var activeCounters: DecoderCounters? = null

        override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: PlaybackException) {
            playerErrors += "${error.errorCodeName}/${error.errorCode}/${causes(error)}"
        }

        override fun onLoadError(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo,
            mediaLoadData: MediaLoadData, error: IOException, wasCanceled: Boolean) {
            loadErrors += causes(error)
        }

        override fun onAudioInputFormatChanged(eventTime: AnalyticsListener.EventTime, format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?) {
            audio = "${format.sampleMimeType}/${format.codecs}/${format.sampleRate}/${format.channelCount}"
        }

        override fun onAudioDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String,
            initializedTimestampMs: Long, initializationDurationMs: Long) {
            decoder = decoderName
        }

        override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
            advancing.incrementAndGet()
        }

        override fun onEvents(player: Player, events: AnalyticsListener.Events) {
            this.player = player
            sample()
        }

        override fun onAudioEnabled(eventTime: AnalyticsListener.EventTime, counters: DecoderCounters) {
            activeCounters = counters
        }

        override fun onAudioDisabled(eventTime: AnalyticsListener.EventTime, counters: DecoderCounters) {
            counters.ensureUpdated()
            rendered = maxOf(rendered, counters.renderedOutputBufferCount)
            activeCounters = null
        }

        fun sample() {
            player?.let { maxPositionMs = maxOf(maxPositionMs, it.currentPosition) }
            activeCounters?.let {
                it.ensureUpdated()
                rendered = maxOf(rendered, it.renderedOutputBufferCount)
            }
        }

        private fun causes(error: Throwable): String = generateSequence(error) { it.cause?.takeUnless { cause -> cause === it } }
            .take(7).joinToString(">") { it.javaClass.simpleName }
    }

    private companion object {
        const val TAG = "TuneScapeFormatAudit"
    }
}
