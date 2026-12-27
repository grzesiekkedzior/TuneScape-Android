package io.github.grzesiekkedzior.tunescape.playback

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.Process
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.favorites.FAVORITES_DATABASE_NAME
import io.github.grzesiekkedzior.tunescape.data.favorites.SqliteFavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.remote.CatalogSocketFixture
import io.github.grzesiekkedzior.tunescape.data.remote.MIRROR_A
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

@OptIn(markerClass = [UnstableApi::class])
class FavoritesPlaybackAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = SearchUiDriver()
    private val app = ui.app
    private val evidence get() = InstrumentationRegistry.getArguments().getString("favoritesEvidence") == "true"

    @Test
    fun heartsShareCommittedStateAndSavedPlaybackSurvivesCatalogFailuresAndFavoriteRemoval() = runBlocking {
        withStorage { directory, favorites ->
            ControlledRadio().use { radio ->
                CatalogSocketFixture().use { catalog ->
                    val stream = radio.server()
                    stream.enqueue(toneResponse())
                    stream.enqueue(toneResponse())
                    val mirror = catalog.server(MIRROR_A)
                    mirror.enqueue(MockResponse(code = 502))
                    mirror.enqueue(MockResponse(code = 503))
                    val marker = UUID.randomUUID().toString()
                    val first = RadioStation("favorite-first", "Studio One", radio.url(stream, marker),
                        faviconUrl = "https://artwork.fixture.example/studio.png", tags = listOf("rock"), codec = "MP3")
                    val second = RadioStation("favorite-second", "Studio Two", radio.url(stream, "two"),
                        faviconUrl = "http://artwork.fixture.example/blocked.png", codec = "MP3")
                    val artworkBytes = artworkFixture(192, 192, Color.CYAN, transparent = true)
                    val artwork = StationArtworkStore(File(directory, "artwork"), fetch = { _, request, bytes ->
                        request()
                        bytes(artworkBytes.size.toLong())
                        EncodedArtwork(artworkBytes, "image/png")
                    })
                    val local = FavoriteCatalog(listOf(first, second))
                    val remote = catalog.repository(catalog.api(MIRROR_A))
                    val outageAttempts = AtomicInteger()
                    val sendRetry = CompletableDeferred<Unit>()
                    val repository = object : StationRepository by local {
                        override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
                            if (query != StationQuery.ByName("outage")) return local.getStationPage(query, limit, offset)
                            if (outageAttempts.incrementAndGet() == 2) sendRetry.await()
                            return remote.getStationPage(query, limit, offset)
                        }
                    }
                    var engine: ExoPlayerPlaybackEngine? = null
                    val output = PlaybackOutputEvidence()
                    app.stationRepositoryForTest = repository
                    app.stationArtworkForTest = artwork
                    app.engineForTest = {
                        check(engine == null)
                        val policy = StreamNetworkPolicy()
                        ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also {
                            it.addDiagnostics(output, muted = true)
                            engine = it
                        }
                    }
                    try {
                        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                            ui.text(first.name)
                            capture("01-popular-before")
                            val add = requireNotNull(awaitRow(first.name, "Add to favorites"))
                            assertTrue(add.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                            add.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                            await { favorites.state.value.collection.ids == setOf(first.id) }
                            ui.await { rowAction(first.name, "Remove from favorites") != null }
                            capture("02-popular-saved")
                            assertEquals(0, stream.requestCount)

                            ui.replace("studio")
                            ui.text("Search results")
                            assertNotNull(awaitRow(first.name, "Remove from favorites"))
                            clickRow(second.name, "Add to favorites")
                            await { favorites.state.value.collection.ids == setOf(first.id, second.id) }
                            assertEquals(listOf(second.id, first.id), favorites.state.value.collection.stations.map { it.id })
                            ui.click("Favorites")
                            ui.text(first.name)
                            ui.text(second.name)
                            capture("03-favorites-list")
                            capture("08-artwork-fallback")
                            assertEquals(0, stream.requestCount)

                            ui.click("Discover")
                            ui.replace("outage")
                            repeat(2) { index ->
                                ui.text("The station directory is temporarily unavailable.")
                                assertEquals(index + 1, mirror.requestCount)
                                ui.click("Favorites")
                                ui.text(first.name)
                                ui.text(second.name)
                                capture("10-catalog-unavailable")
                                if (index == 0) {
                                    clickRow(first.name, "Play")
                                    await { main { engine?.state?.value?.phase == PlaybackPhase.Playing } }
                                    ui.text("Now playing · LIVE")
                                    capture("04-favorites-playing")
                                }
                                assertEquals(1, stream.requestCount)
                                assertTrue(radio.finished.isEmpty())
                                if (index == 0) {
                                    ui.click("Discover")
                                    ui.click("Retry")
                                    ui.text("Searching stations…")
                                    sendRetry.complete(Unit)
                                }
                            }

                            clickRow(first.name, "Remove from favorites")
                            await { favorites.state.value.collection.ids == setOf(second.id) }
                            ui.await { rowAction(first.name, "Remove from favorites") == null }
                            ui.text("Now playing · LIVE")
                            openNowPlaying(ui)
                            assertTrue(ui.visible(first.name))
                            assertEquals(1, stream.requestCount)
                            assertTrue(radio.finished.isEmpty())
                            verifyPrivateSelection(first, requireNotNull(main { engine?.state?.value }))
                            recreateWhilePlaying()
                            ui.awaitFullNowPlaying()
                            if (evidence) rotate(scenario)
                            ui.click("Add to favorites")
                            await { favorites.state.value.collection.ids == setOf(first.id, second.id) }
                            ui.await { ui.nodes().any { it.isEnabled && it.contentDescription == "Remove from favorites" } }
                            capture("05-now-playing-saved")
                            ui.click("Remove from favorites")
                            await { favorites.state.value.collection.ids == setOf(second.id) }
                            assertEquals(1, stream.requestCount)
                            assertTrue(radio.finished.isEmpty())
                            await { main { engine?.state?.value?.phase == PlaybackPhase.Playing } }
                            await { output.currentRendered > 0 }

                            ui.click("Stop")
                            ui.text("Favorites")
                            await { notifications().isEmpty() && radio.finished.isNotEmpty() }
                            await { output.rendered.get() > 0 }
                            clickRow(second.name, "Remove from favorites")
                            ui.text("No favorite stations yet.")
                            capture("07-empty")
                            assertEquals(0, favorites.state.value.collection.ids.size)
                            // Stop can retire the service. Allow a fresh owner for this independent selection.
                            main { engine = null }
                            ui.click("History")
                            ui.text(first.name)
                            clickRow(first.name, "Add to favorites")
                            await { favorites.state.value.collection.ids == setOf(first.id) }
                            clickRow(first.name, "Play")
                            await { main { engine?.state?.value?.phase == PlaybackPhase.Playing } }
                            assertEquals(2, stream.requestCount)
                            ui.text("Now playing \u00b7 LIVE")
                            ui.click("Clear history")
                            ui.text("Clear listening history?")
                            ui.click("Clear history")
                            ui.text("Stations will appear here once playback starts.")
                            assertEquals(PlaybackPhase.Playing, main { engine?.state?.value?.phase })
                            assertEquals(setOf(first.id), favorites.state.value.collection.ids)
                            ui.click("Stop")
                            await { notifications().isEmpty() }
                            assertFalse(shell("logcat -d --pid ${Process.myPid()}").contains(first.streamUrl))
                        }
                    } finally {
                        app.engineForTest = null
                        app.stationRepositoryForTest = null
                        app.stationArtworkForTest = null
                        app.stopService(Intent(app, PlaybackSessionService::class.java))
                    }
                }
            }
        }
    }

    @Test
    fun unavailableStorageShowsRetryAndKeepsTheCorruptFile() = runBlocking {
        withStorage { directory, _ ->
            val corrupt = byteArrayOf(44, 27, 16, 8)
            val file = File(directory, FAVORITES_DATABASE_NAME)
            withContext(Dispatchers.IO) { file.writeBytes(corrupt) }
            ActivityScenario.launch(MainActivity::class.java).use {
                ui.click("Favorites")
                ui.text("Could not load favorites.")
                assertFalse(ui.visible("No favorite stations yet."))
                ui.click("Retry")
                ui.text("Could not load favorites.")
                capture("09-storage-error")
                assertArrayEquals(corrupt, withContext(Dispatchers.IO) { file.readBytes() })
            }
        }
    }

    private suspend fun verifyPrivateSelection(station: RadioStation, snapshot: PlaybackState) {
        val revision = requireNotNull(snapshot.selectionRevision)
        val owner = main {
            MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackSessionService::class.java)))
                .buildAsync()
        }
        try {
            val controller = owner.get(8, TimeUnit.SECONDS)
            val stale = main {
                assertNull(controller.currentMediaItem?.localConfiguration)
                assertFalse(controller.sessionExtras.containsKey("stream"))
                assertNull(controller.sessionExtras.getString("stream"))
                assertFalse(controller.mediaMetadata.toString().contains(station.streamUrl))
                controller.sendCustomCommand(
                    PlaybackSessionProtocol.saveFavorite,
                    PlaybackSessionProtocol.encodeFavoriteSelection(FavoriteSelection(station.id, revision + 1)),
                )
            }
            assertTrue(stale.get(4, TimeUnit.SECONDS).resultCode < 0)
            val injected = main {
                controller.sendCustomCommand(
                    PlaybackSessionProtocol.saveFavorite,
                    PlaybackSessionProtocol.encodeFavoriteSelection(FavoriteSelection(station.id, revision)).apply {
                        putString("stream", station.streamUrl)
                    },
                )
            }
            assertTrue(injected.get(4, TimeUnit.SECONDS).resultCode < 0)
            assertFalse(station.id in app.favoritesRepository.state.value.collection.ids)
        } finally {
            main { MediaController.releaseFuture(owner) }
        }
    }

    private suspend fun withStorage(action: suspend (File, SqliteFavoritesRepository) -> Unit) {
        val directory = withContext(Dispatchers.IO) {
            File(app.noBackupFilesDir, "favorites-ui-${UUID.randomUUID()}").apply { check(mkdir()) }
        }
        val favorites = SqliteFavoritesRepository(app, databaseFile = { File(directory, FAVORITES_DATABASE_NAME) })
        app.favoritesRepositoryForTest = favorites
        try {
            action(directory, favorites)
        } finally {
            app.favoritesRepositoryForTest = null
            favorites.close()
            withContext(Dispatchers.IO) { check(directory.deleteRecursively()) }
        }
    }

    private fun clickRow(station: String, description: String) {
        ui.await { rowAction(station, description)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true }
    }

    private fun awaitRow(station: String, description: String): AccessibilityNodeInfo? {
        ui.await { rowAction(station, description) != null }
        return rowAction(station, description)
    }

    private fun rowAction(station: String, description: String): AccessibilityNodeInfo? {
        refreshPlayerViewport()
        val nodes = ui.nodes().toList()
        val label = nodes.firstOrNull { it.text?.toString() == station } ?: return null
        val y = Rect().also(label::getBoundsInScreen).centerY()
        return nodes.firstOrNull { node ->
            node.contentDescription?.toString() == description && node.isEnabled &&
                Rect().also(node::getBoundsInScreen).let { y in it.top..it.bottom }
        }
    }

    private suspend fun rotate(scenario: ActivityScenario<MainActivity>) {
        var orientation = Configuration.ORIENTATION_UNDEFINED
        try {
            shell("wm user-rotation lock 1")
            await {
                scenario.onActivity { orientation = it.resources.configuration.orientation }
                orientation == Configuration.ORIENTATION_LANDSCAPE
            }
            ui.awaitFullNowPlaying()
        } finally {
            shell("wm user-rotation lock 0")
        }
        await {
            scenario.onActivity { orientation = it.resources.configuration.orientation }
            orientation == Configuration.ORIENTATION_PORTRAIT
        }
    }

    private fun toneResponse(): MockResponse {
        val audio = instrumentation.context.assets.open("radio-tone.mp3").use { it.readBytes() }
        val buffer = Buffer().apply { repeat(40) { write(audio) } }
        return MockResponse.Builder().addHeader("Content-Type", "audio/mpeg").body(buffer)
            .throttleBody(4096, 170, TimeUnit.MILLISECONDS).build()
    }

    private fun capture(name: String) {
        if (evidence) ui.capture(name, "stage-1h")
    }

    private fun notifications() = app.getSystemService(NotificationManager::class.java).activeNotifications

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }

    private suspend fun await(condition: suspend () -> Boolean) = withTimeout(12_000) {
        while (!condition()) delay(45)
    }

    private suspend fun <T> main(action: () -> T) = withContext(Dispatchers.Main) { action() }

    private class FavoriteCatalog(private val stations: List<RadioStation>) : FixtureStationRepository {
        override suspend fun getPopularStations(limit: Int, offset: Int) = stations
        override suspend fun searchStations(query: String, limit: Int, offset: Int) = stations
        override suspend fun getCountries() = listOf(Country("PL", "Poland"))
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = stations
        override suspend fun getTags() = listOf(StationTag("rock"))
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = stations
    }
}
