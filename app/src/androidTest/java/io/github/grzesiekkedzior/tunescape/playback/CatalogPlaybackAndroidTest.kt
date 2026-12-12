package io.github.grzesiekkedzior.tunescape.playback

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.Color
import android.os.Build
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.favorites.FAVORITES_DATABASE_NAME
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.favorites.SqliteFavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.remote.CatalogSocketFixture
import io.github.grzesiekkedzior.tunescape.data.remote.MIRROR_A
import io.github.grzesiekkedzior.tunescape.data.remote.enqueueJson
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.stationJson
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import io.github.grzesiekkedzior.tunescape.ui.reveal
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackViewModel
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okio.Buffer
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

@OptIn(markerClass = [UnstableApi::class])
class CatalogPlaybackAndroidTest {
    private val ui = SearchUiDriver()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ui.app
    private val automation get() = instrumentation.uiAutomation

    @Test
    fun repeatedNowPlayingNavigationAndRecreationKeepOnePlaybackOwner() = withCache { directory ->
        assumeTrue(InstrumentationRegistry.getArguments().getString("nowPlayingStress") == "true")
        runBlocking {
            ControlledRadio().use { radio ->
                val http = radio.server()
                val updates = (4..23).associateWith { "Studio update ${it - 3}" }
                http.enqueue(toneResponse(false, delayMs = 700, copies = 55, icyTitles = updates, icyInterval = 4_096))
                repeat(20) { http.enqueue(toneResponse(false, copies = 32)) }
                repeat(2) { http.enqueue(toneResponse(false, copies = 32)) }
                val stable = artworkFixture(240, 240, Color.CYAN)
                val store = StationArtworkStore(directory, fetch = { url, request, bytes ->
                    request()
                    if (url.encodedPath == "/slow") awaitCancellation()
                    bytes(stable.size.toLong())
                    EncodedArtwork(stable, "image/png")
                })
                val first = RadioStation("stress-initial", "Studio stress radio", radio.url(http, "original"),
                    faviconUrl = "https://artwork.fixture.example/stable")
                val repo = CatalogFixture(listOf(first), emptyList())
                val diagnostics = PlaybackOutputEvidence()
                withPlayback(radio, repo, diagnostics, store) { scenario, engines ->
                    val controllerOwner = playbackOwner(scenario)
                    ui.text(first.name)
                    clickRowControl(first.name, "Play")
                    ui.click("Settings")
                    awaitEngine(engines, first.id, PlaybackPhase.Playing)
                    val owner = main { engines.single() }
                    val titles = CopyOnWriteArrayList<String>()
                    val collector = launch(Dispatchers.Default) { owner.state.collect { snapshot ->
                        snapshot.metadata?.title?.let { if (titles.lastOrNull() != it) titles.add(it) }
                    } }
                    try {
                        openNowPlaying(ui)
                        awaitCondition { store.stats().queue.active == 0 && store.stats().requests == 2 }
                        val initialBuffers = diagnostics.currentRendered
                        stressSample("before", http.requestCount, radio.finished.size, diagnostics, store)
                        repeat(30) {
                            ui.click("Close Now Playing")
                            refreshPlayerViewport()
                            ui.text("GPL-3.0-only")
                            openNowPlaying(ui)
                        }
                        try {
                            awaitCondition { titles.containsAll(updates.values) }
                        } catch (failure: kotlinx.coroutines.TimeoutCancellationException) {
                            error("Observed synthetic stress titles: $titles")
                        }
                        assertEquals(updates.values.toList(), titles.toList())
                        assertEquals(2, store.stats().requests)
                        assertEquals(1, http.requestCount)
                        assertTrue(diagnostics.currentRendered > initialBuffers)
                        stressSample("after-navigation", http.requestCount, radio.finished.size, diagnostics, store)
                        val cancelledBeforeReplacement = store.stats().queue.cancelled
                        repeat(20) { index ->
                            val station = first.copy(id = "switch-$index", name = "Studio transition $index",
                                streamUrl = radio.url(http, "switch-$index"),
                                faviconUrl = if (index % 2 == 0) "https://artwork.fixture.example/slow" else first.faviconUrl)
                            scenario.onActivity { ViewModelProvider.create(it)[PlaybackViewModel::class].play(station) }
                            awaitEngine(engines, station.id, PlaybackPhase.Playing)
                            ui.text(station.name)
                            awaitCondition { store.stats().queue.active == if (index % 2 == 0) 1 else 0 }
                        }
                        assertEquals(10, store.stats().queue.cancelled - cancelledBeforeReplacement)
                        repeat(10) {
                            scenario.recreate()
                            refreshPlayerViewport()
                            ui.text("Now Playing")
                            assertSame(controllerOwner, playbackOwner(scenario))
                        }
                        assertEquals(21, http.requestCount)
                        assertEquals(1, main { engines.size })
                        assertEquals(listOf(0), repo.popularOffsets)
                        awaitCondition { radio.finished.size == 20 }
                        stressSample("after-replacements-and-recreation", http.requestCount, radio.finished.size,
                            diagnostics, store)
                        repeat(2) {
                            clickPlayerControl("Pause")
                            ui.text("Paused")
                            clickPlayerControl("Resume")
                            ui.text("Live radio")
                        }
                        clickPlayerControl("Stop")
                        ui.text("GPL-3.0-only")
                        awaitCondition { notifications().isEmpty() && radio.finished.size == http.requestCount }
                        awaitCondition { main { owner.state.value.failure?.kind == PlaybackFailure.Kind.Released } }
                        assertTrue(diagnostics.rendered.get() > 0)
                        stressSample("stopped", http.requestCount, radio.finished.size, diagnostics, store)
                        Log.i("TuneScapeNowStress", "navigation=30 metadata=${titles.size} replacements=20" +
                            " recreations=10 pause_resume=2 owners_created=1 owners_active=0 controller_owner_reused=true")
                    } finally {
                        collector.cancel()
                    }
                }
            }
            Log.i("TuneScapeNowStress", "phase=fixture-closed ${resources()}")
        }
    }

    @Test
    fun nowPlayingShowsControlledLiveMetadataAndReturnsToTheOriginAfterStop() = withCache { directory ->
        runBlocking {
            ControlledRadio().use { radio ->
                val http = radio.server()
                val logo = artworkFixture(640, 640, Color.CYAN, transparent = true)
                val store = StationArtworkStore(directory, fetch = { _, request, bytes ->
                    request()
                    bytes(logo.size.toLong())
                    EncodedArtwork(logo, "image/png")
                })
                val longTitle = "Artist – " + "Long international broadcast 🎶 ".repeat(9)
                val safeTitle = checkNotNull(sanitizeIcyTitle(longTitle))
                http.enqueue(toneResponse(false, delayMs = 1_800, copies = 42, icyTitles = mapOf(
                    0 to "Studio opening", 1 to "Studio opening", 10 to longTitle, 11 to longTitle,
                )))
                http.enqueue(toneResponse(false, copies = 24))
                http.enqueue(toneResponse(false, copies = 24))
                val first = RadioStation("now-first", "Studio Radio", radio.url(http, "first"),
                    Country("PL", "Poland"), "https://artwork.fixture.example/studio.png",
                    listOf("classical", "community"), "MP3", 192)
                val second = RadioStation("now-second", "A Different Station Without Track Metadata",
                    radio.url(http, "replacement"), faviconUrl = "http://artwork.fixture.example/blocked.png")
                val rejected = RadioStation("now-error", "Rejected station", "http://127.0.0.1/stream")
                val diagnostics = PlaybackOutputEvidence()
                withPlayback(radio, CatalogFixture(listOf(first, second, rejected), listOf(first)),
                    diagnostics, store
                ) { scenario, engines ->
                    ui.text(first.name)
                    clickRowControl(first.name, "Play")
                    ui.await { ui.visible("Connecting to player") || ui.visible("Connecting") || ui.visible("Buffering") }
                    captureNow("07-connecting")
                    awaitEngine(engines, first.id, PlaybackPhase.Playing)
                    try {
                        ui.await {
                            refreshPlayerViewport()
                            ui.visible("Now playing · LIVE · Studio opening")
                        }
                    } catch (failure: IllegalStateException) {
                        captureNow("diagnostic-mini")
                        val snapshot = main { engines.single().state.value }
                        error("Unexpected synthetic metadata in ${snapshot.phase}: ${snapshot.metadata}" +
                            "; visible text: ${ui.nodes().mapNotNull { it.text }.toList()}")
                    }
                    captureNow("02-mini-with-metadata")
                    val changes = CopyOnWriteArrayList<String>()
                    val owner = main { engines.single() }
                    val collector = launch(Dispatchers.Default) { owner.state.collect {
                        it.metadata?.title?.let { title -> if (changes.lastOrNull() != title) changes.add(title) }
                    } }
                    try {
                        ui.click("Settings")
                        openNowPlaying(ui)
                        ui.text("Studio opening")
                        ui.text("Catalog: MP3 · 192 kbps · Poland")
                        ui.await { ui.nodes().any { it.text?.startsWith("Decoder: MP3") == true } }
                        ui.text("Station broadcast: Studio broadcast · news · 128 kbps")
                        ui.await { ui.nodes().any { it.contentDescription == "Add to favorites" && it.isEnabled } }
                        ui.await { store.stats().requests == 2 && store.stats().queue.active == 0 }
                        ui.await { hasArtworkColor(Color.CYAN) }
                        captureNow("03-now-playing-artwork")
                        captureNow("05-now-playing-with-metadata")
                        try {
                            awaitCondition { main { owner.state.value.metadata?.title == safeTitle } }
                        } catch (failure: kotlinx.coroutines.TimeoutCancellationException) {
                            error("Synthetic ICY update not observed. Titles observed: ${changes.map(String::length)}")
                        }
                        ui.text(safeTitle)
                        assertEquals(listOf("Studio opening", safeTitle), changes.toList())
                        assertEquals(2, store.stats().requests)
                        assertEquals(1, http.requestCount)
                        captureNow("10-long-metadata")
                        awaitCondition { notificationTitle() == safeTitle }
                        refreshPlayerViewport()
                        if (!ui.visible("classical")) ui.scrollForward()
                        refreshPlayerViewport()
                        ui.text("classical")

                        if (nowEvidenceEnabled) {
                            try {
                                shell("wm user-rotation lock 1")
                                awaitCondition { orientation(scenario) == Configuration.ORIENTATION_LANDSCAPE }
                                ui.text("Now Playing")
                                ui.await { ui.nodes().any { it.contentDescription == "Stop" && it.isEnabled } }
                                captureNow("11-landscape")
                            } finally {
                                shell("wm user-rotation lock 0")
                            }
                            awaitCondition { orientation(scenario) == Configuration.ORIENTATION_PORTRAIT }
                            val originalScale = shell("settings get system font_scale").trim()
                            try {
                                shell("settings put system font_scale 1.3")
                                awaitCondition {
                                    var scale = 1f
                                    scenario.onActivity { scale = it.resources.configuration.fontScale }
                                    scale >= 1.3f
                                }
                                refreshPlayerViewport()
                                ui.text("Now Playing")
                                ui.await { ui.nodes().any { it.contentDescription == "Stop" && it.isEnabled } }
                                captureNow("14-large-text")
                            } finally {
                                if (originalScale == "null") shell("settings delete system font_scale")
                                else shell("settings put system font_scale $originalScale")
                            }
                        }
                        scenario.recreate()
                        ui.text("Now Playing")
                        assertEquals(1, http.requestCount)
                        assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
                        ui.text("GPL-3.0-only")
                        captureNow("12-returned-origin")
                        openNowPlaying(ui)
                        clickPlayerControl("Pause")
                        awaitEngine(engines, first.id, PlaybackPhase.Paused)
                        ui.text("Paused")
                        assertFalse(ui.visible(safeTitle))
                        awaitCondition { notificationTitle() == first.name }
                        captureNow("08-paused")
                        clickPlayerControl("Resume")
                        awaitEngine(engines, first.id, PlaybackPhase.Playing)
                        assertNull(main { owner.state.value.metadata })
                        assertEquals(2, http.requestCount)
                        scenario.onActivity { ViewModelProvider.create(it)[PlaybackViewModel::class].play(second) }
                        awaitEngine(engines, second.id, PlaybackPhase.Playing)
                        ui.text(second.name)
                        assertNull(main { owner.state.value.metadata })
                        assertFalse(hasArtworkColor(Color.CYAN))
                        captureNow("04-now-playing-initials")
                        captureNow("06-now-playing-without-metadata")
                        assertEquals(1, main { engines.size })
                        assertEquals(3, http.requestCount)
                        assertEquals(2, store.stats().requests)
                        ui.click("Close Now Playing")
                        ui.text("Now playing · LIVE")
                        captureNow("01-mini-playing")
                        openNowPlaying(ui)
                        clickPlayerControl("Stop")
                        ui.text("GPL-3.0-only")
                        ui.await { !ui.visible(second.name) }
                        awaitCondition { notifications().isEmpty() }
                        assertTrue(diagnostics.rendered.get() > 0)
                        captureNow("13-stopped")

                        ui.click("Discover")
                        clickRowControl(rejected.name, "Play")
                        ui.text("Stream address rejected")
                        openNowPlaying(ui)
                        ui.text("Stream address rejected")
                        captureNow("09-playback-failure")
                        clickPlayerControl("Stop")
                        ui.text("Popular stations")
                    } finally {
                        collector.cancel()
                    }
                }
            }
        }
    }

    @Test
    fun explicitPlaySharesServiceStateAcrossCatalogMiniPlayerAndSystemControls() = runBlocking {
        ControlledRadio().use { radio ->
            val http = radio.server()
            val https = radio.server(tls = true)
            http.enqueue(toneResponse(false, delayMs = 1_800, title = "Synthetic live title"))
            http.enqueue(toneResponse(false, title = "Synthetic resumed title"))
            https.enqueue(toneResponse(true))
            val first = RadioStation("first", "Fixture Radio One", radio.url(http, "first"), codec = "MP3")
            val second = RadioStation("second", "Fixture Radio Two", radio.url(https, "second"), codec = "AAC")
            val rejected = RadioStation("rejected", "Fixture Unavailable", "http://127.0.0.1/stream")
            val diagnostics = PlaybackOutputEvidence()
            withPlayback(radio, CatalogFixture(listOf(first), listOf(first, second, rejected)), diagnostics) { scenario, engines ->
                ui.text(first.name)
                assertTrue(main { engines.isEmpty() })
                assertEquals(0, http.requestCount)
                assertTrue(notifications().isEmpty())
                capture("01-idle-popular")
                val before = resources()

                val began = SystemClock.elapsedRealtime()
                ui.click("Play")
                ui.await { ui.visible("Connecting to player") || ui.visible("Connecting") || ui.visible("Buffering") }
                capture("02-connecting")
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                ui.text("Now playing · LIVE · Synthetic live title")
                val startupMs = SystemClock.elapsedRealtime() - began
                assertTrue(diagnostics.advancing.get() > 0)
                assertEquals("audio/mpeg", diagnostics.format)
                assertEquals("/first", http.takeRequest(3, TimeUnit.SECONDS)?.url?.encodedPath)
                capture("03-selected-playing")
                ui.click("Settings")
                ui.text(first.name)
                capture("04-mini-playing")
                ui.click("Pause")
                awaitEngine(engines, first.id, PlaybackPhase.Paused)
                ui.text("Paused")
                awaitCondition { diagnostics.rendered.get() > 0 }
                assertNotNull(radio.finished.poll(5, TimeUnit.SECONDS))
                capture("06-mini-paused")
                ui.click("Discover")
                ui.text(first.name)
                capture("05-selected-paused")

                shell("cmd media_session dispatch play")
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                assertEquals("/first", http.takeRequest(4, TimeUnit.SECONDS)?.url?.encodedPath)
                assertEquals(2, http.requestCount)
                ui.replace("radio")
                ui.text("Search results")
                ui.text(second.name)
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                capture("07-search-playback")

                ui.click("Countries")
                ui.click("Poland")
                ui.text(second.name)
                capture("08-country-playback")
                clickRowControl(second.name, "Play")
                awaitEngine(engines, second.id, PlaybackPhase.Playing)
                assertEquals("audio/mp4a-latm", diagnostics.format)
                assertEquals("/second", https.takeRequest(4, TimeUnit.SECONDS)?.url?.encodedPath)
                awaitCondition { radio.finished.isNotEmpty() }
                assertEquals(1, main { engines.size })

                if (evidenceEnabled) {
                    try {
                        shell("wm user-rotation lock 1")
                        awaitCondition { orientation(scenario) == Configuration.ORIENTATION_LANDSCAPE }
                        awaitEngine(engines, second.id, PlaybackPhase.Playing)
                    } finally {
                        shell("wm user-rotation lock 0")
                    }
                    awaitCondition { orientation(scenario) == Configuration.ORIENTATION_PORTRAIT }
                    evidence("rotation=landscape_and_portrait playback=retained")
                }
                scenario.recreate()
                ui.text("Now playing · LIVE")
                capture("11-restored")
                assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME))
                awaitCondition { scenario.state == Lifecycle.State.CREATED }
                awaitEngine(engines, second.id, PlaybackPhase.Playing)
                shell("am start -W -f 0x24000000 -n ${app.packageName}/.MainActivity")
                ui.await {
                    refreshPlayerViewport()
                    automation.rootInActiveWindow?.packageName?.toString() == app.packageName
                }
                ui.text("Now playing · LIVE")
                assertEquals(1, main { engines.size })

                awaitCondition { notifications().isNotEmpty() }
                if (evidenceEnabled) {
                    try {
                        shell("cmd statusbar expand-notifications")
                        ui.await {
                            ui.nodes().any { it.packageName?.toString() == "com.android.systemui" &&
                                (it.text?.toString()?.contains(second.name) == true ||
                                    it.contentDescription?.toString()?.contains(second.name) == true) }
                        }
                        capture("10-notification")
                    } finally {
                        shell("cmd statusbar collapse")
                    }
                }
                ui.click("Settings")
                ui.click("Stop")
                awaitCondition { main { engines.all { it.state.value.phase == PlaybackPhase.Idle ||
                    it.state.value.failure?.kind == PlaybackFailure.Kind.Released } } }
                awaitCondition { notifications().isEmpty() }
                ui.await { !ui.visible(second.name) }
                capture("12-stopped")
                assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
                ui.replace("failure")
                ui.text(rejected.name)
                clickRowControl(rejected.name, "Play")
                ui.text("Stream address rejected")
                capture("09-playback-failure")
                ui.click("Stop")
                ui.text(rejected.name)
                ui.await { !ui.visible("Stream address rejected") }
                ui.await { ui.nodes().any { it.contentDescription == "Play" && it.isEnabled } }
                assertTrue(notifications().isEmpty())
                evidence("http_mp3_startup_ms=$startupMs https_aac_requests=${https.requestCount}" +
                    " advancing=${diagnostics.advancing.get()} rendered=${diagnostics.rendered.get()}" +
                    " before={$before} after={${resources()}}")
            }
        }
    }

    @Test
    fun paginationKeepsPlaybackAndStopRetiresAPendingStationSwitch() = runBlocking {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.enqueue(toneResponse(false))
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            val first = RadioStation("base", "Fixture Base", radio.url(server, "base"))
            val next = RadioStation("next", "Fixture Next", radio.url(server, "next"))
            val initial = listOf(first) + (2..50).map { first.copy(id = "page-$it", name = "Fixture Row $it") }
            val repository = CatalogFixture(initial, listOf(first), listOf(next))
            withPlayback(radio, repository, PlaybackOutputEvidence()) { _, engines ->
                ui.text(first.name)
                clickRowControl(first.name, "Play")
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                reveal(ui, next.name, (initial + next).map(RadioStation::name))
                awaitEngine(engines, first.id, PlaybackPhase.Playing)
                assertEquals("/base", server.takeRequest(3, TimeUnit.SECONDS)?.url?.encodedPath)
                clickRowControl(next.name, "Play")
                assertEquals("/next", server.takeRequest(4, TimeUnit.SECONDS)?.url?.encodedPath)
                ui.click("Settings")
                ui.click("Stop")
                awaitCondition { main { engines.single().state.value.failure?.kind == PlaybackFailure.Kind.Released } }
                assertEquals(2, server.requestCount)
                assertTrue((1..2).mapNotNull { radio.finished.poll(4, TimeUnit.SECONDS) }.any { it.isCanceled() })
                assertTrue(notifications().isEmpty())
                assertEquals(listOf(0, 50), repository.popularOffsets)
                evidence("switch_requests=${server.requestCount} retained_engines=${main { engines.size }} stopped=true")
            }
        }
    }

    @Test
    fun catalogHttpFailuresAndExplicitRetryLeaveTheActiveAudioConnectionAlone() = runBlocking {
        ControlledRadio().use { radio ->
            CatalogSocketFixture().use { catalog ->
                val stream = radio.server()
                stream.enqueue(toneResponse(false))
                val mirror = catalog.server(MIRROR_A)
                mirror.enqueue(MockResponse(code = 502))
                mirror.enqueue(MockResponse(code = 503))
                mirror.enqueueJson("[${stationJson(name = "Recovered catalog station")}]")
                val station = RadioStation("on-air", "Controlled on air", radio.url(stream, "on-air"))
                val firstPage = CatalogFixture(listOf(station), emptyList())
                val remote = catalog.repository(catalog.api(MIRROR_A))
                val repository = object : StationRepository by firstPage {
                    override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage =
                        if (query is StationQuery.ByName) remote.getStationPage(query, limit, offset)
                        else firstPage.getStationPage(query, limit, offset)
                }
                withPlayback(radio, repository, PlaybackOutputEvidence()) { _, engines ->
                    ui.text(station.name)
                    clickRowControl(station.name, "Play")
                    awaitEngine(engines, station.id, PlaybackPhase.Playing)
                    ui.replace("recovered")

                    repeat(2) { failureIndex ->
                        ui.await { catalog.endedCalls.size >= failureIndex + 1 }
                        ui.text("The station directory is temporarily unavailable.")
                        awaitEngine(engines, station.id, PlaybackPhase.Playing)
                        assertEquals(1, stream.requestCount)
                        assertTrue(radio.finished.isEmpty())
                        ui.click("Retry")
                    }
                    ui.text("Recovered catalog station")
                    assertEquals(3, mirror.requestCount)
                    assertEquals(listOf("0", "0", "0"), catalog.calls.map { it.request().url.queryParameter("offset") })
                    awaitEngine(engines, station.id, PlaybackPhase.Playing)
                    assertEquals(1, stream.requestCount)
                    assertTrue(radio.finished.isEmpty())
                    ui.click("Stop")
                    awaitCondition { notifications().isEmpty() }
                }
            }
        }
    }

    @Test
    fun playbackSurvivesScrollingPastTheStationWindowAndEvictingTheSelectedRow() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("catalogEviction") == "true")
        val directory = File(app.noBackupFilesDir, "favorites-eviction-${UUID.randomUUID()}").apply { check(mkdir()) }
        val favorites = SqliteFavoritesRepository(app, databaseFile = { File(directory, FAVORITES_DATABASE_NAME) })
        try {
            runCatalogEviction(favorites)
        } finally {
            favorites.close()
            check(directory.deleteRecursively())
        }
    }

    private suspend fun runCatalogEviction(favorites: FavoritesRepository) {
        ControlledRadio().use { radio ->
            val server = radio.server()
            server.enqueue(toneResponse(false, copies = 48))
            val seed = RadioStation("window-0", "Window fixture 0", radio.url(server, "selected"))
            val base = CatalogFixture(listOf(seed), emptyList())
            val offsets = CopyOnWriteArrayList<Int>()
            val repository = object : StationRepository by base {
                override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
                    check(query == StationQuery.Popular && limit == 50 && offset in 0..600)
                    offsets.add(offset)
                    val count = if (offset == 600) 6 else limit
                    val rows = (offset until offset + count).map {
                        seed.copy(id = "window-$it", name = "Window fixture $it")
                    }
                    return StationPage(rows, offset, limit, count, 0, 0)
                }
            }
            withPlayback(radio, repository, PlaybackOutputEvidence(), favorites = favorites) { _, engines ->
                ui.text(seed.name)
                clickRowControl(seed.name, "Play")
                awaitEngine(engines, seed.id, PlaybackPhase.Playing)
                fun inViewport() = ui.nodes().mapNotNull { it.text?.toString() }
                    .filter { it.startsWith("Window fixture ") }.toList()
                var gestures = 0
                var unchanged = 0
                while (!ui.visible("Continue") && gestures < 170) {
                    val before = inViewport()
                    val lastOffset = offsets.last()
                    val viewport = checkNotNull(ui.nodes().filter(AccessibilityNodeInfo::isScrollable)
                        .map { it to Rect().also(it::getBoundsInScreen) }.maxByOrNull { it.second.height() }) {
                        "Missing scrollable station list after remote offset $lastOffset"
                    }
                    val (node, bounds) = viewport
                    if (unchanged % 2 == 0 || !node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                        val x = bounds.centerX()
                        val from = bounds.bottom - bounds.height() / 8
                        val to = bounds.top + bounds.height() / 8
                        shell("input swipe $x $from $x $to 270")
                    }
                    val advanced = withTimeoutOrNull(1_500) {
                        while (!ui.visible("Continue") && inViewport() == before && offsets.last() == lastOffset) delay(45)
                        true
                    } == true
                    unchanged = if (advanced) 0 else unchanged + 1
                    gestures++
                    check(unchanged < 4) {
                        "No catalog progress after $gestures gestures, offsets=$offsets, rows=${inViewport()}"
                    }
                }
                ui.text("Continue")
                assertEquals((0..550 step 50).toList(), offsets.toList())
                ui.click("Continue")
                ui.text("Window fixture 600")
                assertTrue(ui.visible(seed.name)) // The Mini Player retains the selected identity.
                awaitEngine(engines, seed.id, PlaybackPhase.Playing)
                assertEquals(1, server.requestCount)
                assertEquals((0..600 step 50).toList(), offsets.toList())
                openNowPlaying(ui)
                ui.text(seed.name)
                ui.click("Add to favorites")
                awaitCondition { favorites.state.value.collection.ids == setOf(seed.id) }
                ui.click("Close Now Playing")
                refreshPlayerViewport()
                ui.text("Window fixture 600")
                assertEquals((0..600 step 50).toList(), offsets.toList())
                assertEquals(1, server.requestCount)
                ui.click("Stop")
                awaitCondition { notifications().isEmpty() }
                ui.await { !ui.visible(seed.name) }
                Log.i("TuneScapePaginationStress",
                    "pages=${offsets.size} gestures=$gestures selectedReleased=true savedAfterEviction=true")
            }
        }
    }

    private suspend fun withPlayback(
        radio: ControlledRadio,
        repository: StationRepository,
        diagnostics: PlaybackOutputEvidence,
        artwork: StationArtworkStore? = null,
        favorites: FavoritesRepository? = null,
        run: suspend (ActivityScenario<MainActivity>, List<ExoPlayerPlaybackEngine>) -> Unit,
    ) {
        val engines = mutableListOf<ExoPlayerPlaybackEngine>()
        main {
            app.stationRepositoryForTest = repository
            app.stationArtworkForTest = artwork
            app.favoritesRepositoryForTest = favorites
            app.engineForTest = {
                val policy = StreamNetworkPolicy()
                ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also {
                    it.addDiagnostics(diagnostics)
                    engines.add(it)
                }
            }
        }
        try {
            shell("cmd statusbar collapse")
            ActivityScenario.launch(MainActivity::class.java).use { run(it, engines) }
        } finally {
            main {
                app.stationRepositoryForTest = null
                app.stationArtworkForTest = null
                app.favoritesRepositoryForTest = null
                app.engineForTest = null
                app.stopService(Intent(app, PlaybackSessionService::class.java))
            }
            awaitCondition { main { engines.all { it.state.value.failure?.kind == PlaybackFailure.Kind.Released } } }
        }
    }

    private suspend fun awaitEngine(engines: List<ExoPlayerPlaybackEngine>, id: String, phase: PlaybackPhase) {
        awaitCondition { main { engines.lastOrNull()?.state?.value?.let { it.station?.id == id && it.phase == phase } == true } }
    }

    private fun notifications() = app.getSystemService(NotificationManager::class.java).activeNotifications
    private fun orientation(scenario: ActivityScenario<MainActivity>): Int {
        var observed = Configuration.ORIENTATION_UNDEFINED
        scenario.onActivity { observed = it.resources.configuration.orientation }
        return observed
    }

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
        .bufferedReader().use { it.readText() }

    private fun clickRowControl(station: String, control: String) {
        ui.await {
            val nodes = ui.nodes().toList()
            val label = nodes.firstOrNull { it.text?.toString() == station } ?: return@await false
            val bounds = android.graphics.Rect().also(label::getBoundsInScreen)
            val candidate = nodes.firstOrNull {
                it.isEnabled && it.contentDescription?.toString() == control &&
                    android.graphics.Rect().also(it::getBoundsInScreen).let { rect ->
                        rect.top <= bounds.centerY() && rect.bottom >= bounds.centerY()
                    }
            }
            candidate?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    private fun toneResponse(
        aac: Boolean,
        delayMs: Long = 0,
        title: String? = null,
        copies: Int = 16,
        icyTitles: Map<Int, String> = emptyMap(),
        icyInterval: Int = 8_192,
    ): MockResponse {
        val audio = instrumentation.context.assets.open(if (aac) "radio-tone.aac" else "radio-tone.mp3")
            .use { it.readBytes() }
        val response = MockResponse.Builder().addHeader("Content-Type", if (aac) "audio/aac" else "audio/mpeg")
        val body = Buffer()
        if (title == null && icyTitles.isEmpty()) repeat(copies) { body.write(audio) } else {
            val interval = if (icyTitles.isEmpty()) 2_048 else icyInterval
            val bytes = ByteArray(audio.size * copies) { audio[it % audio.size] }
            var start = 0
            while (start + interval <= bytes.size) {
                body.write(bytes, start, interval)
                val current = if (icyTitles.isEmpty() && start == 0) title else icyTitles[start / interval]
                if (current == null) body.writeByte(0) else {
                    val metadata = "StreamTitle='$current';".encodeToByteArray()
                    val units = (metadata.size + 15) / 16
                    body.writeByte(units).write(metadata.copyOf(units * 16))
                }
                start += interval
            }
            body.write(bytes, start, bytes.size - start)
            response.addHeader("icy-metaint", interval.toString())
            if (icyTitles.isNotEmpty()) response.addHeader("icy-name", "Studio broadcast")
                .addHeader("icy-genre", "news").addHeader("icy-br", "128")
        }
        return response.body(body).bodyDelay(delayMs, TimeUnit.MILLISECONDS)
            .throttleBody(4_096, 170, TimeUnit.MILLISECONDS).build()
    }

    private val evidenceEnabled get() = InstrumentationRegistry.getArguments().getString("playbackEvidence") == "true"
    private val nowEvidenceEnabled get() = InstrumentationRegistry.getArguments().getString("nowPlayingEvidence") == "true"

    private fun captureNow(name: String) {
        if (nowEvidenceEnabled) ui.capture(name, "stage-1g")
    }

    private fun clickPlayerControl(label: String) {
        refreshPlayerViewport()
        if (ui.nodes().none { it.contentDescription == label && it.isEnabled }) ui.scrollForward()
        refreshPlayerViewport()
        ui.click(label)
    }

    private fun hasArtworkColor(color: Int): Boolean {
        val image = automation.takeScreenshot() ?: return false
        return try {
            (image.height / 4 until image.height * 3 / 4 step 4).any { image.getPixel(image.width / 2, it) == color }
        } finally {
            image.recycle()
        }
    }

    @Suppress("DEPRECATION")
    private fun notificationTitle(): String? {
        val token = notifications().firstNotNullOfOrNull {
            it.notification.extras.getParcelable<android.media.session.MediaSession.Token>(
                android.app.Notification.EXTRA_MEDIA_SESSION,
            )
        } ?: return null
        return android.media.session.MediaController(app, token).metadata
            ?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
    }

    private fun capture(name: String) {
        if (evidenceEnabled) ui.capture(name, "stage-1f5b")
    }

    private fun evidence(message: String) {
        if (evidenceEnabled) Log.i("TuneScapePlaybackUi", message)
    }

    private fun resources() = "pss_kib=${Debug.getPss()} fds=${File("/proc/self/fd").list()?.size}" +
        " threads=${File("/proc/self/task").list()?.size}"

    private fun playbackOwner(scenario: ActivityScenario<MainActivity>): PlaybackViewModel {
        lateinit var owner: PlaybackViewModel
        scenario.onActivity { owner = ViewModelProvider.create(it)[PlaybackViewModel::class] }
        return owner
    }

    private fun stressSample(
        phase: String,
        requests: Int,
        finished: Int,
        playback: PlaybackOutputEvidence,
        artwork: StationArtworkStore,
    ) {
        Log.i("TuneScapeNowStress", "phase=$phase ${resources()} stream_requests=$requests stream_finished=$finished" +
            " advancing=${playback.advancing.get()} rendered=${playback.rendered.get() + playback.currentRendered}" +
            " artwork_requests=${artwork.stats().requests} artwork_cancelled=${artwork.stats().queue.cancelled}")
    }

    private suspend fun awaitCondition(condition: suspend () -> Boolean) = withTimeout(12_000) {
        while (!condition()) delay(50)
    }

    private suspend fun <T> main(block: () -> T) = withContext(Dispatchers.Main) { block() }

    private class CatalogFixture(
        private val popular: List<RadioStation>,
        private val search: List<RadioStation>,
        private val next: List<RadioStation> = emptyList(),
    ) : FixtureStationRepository {
        val popularOffsets = java.util.concurrent.CopyOnWriteArrayList<Int>()
        override suspend fun getPopularStations(limit: Int, offset: Int): List<RadioStation> {
            popularOffsets += offset
            return if (offset == 0) popular else next
        }
        override suspend fun searchStations(query: String, limit: Int, offset: Int) = search
        override suspend fun getCountries() = listOf(Country("PL", "Poland"))
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = search
        override suspend fun getTags() = listOf(StationTag("jazz"))
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = search
    }
}

internal fun refreshPlayerViewport() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
    }
}

internal fun openNowPlaying(ui: SearchUiDriver) {
    ui.await {
        refreshPlayerViewport()
        ui.nodes().firstOrNull { node -> node.isEnabled && node.actionList.any {
            it.id == AccessibilityNodeInfo.ACTION_CLICK && it.label == "Open Now Playing"
        } }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }
    refreshPlayerViewport()
    ui.text("Now Playing")
}

@OptIn(markerClass = [UnstableApi::class])
internal class PlaybackOutputEvidence : AnalyticsListener {
    val advancing = AtomicInteger()
    val rendered = AtomicInteger()
    @Volatile private var currentCounters: DecoderCounters? = null
    val currentRendered: Int get() = currentCounters?.let { it.ensureUpdated(); it.renderedOutputBufferCount } ?: 0
    @Volatile var format: String? = null
        private set

    override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
        advancing.incrementAndGet()
    }

    override fun onAudioEnabled(eventTime: AnalyticsListener.EventTime, decoderCounters: DecoderCounters) {
        currentCounters = decoderCounters
    }

    override fun onAudioInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
    ) {
        this.format = format.sampleMimeType
    }

    override fun onAudioDisabled(eventTime: AnalyticsListener.EventTime, counters: DecoderCounters) {
        counters.ensureUpdated()
        if (currentCounters === counters) currentCounters = null
        rendered.addAndGet(counters.renderedOutputBufferCount)
    }
}
