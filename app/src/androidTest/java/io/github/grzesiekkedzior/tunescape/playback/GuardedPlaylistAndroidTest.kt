package io.github.grzesiekkedzior.tunescape.playback

import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.HLS_SEGMENT_BYTES
import java.net.InetAddress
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
import mockwebserver3.SocketEffect
import okhttp3.Dns
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.TimeSource

class GuardedPlaylistAndroidTest {
    @Test fun liveHlsUsesFinalBaseThenRefreshesAndResumes() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            val manifests = AtomicInteger()
            val segments = AtomicInteger()
            val tone = progressiveAsset("radio-tone.aac")
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                    "/station" -> redirect("/edge/master")
                    "/edge/master" -> text(
                        "#EXTM3U\n#EXT-X-SESSION-DATA:DATA-ID=\"test.radio\",VALUE=\"Local\"\n" +
                            "#EXT-X-INDEPENDENT-SEGMENTS\n" +
                            "#EXT-X-STREAM-INF:BANDWIDTH=64000,FRAME-RATE=25,CODECS=\"mp4a.40.29\"\nmedia\n",
                    )
                    "/edge/media" -> {
                        val sequence = manifests.getAndIncrement()
                        text(buildString {
                            append("#EXTM3U\n#EXT-X-TARGETDURATION:3\n#EXT-X-MEDIA-SEQUENCE:$sequence\n")
                            repeat(3) { append("#EXTINF:3,\npart-${sequence + it}.aac\n") }
                        })
                    }
                    else -> if (request.url.encodedPath.startsWith("/edge/part-")) {
                        segments.incrementAndGet()
                        bytes(tone, "audio/aac")
                    } else MockResponse(code = 404)
                }
            }
            withProgressiveEngine(radio) { engine, audio ->
                val output = PlaybackOutputEvidence()
                onProgressiveMain { engine.addDiagnostics(output) }
                suspend fun waitForOutput(previousAdvances: Int) = withTimeout(12_000) {
                    while (output.advancing.get() <= previousAdvances || output.currentRendered <= 0) delay(50)
                }
                val started = TimeSource.Monotonic.markNow()
                onProgressiveMain { engine.play(station("live", radio.url(server, "station"))) }
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                waitForOutput(0)
                val startupMs = started.elapsedNow().inWholeMilliseconds
                val startPosition = onProgressiveMain { checkNotNull(audio.player).currentPosition }
                withTimeout(15_000) {
                    while (manifests.get() < 3 || segments.get() < 2) delay(50)
                }
                val position = withTimeout(12_000) {
                    var value: Long
                    do {
                        value = onProgressiveMain { checkNotNull(audio.player).currentPosition }
                        if (value < startPosition + 200) delay(50)
                    } while (value < startPosition + 200)
                    value
                }
                onProgressiveMain(engine::pause)
                engine.awaitProgressive { it.phase == PlaybackPhase.Paused }
                val oldManifestCount = manifests.get()
                val oldAdvances = output.advancing.get()
                onProgressiveMain(engine::resume)
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                withTimeout(12_000) { while (manifests.get() <= oldManifestCount) delay(50) }
                waitForOutput(oldAdvances)
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                android.util.Log.i(PROGRESSIVE_TEST_TAG, "case=hls-live-refresh decoder=${audio.decoder}" +
                    " startup_ms=$startupMs pos_ms=$position manifests=${manifests.get()} segments=${segments.get()}" +
                    " output=${output.rendered.get() + output.currentRendered}")
            }
        }
    }

    @Test fun audioTsRenders() = renderPlaylist("audio-ts.m3u8")
    @Test fun fragmentedMp4WithInitializationRenders() = renderPlaylist("audio-mp4.m3u8")

    @Test fun masterSelectsDefaultAlternateAudioAndPlaysAcrossDiscontinuity() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            val tone = progressiveAsset("radio-tone.aac")
            val selected = AtomicInteger()
            val unselected = AtomicInteger()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                    "/root" -> text("""
                        #EXTM3U
                        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="radio",NAME="Other",URI="unselected"
                        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="radio",NAME="Main",DEFAULT=YES,URI="rendition"
                        #EXT-X-STREAM-INF:BANDWIDTH=64000,CODECS="mp4a.40.2",AUDIO="radio"
                        primary
                    """.trimIndent())
                    "/primary", "/rendition" -> text("""
                        #EXTM3U
                        #EXT-X-TARGETDURATION:3
                        #EXTINF:3,
                        part1.aac
                        #EXT-X-DISCONTINUITY
                        #EXTINF:3,
                        part2.aac
                        #EXT-X-ENDLIST
                    """.trimIndent()).also {
                        if (request.url.encodedPath == "/rendition") selected.incrementAndGet()
                    }
                    "/part1.aac", "/part2.aac" -> bytes(tone, "audio/aac")
                    else -> MockResponse(code = 404).also { unselected.incrementAndGet() }
                }
            }
            withProgressiveEngine(radio) { engine, audio ->
                val start = TimeSource.Monotonic.markNow()
                onProgressiveMain { engine.play(station("alternate", radio.url(server, "root"))) }
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                val startup = start.elapsedNow().inWholeMilliseconds
                val position = withTimeout(12_000) {
                    var value: Long
                    do {
                        value = onProgressiveMain { audio.player?.currentPosition ?: 0L }
                        if (value < 3_300) delay(50)
                    } while (value < 3_300)
                    value
                }
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                audio.report("hls-alternate-discontinuity", startup, position)
                assertEquals(1, selected.get())
                assertEquals(0, unselected.get())
            }
        }
    }

    @Test fun rangedAudioChecksStatusAndContentRange() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            val tone = progressiveAsset("radio-tone.aac")
            val size = tone.size
            val end = 20 + size - 1
            val asked = mutableListOf<String?>()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                    "/good" -> text(rangePlaylist(size, "range.aac"))
                    "/bad" -> text(rangePlaylist(size, "wrong.aac"))
                    else -> {
                        synchronized(asked) { asked.add(request.headers["Range"]) }
                        MockResponse.Builder()
                            .code(if (request.url.encodedPath == "/range.aac") 206 else 200)
                            .addHeader("Content-Range", "bytes 20-$end/${end + 41}")
                            .addHeader("Content-Type", "audio/aac")
                            .body(Buffer().write(tone))
                            .build()
                    }
                }
            }
            withProgressiveEngine(radio) { engine, audio ->
                val start = TimeSource.Monotonic.markNow()
                onProgressiveMain { engine.play(station("good", radio.url(server, "good"))) }
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                val startup = start.elapsedNow().inWholeMilliseconds
                val position = audio.awaitPosition()
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                audio.report("hls-byterange", startup, position)
                onProgressiveMain { engine.play(station("bad", radio.url(server, "bad"))) }
                val failed = engine.awaitProgressive { it.station?.id == "bad" && it.phase == PlaybackPhase.Error }
                assertEquals(Kind.InvalidMedia, failed.failure?.kind)
                assertEquals(listOf("bytes=20-$end", "bytes=20-$end"), synchronized(asked) { asked.toList() })
            }
        }
    }

    @Test fun traditionalPlaylistsChooseOneCandidateAndKeepSelectedStation() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            val tone = progressiveAsset("radio-tone.mp3")
            val paths = mutableListOf<String>()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.url.encodedPath
                    synchronized(paths) { paths.add(path) }
                    return when (path) {
                        "/m3u" -> redirect("/dir/list")
                        "/dir/list" -> text("\uFEFF#EXTM3U\r\n#EXTINF:-1,An example\r\nstation\r\nnever\r\n")
                        "/dir/station", "/station" -> bytes(tone, "audio/mpeg")
                        "/pls" -> text("[playlist]\nFile10=never\nFile3=station\nFile2=unavailable\nNumberOfEntries=3\n")
                        else -> MockResponse(code = 404)
                    }
                }
            }
            withProgressiveEngine(radio) { engine, audio ->
                for (id in listOf("m3u", "pls")) {
                    val start = TimeSource.Monotonic.markNow()
                    onProgressiveMain { engine.play(station(id, radio.url(server, id))) }
                    val state = engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                    assertEquals(id, state.station?.id)
                    val startup = start.elapsedNow().inWholeMilliseconds
                    val position = audio.awaitPosition()
                    onProgressiveMain(engine::stop)
                    engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                    audio.report(id, startup, position)
                }
                assertEquals(listOf("/m3u", "/dir/list", "/dir/station", "/pls", "/unavailable", "/station"),
                    synchronized(paths) { paths.toList() })
            }
        }
    }

    @Test fun invalidManifestsAndUnsafeReferencesAreRejectedBeforeChildRequests() = runBlocking {
        val cases = listOf(
            "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=150000,CODECS=\"avc1.42E01E,mp4a.40.2\"\nvideo\n" to
                Kind.UnsupportedHlsFeature,
            "#EXTM3U\n#EXT-X-TARGETDURATION:3\n#EXTINF:3,\nhttp://127.0.0.1/secret\n" to Kind.ProhibitedDestination,
            "#EXTM3U\n#EXT-X-TARGETDURATION:3\n#EXTINF:3,\n" to Kind.InvalidPlaylist,
            "#EXTM3U\n#EXT-X-TARGETDURATION:3\n" + "#comment\n".repeat(1024) to Kind.InvalidPlaylist,
            "#EXTM3U\n" + "#comment\n".repeat(16_000) to Kind.InvalidPlaylist,
            "[playlist]\nFile1=file:///outside\nNumberOfEntries=1\n" to Kind.InvalidPlaylist,
            "[playlist]\n" + (1..17).joinToString("\n") { "File$it=track" } to Kind.InvalidPlaylist,
            "#EXTM3U\nstation\n" to Kind.InvalidPlaylist,
        )
        for ((content, expected) in cases) {
            ControlledRadio().use { radio ->
                val server = radio.server()
                server.enqueue(text(content))
                withProgressiveEngine(radio) { engine, _ ->
                    onProgressiveMain { engine.play(station("invalid", radio.url(server, "station"))) }
                    val error = engine.awaitProgressive { it.phase == PlaybackPhase.Error }
                    assertEquals(expected, error.failure?.kind)
                    assertEquals(1, server.requestCount)
                }
            }
        }
    }

    @Test fun oversizedSegmentIsTerminal() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.enqueue(text(singleSegment("large.aac")))
            server.enqueue(bytes(ByteArray(HLS_SEGMENT_BYTES + 1), "audio/aac"))
            withProgressiveEngine(radio) { engine, _ ->
                onProgressiveMain { engine.play(station("oversized", radio.url(server, "playlist"))) }
                assertEquals(Kind.InvalidMedia, engine.awaitProgressive { it.phase == PlaybackPhase.Error }.failure?.kind)
                assertEquals(2, server.requestCount)
            }
        }
    }

    @Test fun hlsChildRejectsPrivateDnsAnswerAndRedirectLoops() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            val edgeLookups = AtomicInteger()
            val privateAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            val dns = Dns { host ->
                if (host == EDGE && edgeLookups.incrementAndGet() > 1) listOf(privateAddress)
                else listOf(radio.publicAddress)
            }
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                    "/root" -> text(singleSegment(radio.url(server, "segment", EDGE)))
                    "/segment" -> MockResponse.Builder().code(302)
                        .addHeader("Location", radio.url(server, "blocked", EDGE))
                        .addHeader("Connection", "close").build()
                    "/loop-root" -> text(singleSegment("loop"))
                    "/loop" -> redirect("/loop")
                    else -> MockResponse(code = 500)
                }
            }
            withProgressiveEngine(radio, dns = dns) { engine, _ ->
                onProgressiveMain { engine.play(station("rebind", radio.url(server, "root"))) }
                assertEquals(Kind.ProhibitedDestination, engine.awaitProgressive { it.phase == PlaybackPhase.Error }.failure?.kind)
                assertEquals(2, edgeLookups.get())
                assertEquals(2, server.requestCount)
                onProgressiveMain { engine.play(station("cycle", radio.url(server, "loop-root"))) }
                val error = engine.awaitProgressive { it.station?.id == "cycle" && it.phase == PlaybackPhase.Error }
                assertEquals(Kind.RedirectPolicy, error.failure?.kind)
                assertEquals(4, server.requestCount)
            }
        }
    }

    @Test fun traditionalNestedPlaylistsRejectCycleAndExcessDepth() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                    "/cycle" -> text("#EXTM3U\ncycle-child\n")
                    "/cycle-child" -> text("[playlist]\nFile1=cycle\n")
                    "/deep" -> text("#EXTM3U\nlevel-two\n")
                    "/level-two" -> text("[playlist]\nFile1=level-three\n")
                    "/level-three" -> text("#EXTM3U\nnever\n")
                    else -> MockResponse(code = 500)
                }
            }
            withProgressiveEngine(radio) { engine, _ ->
                for ((id, requestCount) in listOf("cycle" to 2, "deep" to 5)) {
                    onProgressiveMain { engine.play(station(id, radio.url(server, id))) }
                    val error = engine.awaitProgressive { it.station?.id == id && it.phase == PlaybackPhase.Error }
                    assertEquals(Kind.InvalidPlaylist, error.failure?.kind)
                    assertEquals(requestCount, server.requestCount)
                }
            }
        }
    }

    @Test fun traditionalToHlsSharesTheExistingRetryAllowance() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            val requests = mutableListOf<String>()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.url.encodedPath
                    synchronized(requests) { requests.add(path) }
                    return when (path) {
                        "/root" -> text("#EXTM3U\nlist\nunused\n")
                        "/list" -> text(singleSegment("segment"))
                        else -> MockResponse(code = 503)
                    }
                }
            }
            withProgressiveEngine(radio) { engine, _ ->
                onProgressiveMain { engine.play(station("retry", radio.url(server, "root"))) }
                val final = engine.awaitProgressive { it.phase == PlaybackPhase.Error }.failure
                assertEquals(Kind.RetryExhausted, final?.kind)
                assertEquals(503, final?.httpStatus)
                assertEquals(List(4) { listOf("/root", "/list", "/segment") }.flatten(),
                    synchronized(requests) { requests.toList() })
            }
        }
    }

    @Test fun transientSegmentOutageRestartsAtStationAndRenders() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.enqueue(text(singleSegment("lost")))
            server.enqueue(MockResponse(code = 503))
            server.enqueue(text(singleSegment("available")))
            server.enqueue(bytes(progressiveAsset("radio-tone.aac"), "audio/aac"))
            withProgressiveEngine(radio) { engine, audio ->
                onProgressiveMain { engine.play(station("recover", radio.url(server, "live"))) }
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                assertTrue(audio.awaitPosition() > 0)
                assertEquals(listOf("/live", "/lost", "/live", "/available"),
                    List(4) { server.takeRequest(5, TimeUnit.SECONDS)?.url?.encodedPath })
            }
        }
    }

    @Test fun switchingToProgressiveCancelsPendingHlsSegment() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.enqueue(text(singleSegment("blocked.aac")))
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            server.enqueue(bytes(progressiveAsset("radio-tone.mp3"), "audio/mpeg"))
            withProgressiveEngine(radio) { engine, audio ->
                onProgressiveMain { engine.play(station("hls", radio.url(server, "list"))) }
                withContext(Dispatchers.IO) {
                    assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
                    assertEquals("/blocked.aac", server.takeRequest(5, TimeUnit.SECONDS)?.url?.encodedPath)
                }
                onProgressiveMain { engine.play(station("mp3", radio.url(server, "live"))) }
                val state = engine.awaitProgressive { it.station?.id == "mp3" && it.phase == PlaybackPhase.Playing }
                assertEquals(DecoderCodec.Mp3, state.streamInfo?.decoderCodec)
                assertEquals("/blocked.aac", withContext(Dispatchers.IO) { radio.canceled.nextEvent() }.request().url.encodedPath)
                val position = audio.awaitPosition()
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                audio.report("hls-to-progressive", 0, position)
            }
        }
    }

    private fun renderPlaylist(asset: String) = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server(true)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val name = request.url.encodedPath.substringAfterLast('/')
                    return try {
                        val content = fixture(if (name == "extensionless") asset else name)
                        bytes(content, "application/octet-stream")
                    } catch (_: java.io.IOException) {
                        MockResponse(code = 404)
                    }
                }
            }
            withProgressiveEngine(radio) { engine, audio ->
                val start = TimeSource.Monotonic.markNow()
                onProgressiveMain { engine.play(station(asset, radio.url(server, "extensionless"))) }
                engine.awaitProgressive { it.phase == PlaybackPhase.Playing }
                val startup = start.elapsedNow().inWholeMilliseconds
                val position = audio.awaitPosition()
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                audio.report(asset, startup, position)
                assertTrue(server.requestCount >= if ("mp4" in asset) 3 else 2)
            }
        }
    }

    private fun fixture(name: String): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets.open("hls/$name").use { it.readBytes() }

    private fun singleSegment(name: String) =
        "#EXTM3U\n#EXT-X-TARGETDURATION:3\n#EXTINF:3,\n$name\n#EXT-X-ENDLIST\n"

    private fun rangePlaylist(size: Int, name: String) =
        "#EXTM3U\n#EXT-X-VERSION:4\n#EXT-X-TARGETDURATION:3\n#EXTINF:3,\n#EXT-X-BYTERANGE:$size@20\n$name\n#EXT-X-ENDLIST\n"

    private fun station(id: String, uri: String) = RadioStation(id, "Controlled playlist", uri)
    private fun text(body: String) = bytes(body.encodeToByteArray(), "application/octet-stream")
    private fun bytes(body: ByteArray, type: String) = MockResponse.Builder()
        .addHeader("Content-Type", type).body(Buffer().write(body)).build()
}
