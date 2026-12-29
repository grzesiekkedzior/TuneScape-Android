package io.github.grzesiekkedzior.tunescape.playback

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import io.github.grzesiekkedzior.tunescape.ui.reveal
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.NavigationState
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in public samples use the ordinary host, stream and authorization policies. */
@OptIn(markerClass = [UnstableApi::class])
class PublicCatalogPlaybackProbe {
    @Test
    fun observesBoundedProductionPlaybackFromCurrentPublicCatalog() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("publicPlayback") == "true")
        val aacOnly = InstrumentationRegistry.getArguments().getString("playbackSample") == "aac"
        val nowPlaying = InstrumentationRegistry.getArguments().getString("nowPlayingEvidence") == "true"
        val ui = SearchUiDriver()
        val app = ui.app
        val automation = instrumentation.uiAutomation
        val catalog = app.productionCatalog()
        val popular = CompletableDeferred<StationPage>()
        val search = CompletableDeferred<StationPage>()
        val aacSearch = CompletableDeferred<StationPage>()
        val audio = PlaybackOutputEvidence()
        val engines = mutableListOf<ExoPlayerPlaybackEngine>()
        val sampled = mutableSetOf<String>()
        val successful = mutableSetOf<String>()
        var current: RadioStation? = null
        app.stationRepositoryForTest = object : StationRepository by catalog {
            override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
                val observation = when {
                    offset != 0 -> null
                    query == StationQuery.Popular -> popular
                    query == StationQuery.ByName("radio") -> search
                    query == StationQuery.ByName("aac") -> aacSearch
                    else -> null
                }
                return try {
                    catalog.getStationPage(query, limit, offset).also { observation?.complete(it) }
                } catch (failure: Exception) {
                    observation?.completeExceptionally(failure)
                    throw failure
                }
            }
        }
        app.engineForTest = {
            ExoPlayerPlaybackEngine(app).also {
                it.addDiagnostics(audio)
                engines.add(it)
            }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val opening = withTimeout(24_000) { popular.await() }.stations
                ui.await { opening.take(6).any { ui.visible(it.name) } }
                check(withContext(Dispatchers.Main) { engines.isEmpty() })
                log("startup=idle playback_owners=0")

                suspend fun play(rows: List<RadioStation>, label: String, matches: (RadioStation) -> Boolean) {
                    if (nowPlaying) refreshPlayerViewport()
                    val eligible = rows.take(28).filter { it.id !in sampled && matches(it) }
                    val station = eligible.firstOrNull { ui.visible(it.name) } ?: eligible.firstOrNull()
                    if (station == null) {
                        log("sample=$label result=no_candidate_in_bounded_window")
                        return
                    }
                    sampled.add(station.id)
                    val previous = audio.advancing.get()
                    var useVisibleRow = !aacOnly || nowPlaying
                    if (useVisibleRow) {
                        try {
                            reveal(ui, station.name, rows.map(RadioStation::name), maximumScrolls = 16)
                        } catch (_: IllegalStateException) {
                            log("sample=$label id=${station.id} result=row_not_observed")
                            if (!aacOnly) return
                            useVisibleRow = false
                        }
                    }
                    val started = SystemClock.elapsedRealtime()
                    if (!useVisibleRow) {
                        // Keep the production presentation and session command path when a
                        // public row title is unavailable to the viewport driver.
                        scenario.onActivity { ViewModelProvider.create(it)[PlaybackViewModel::class].play(station) }
                    } else clickRow(ui, station.name)
                    val result = withTimeoutOrNull(16_500) { observe(engines, station.id) } ?: run {
                        log("sample=$label id=${station.id} result=observation_timeout")
                        current = null
                        return
                    }
                    log("sample=$label id=${station.id} scheme=${station.streamUrl.substringBefore(':')}" +
                        " catalog_codec=${station.codec} result=${result.phase} transport=${result.transport}" +
                        " failure=${result.failure?.kind} status=${result.failure?.httpStatus}" +
                        " mime=${audio.format} advancing_delta=${audio.advancing.get() - previous}" +
                        " play_ms=${SystemClock.elapsedRealtime() - started} selection=${if (useVisibleRow) "row" else "viewmodel"}")
                    if (result.phase == PlaybackPhase.Playing && audio.advancing.get() > previous &&
                        (label != "aac" || audio.format == "audio/mp4a-latm")
                    ) {
                        successful.add(label)
                        current = station
                        val folder = if (nowPlaying) "stage-1g-public" else "stage-1f5b"
                        ui.capture("live-$label", folder)
                        if (nowPlaying) {
                            val origin = destination(scenario)
                            openNowPlaying(ui)
                            ui.text(station.name)
                            val deadline = SystemClock.elapsedRealtime() + 6_000
                            var observedTitle: String? = null
                            var changes = 0
                            do {
                                val title = currentState(engines)?.metadata?.title
                                refreshPlayerViewport()
                                if (title != null && ui.visible(title) && title != observedTitle) {
                                    if (observedTitle != null) changes++
                                    observedTitle = title
                                }
                                delay(120)
                            } while (SystemClock.elapsedRealtime() < deadline)
                            ui.capture("now-playing-$label", folder)
                            val notification = app.getSystemService(android.app.NotificationManager::class.java)
                                .activeNotifications.isNotEmpty()
                            ui.click("Close Now Playing")
                            ui.await {
                                refreshPlayerViewport()
                                !ui.fullNowPlayingVisible() && destination(scenario) == origin
                            }
                            val titleOnReturn = currentState(engines)?.metadata?.title
                            val miniMetadata = titleOnReturn != null && ui.nodes().any {
                                it.text?.toString()?.endsWith(" · $titleOnReturn") == true
                            }
                            check(observe(engines, station.id).phase == PlaybackPhase.Playing)
                            log("sample=$label now_playing=true ui_metadata=${observedTitle != null}" +
                                " visible_metadata_changes=$changes mini_metadata=$miniMetadata" +
                                " notification=$notification origin_restored=true")
                        }
                    } else {
                        current = null
                    }
                }
                if (!aacOnly) {
                    play(opening, "https-mp3") { it.streamUrl.startsWith("https://") && it.codec == "MP3" }
                    ui.replace("radio")
                    val results = withTimeout(24_000) { search.await() }.stations
                    current?.let { active ->
                        check(observe(engines, active.id).phase == PlaybackPhase.Playing)
                        log("search_preserved_playback=true")
                    }
                    play(results, "http-mp3") { it.streamUrl.startsWith("http://") && it.codec == "MP3" }
                }
                ui.replace("aac")
                val aacRows = try {
                    withTimeoutOrNull(24_000) { aacSearch.await() }?.stations.orEmpty()
                } catch (failure: Exception) {
                    if (failure is CancellationException) throw failure
                    log("sample=aac result=catalog_unavailable")
                    emptyList()
                }
                if (aacRows.isNotEmpty()) {
                    repeat(if (aacOnly) 2 else 1) {
                        if ("aac" !in successful) play(aacRows, "aac") {
                            it.codec in setOf("AAC", "AAC-LC") && (!nowPlaying || it.streamUrl.startsWith("https://"))
                        }
                    }
                }
                current?.let { active ->
                    ui.click("Settings")
                    if (nowPlaying) {
                        openNowPlaying(ui)
                        if (ui.nodes().none { it.contentDescription == "Pause" && it.isEnabled }) ui.scrollForward()
                    }
                    ui.click("Pause")
                    withTimeout(8_000) {
                        while (currentState(engines)?.phase != PlaybackPhase.Paused) delay(50)
                    }
                    val previous = audio.advancing.get()
                    ui.click("Resume")
                    check(observe(engines, active.id).phase == PlaybackPhase.Playing)
                    check(audio.advancing.get() > previous)
                    check(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME))
                    check(observe(engines, active.id).phase == PlaybackPhase.Playing)
                    ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(
                        "am start -f 0x24000000 -n ${app.packageName}/.MainActivity",
                    )).use { it.readBytes() }
                    ui.await { ui.nodes().any { it.contentDescription?.toString() == "Pause" && it.isEnabled } }
                    ui.click("Stop")
                    if (nowPlaying) ui.text("GPL-3.0-only")
                    withTimeout(8_000) {
                        while (withContext(Dispatchers.Main) {
                            engines.any { it.state.value.phase != PlaybackPhase.Idle &&
                                it.state.value.failure?.kind != PlaybackFailure.Kind.Released }
                        }) delay(50)
                    }
                    if (nowPlaying) {
                        val notifications = app.getSystemService(android.app.NotificationManager::class.java)
                        withTimeout(8_000) {
                            while (notifications.activeNotifications.isNotEmpty()) delay(50)
                        }
                    }
                    log("pause=true resume=true background=true stop=true rendered_buffers=${audio.rendered.get()}" +
                        if (nowPlaying) " notification_removed=true" else "")
                }
                val expected = if (aacOnly) listOf("aac") else listOf("https-mp3", "http-mp3", "aac")
                check(successful.containsAll(expected)) {
                    "Incomplete public playback samples: " + successful.joinToString()
                }
            }
        } finally {
            app.stationRepositoryForTest = null
            app.engineForTest = null
            app.stopService(Intent(app, PlaybackSessionService::class.java))
        }
        Unit
    }

    private suspend fun observe(engines: List<ExoPlayerPlaybackEngine>, id: String): PlaybackState = withTimeout(17_000) {
        var snapshot = currentState(engines)
        while (snapshot?.station?.id != id || snapshot.phase !in setOf(PlaybackPhase.Playing, PlaybackPhase.Error)) {
            delay(60)
            snapshot = currentState(engines)
        }
        requireNotNull(snapshot)
    }

    private suspend fun currentState(engines: List<ExoPlayerPlaybackEngine>): PlaybackState? =
        withContext(Dispatchers.Main) { engines.lastOrNull()?.state?.value }

    private fun destination(scenario: ActivityScenario<MainActivity>): NavigationState {
        lateinit var state: NavigationState
        scenario.onActivity { state = ViewModelProvider.create(it)[AppViewModel::class].state.value }
        return state
    }

    private fun clickRow(ui: SearchUiDriver, name: String) {
        ui.await {
            val nodes = ui.nodes().toList()
            val label = nodes.firstOrNull { it.text?.toString() == name } ?: return@await false
            val y = Rect().also(label::getBoundsInScreen).centerY()
            nodes.firstOrNull {
                it.contentDescription?.toString() == "Play" && it.isEnabled &&
                    Rect().also(it::getBoundsInScreen).let { rect -> y in rect.top..rect.bottom }
            }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    private fun log(message: String) { Log.i("TuneScapePublicPlayback", message) }

}
