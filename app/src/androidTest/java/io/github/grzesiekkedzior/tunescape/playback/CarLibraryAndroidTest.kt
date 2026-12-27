package io.github.grzesiekkedzior.tunescape.playback

import android.app.Notification
import android.app.NotificationManager
import android.app.SearchManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.media.browse.MediaBrowser as PlatformBrowser
import android.media.session.MediaController as PlatformController
import android.media.session.MediaSession as PlatformSession
import android.media.session.PlaybackState as PlatformPlaybackState
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.ResultReceiver
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.util.concurrent.ListenableFuture
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.data.artwork.EncodedArtwork
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkFixture
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.data.favorites.SqliteFavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationTag
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

@OptIn(markerClass = [UnstableApi::class])
class CarLibraryAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
    private val component get() = ComponentName(app, PlaybackSessionService::class.java)

    @Test
    fun publicSearchIntentOnlyPrefillsValidatedStationNames() {
        for ((input, expected) in listOf("  Test Radio  " to "Test Radio", "https://example.invalid/" to "")) {
            val search = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .setPackage(app.packageName)
                .putExtra(SearchManager.QUERY, input)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ActivityScenario.launch<MainActivity>(search).use { scenario ->
                scenario.onActivity { activity ->
                    assertEquals(expected, ViewModelProvider(activity)[AppViewModel::class.java].state.value.query)
                    assertFalse(app.hasRetainedPlaybackSession)
                }
            }
        }
    }

    @Test
    fun coldBrowserCanBrowseWithoutAnActivityOrStartingAStream() = runBlocking {
        ControlledRadio().use { radio ->
            val owners = mutableListOf<ExoPlayerPlaybackEngine>()
            main {
                app.stationRepositoryForTest = Catalog(emptyList(), Country("PL", "Poland"))
                app.engineForTest = {
                    val policy = StreamNetworkPolicy()
                    ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also(owners::add)
                }
            }
            try {
                val client = browser()
                try {
                    assertEquals(4, children(client, CarLibraryPolicy.ROOT).size)
                    assertTrue(children(client, CarLibraryPolicy.FAVORITES).isEmpty())
                    assertTrue(children(client, CarLibraryPolicy.POPULAR).isEmpty())
                    assertEquals(PlaybackPhase.Idle, main { owners.single().state.value.phase })
                    assertTrue(radio.started.isEmpty())
                } finally { main(client::release) }
                awaitCondition { main { owners.single().state.value.failure?.kind == PlaybackFailure.Kind.Released } }
            } finally {
                main {
                    app.engineForTest = null
                    app.stationRepositoryForTest = null
                }
            }
        }
    }

    @Test
    fun browserHlsRecordsOnlyRenderedStationAndStopsAtPhoneDeadline() = runBlocking<Unit> {
        fixture { fixture ->
            val browser = browser()
            try {
                app.history.clear().join()
                val items = children(browser, CarLibraryPolicy.POPULAR)
                val playlist = "#EXTM3U\n#EXT-X-TARGETDURATION:3\n#EXTINF:3,\npart.aac\n#EXT-X-ENDLIST\n"
                fun manifest() = MockResponse.Builder().body(playlist).build()
                fixture.secondServer.enqueue(manifest())
                fixture.secondServer.enqueue(MockResponse(code = 404))
                main { browser.setMediaItem(items[1]); browser.prepare(); browser.play() }
                fixture.await(fixture.second.id, PlaybackPhase.Error)
                app.history.load().join()
                assertTrue(app.history.state.value.stations.isEmpty())

                fixture.firstServer.enqueue(manifest())
                fixture.firstServer.enqueue(MockResponse.Builder()
                    .body(Buffer().write(progressiveAsset("radio-tone.aac"))).build())
                main {
                    requireNotNull(app.serviceTimer).start(5)
                    browser.setMediaItem(items.first())
                    browser.prepare()
                    browser.play()
                }
                fixture.await(fixture.first.id, PlaybackPhase.Playing)
                withTimeout(5_000) {
                    app.history.state.first { it.stations.map { station -> station.id } == listOf(fixture.first.id) }
                }
                main {
                    app.timerElapsed = requireNotNull(app.sleepDeadline.value).elapsedMillis
                    requireNotNull(app.serviceTimer).expireIfDue()
                }
                fixture.await(null, PlaybackPhase.Idle)
                awaitCondition { main { !browser.isPlaying && browser.currentMediaItem == null } }
            } finally {
                main { app.timerElapsed = null; browser.release() }
            }
        }
    }

    @Test
    fun browserPlaybackSharesPhoneDeadlineAndExplicitStopDisarmsIt() = runBlocking<Unit> {
        fixture { fixture ->
            val browser = browser()
            try {
                val item = children(browser, CarLibraryPolicy.POPULAR).first()
                app.history.clear().join()
                repeat(2) { fixture.firstServer.enqueue(tone()) }
                main {
                    requireNotNull(app.serviceTimer).start(5)
                    browser.setMediaItem(item)
                    browser.prepare()
                    browser.play()
                }
                fixture.await(fixture.first.id, PlaybackPhase.Playing)
                withTimeout(5_000) {
                    app.history.state.first { it.stations.firstOrNull()?.id == fixture.first.id }
                }
                app.history.clear().join()
                val end = requireNotNull(app.sleepDeadline.value)
                main(browser::pause)
                fixture.await(fixture.first.id, PlaybackPhase.Paused)
                assertEquals(end, app.sleepDeadline.value)
                main(browser::play)
                fixture.await(fixture.first.id, PlaybackPhase.Playing)
                app.history.load().join()
                assertTrue(app.history.state.value.stations.isEmpty())
                main {
                    app.timerElapsed = end.elapsedMillis
                    requireNotNull(app.serviceTimer).expireIfDue()
                    app.timerElapsed = null
                }
                fixture.await(null, PlaybackPhase.Idle)
                awaitCondition { main { !browser.isPlaying && browser.currentMediaItem == null } }
                assertNull(app.sleepDeadline.value)
                main { requireNotNull(app.serviceTimer).start(15) }
                fixture.secondServer.enqueue(tone())
                val next = children(browser, CarLibraryPolicy.POPULAR)[1]
                main { browser.setMediaItem(next); browser.prepare(); browser.play() }
                fixture.await(fixture.second.id, PlaybackPhase.Playing)
                main(browser::stop)
                fixture.await(null, PlaybackPhase.Idle)
                assertNull(app.sleepDeadline.value)
            } finally {
                main { app.timerElapsed = null; browser.release() }
            }
        }
    }

    @Test
    fun modernLibraryBrowsingFavoritesSearchAndTransportShareOneOwner() = runBlocking {
        val live = "Radio 🎶 ".repeat(40)
        assertEquals(sanitizeIcyTitle(live), safeCarText(live))
        assertNull(safeCarText("Live https://private.invalid/marker"))
        assertNull(safeCarText("https:/\u202e/private.invalid/marker"))
        fixture { fixture ->
            val notifications = AtomicInteger()
            val browser = browser(object : MediaBrowser.Listener {
                override fun onChildrenChanged(browser: MediaBrowser, parentId: String, itemCount: Int, params: LibraryParams?) {
                    if (parentId == CarLibraryPolicy.FAVORITES) notifications.incrementAndGet()
                }
            })
            try {
                assertEquals(CarLibraryPolicy.ROOT, result { browser.getLibraryRoot(null) }.mediaId)
                assertEquals(listOf(CarLibraryPolicy.FAVORITES, CarLibraryPolicy.POPULAR, CarLibraryPolicy.COUNTRIES,
                    CarLibraryPolicy.GENRES), children(browser, CarLibraryPolicy.ROOT).map(MediaItem::mediaId))
                assertTrue(children(browser, CarLibraryPolicy.FAVORITES).isEmpty())
                result { browser.subscribe(CarLibraryPolicy.FAVORITES, null) }
                val before = notifications.get()
                assertEquals(FavoriteResult.Applied, fixture.favorites.add(fixture.first))
                assertEquals(FavoriteResult.Applied, fixture.favorites.add(fixture.second))
                awaitCondition { notifications.get() > before }
                val saved = children(browser, CarLibraryPolicy.FAVORITES)
                assertEquals(listOf("Second Radio", "First Radio"), saved.map { it.mediaMetadata.title.toString() })
                val popular = children(browser, CarLibraryPolicy.POPULAR)
                assertEquals(2, popular.size)
                assertEquals(fixture.first.name, popular.first().mediaMetadata.title)
                assertEquals(popular.first().mediaId, saved.last().mediaId)
                assertEquals(popular.first(), result { browser.getItem(popular.first().mediaId) })
                val countries = children(browser, CarLibraryPolicy.COUNTRIES)
                assertEquals("country:PL", countries.single().mediaId)
                assertEquals(popular, children(browser, countries.single().mediaId))
                val genres = children(browser, CarLibraryPolicy.GENRES)
                assertEquals(11, genres.size)
                assertEquals(popular, children(browser, genres.first { it.mediaId == "genre:Rock" }.mediaId))
                result { browser.search("First Radio", null) }
                assertEquals(listOf(popular.first()), result { browser.getSearchResult("First Radio", 0, 100, null) })
                assertEquals(0, fixture.firstServer.requestCount)
                assertEquals(0, fixture.secondServer.requestCount)
                assertTrue(fixture.catalog.maxLimit.get() <= 50)
                popular.forEach(::assertSafeItem)
                assertFalse(main { browser.availableSessionCommands.contains(PlaybackSessionProtocol.selectStation) })
                assertFalse(main { browser.availableSessionCommands.contains(PlaybackSessionProtocol.saveFavorite) })
                assertFalse(main { browser.availableSessionCommands.contains(PlaybackSessionProtocol.stopSelection) })
                assertTrue(main { browser.sessionExtras.isEmpty })
                val forbidden = main { browser.sendCustomCommand(PlaybackSessionProtocol.selectStation,
                    PlaybackSessionProtocol.encodeSelection(fixture.first)) }.get(5, TimeUnit.SECONDS)
                assertTrue(forbidden.resultCode < 0)
                assertFalse(main { browser.availableCommands.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM) })
                assertFalse(main { browser.availableCommands.contains(Player.COMMAND_CHANGE_MEDIA_ITEMS) })

                fixture.firstServer.enqueue(tone("Car live title"))
                main { browser.setMediaItem(popular.first()); browser.prepare() }
                fixture.await(fixture.first.id, PlaybackPhase.Paused)
                assertEquals(0, fixture.firstServer.requestCount)
                main { browser.play() }
                fixture.await(fixture.first.id, PlaybackPhase.Playing)
                awaitCondition { fixture.output.currentRendered > 0 }
                assertEquals(1, fixture.firstServer.requestCount)
                assertEquals(fixture.first.id, fixture.phone.state.value.station?.id)
                awaitCondition { main { browser.currentMediaItem?.mediaId == popular.first().mediaId } }
                awaitCondition { main { browser.mediaMetadata.title.toString() == "Car live title" } }
                assertEquals(fixture.first.name, main { browser.mediaMetadata.artist.toString() })
                assertSafeItem(requireNotNull(main { browser.currentMediaItem }))
                assertEquals(C.TIME_UNSET, main { browser.duration })
                assertFalse(main { browser.isCurrentMediaItemSeekable })

                assertEquals(FavoriteResult.Applied, fixture.favorites.remove(fixture.first.id))
                assertEquals(listOf(fixture.second.name), children(browser, CarLibraryPolicy.FAVORITES).map { it.mediaMetadata.title.toString() })
                assertEquals(PlaybackPhase.Playing, fixture.phone.state.value.phase)
                main(browser::pause)
                fixture.await(fixture.first.id, PlaybackPhase.Paused)
                fixture.firstServer.enqueue(tone())
                main(browser::play)
                fixture.await(fixture.first.id, PlaybackPhase.Playing)
                assertEquals(2, fixture.firstServer.requestCount)
                fixture.secondServer.enqueue(tone())
                main { fixture.phone.play(fixture.second) }
                fixture.await(fixture.second.id, PlaybackPhase.Playing)
                awaitCondition { main { browser.currentMediaItem?.mediaId == saved.first().mediaId } }
                fixture.firstServer.enqueue(tone())
                main { browser.setMediaItem(popular.first()); browser.prepare(); browser.play() }
                fixture.await(fixture.first.id, PlaybackPhase.Playing)
                assertEquals(1, main { fixture.engines.size })
                main(browser::stop)
                fixture.await(null, PlaybackPhase.Idle)
            } finally { main(browser::release) }
        }
    }

    @Test
    fun legacyPlatformBrowserAndVoiceCommandsResolveOnlyTrustedStationReferences() = runBlocking {
        fixture { fixture ->
            val connected = CompletableDeferred<PlatformBrowser>()
            lateinit var browser: PlatformBrowser
            main {
                browser = PlatformBrowser(app, component, object : PlatformBrowser.ConnectionCallback() {
                    override fun onConnected() { connected.complete(browser) }
                    override fun onConnectionFailed() { connected.completeExceptionally(AssertionError("Legacy connection rejected")) }
                }, Bundle().apply { putBoolean(PlaybackSessionService.IN_APP_BROWSER_HINT, true) })
                browser.connect()
            }
            try {
                withTimeout(10_000) { connected.await() }
                assertEquals(CarLibraryPolicy.ROOT, main { browser.root })
                val roots = legacyChildren(browser, CarLibraryPolicy.ROOT)
                assertEquals(4, roots.size)
                assertTrue(roots.all { it.isBrowsable && !it.isPlayable })
                val stations = legacyChildren(browser, CarLibraryPolicy.POPULAR)
                assertEquals(2, stations.size)
                assertTrue(stations.all { it.isPlayable && !it.isBrowsable && it.description.mediaUri == null })
                val platform = main { PlatformController(app, browser.sessionToken) }
                // Media3 publishes the applicable half of play/pause for the current state.
                val selectionActions = PlatformPlaybackState.ACTION_STOP or PlatformPlaybackState.ACTION_PLAY_FROM_MEDIA_ID or
                    PlatformPlaybackState.ACTION_PLAY_FROM_SEARCH
                suspend fun verifyActions(transportAction: Long) {
                    val required = selectionActions or transportAction
                    awaitCondition { main { (platform.playbackState?.actions ?: 0L) and required == required } }
                    Log.i("TuneScapeCarProbe", "legacy_actions=${main { platform.playbackState?.actions }} required=$required")
                }
                verifyActions(PlatformPlaybackState.ACTION_PLAY)
                assertEquals(0L, main { (platform.playbackState?.actions ?: 0L) and PlatformPlaybackState.ACTION_SEEK_TO })
                val transport = main { platform.transportControls }
                fixture.firstServer.enqueue(tone())
                main { transport.playFromMediaId(stations.first().mediaId, Bundle.EMPTY) }
                fixture.await(fixture.first.id, PlaybackPhase.Playing)
                verifyActions(PlatformPlaybackState.ACTION_PAUSE)
                awaitCondition { fixture.output.currentRendered > 0 }
                fixture.secondServer.enqueue(tone())
                main { transport.playFromSearch("Second Radio", Bundle.EMPTY) }
                fixture.await(fixture.second.id, PlaybackPhase.Playing)
                assertEquals(1, fixture.firstServer.requestCount)
                assertEquals(1, fixture.secondServer.requestCount)
                fixture.catalog.delayed = true
                main { transport.playFromSearch("First Radio", Bundle.EMPTY) }
                withTimeout(5_000) { fixture.catalog.searchStarted.await() }
                // A more recent phone intent cancels the outstanding voice lookup.
                main { fixture.phone.play(fixture.second) }
                withTimeout(5_000) { fixture.catalog.searchCancelled.await() }
                fixture.catalog.searchRelease.complete(Unit)
                delay(300)
                assertEquals(fixture.second.id, fixture.phone.state.value.station?.id)
                assertEquals(1, fixture.firstServer.requestCount)
                main { transport.playFromUri(Uri.parse("https://arbitrary.invalid/extra"), Bundle.EMPTY) }
                delay(500)
                assertEquals(fixture.second.id, fixture.phone.state.value.station?.id)
                assertEquals(1, fixture.secondServer.requestCount)
                main(transport::stop)
                fixture.await(null, PlaybackPhase.Idle)
            } finally { main(browser::disconnect) }
        }
    }

    @Test
    fun favoritesRemainPlayableDuringCatalogFailureAndUnknownSelectionsAreRejected() = runBlocking {
        fixture { fixture ->
            assertEquals(FavoriteResult.Applied, fixture.favorites.add(fixture.first))
            val browser = browser()
            try {
                fixture.catalog.fail = true
                assertTrue(main { browser.getChildren(CarLibraryPolicy.POPULAR, 0, 50, null) }.get(8, TimeUnit.SECONDS).resultCode < 0)
                assertTrue(main { browser.getItem("station:" + "a".repeat(64)) }.get(8, TimeUnit.SECONDS).resultCode < 0)
                assertTrue(main { browser.getChildren("country:../../etc", 0, 50, null) }.get(8, TimeUnit.SECONDS).resultCode < 0)
                main { browser.setMediaItem(MediaItem.fromUri("https://unauthorized.invalid/stream")); browser.prepare() }
                delay(300)
                assertNull(fixture.phone.state.value.station)
                assertTrue(fixture.radio.started.isEmpty())
                fixture.firstServer.enqueue(tone())
                val item = children(browser, CarLibraryPolicy.FAVORITES).single()
                main { browser.setMediaItem(item); browser.prepare(); browser.play() }
                fixture.await(fixture.first.id, PlaybackPhase.Playing)
                awaitCondition { fixture.output.currentRendered > 0 }
                assertEquals(1, fixture.firstServer.requestCount)
                main(browser::stop)
                fixture.await(null, PlaybackPhase.Idle)
            } finally { main(browser::release) }
        }
    }

    @Test
    fun repeatedLibraryReconnectsRetainAudioAndRejectAnExternalUid() = runBlocking {
        fixture { fixture ->
            fixture.firstServer.enqueue(tone())
            main { fixture.phone.play(fixture.first) }
            fixture.await(fixture.first.id, PlaybackPhase.Playing)
            awaitCondition { fixture.output.currentRendered > 0 }
            val revision = fixture.phone.state.value.selectionRevision
            logPlaybackProbeResources("car-before", 1, 1)
            repeat(20) { index ->
                val browser = browser()
                try {
                    assertEquals(CarLibraryPolicy.ROOT, result { browser.getLibraryRoot(null) }.mediaId)
                    awaitCondition { main { browser.currentMediaItem?.mediaId == CarLibraryPolicy.stationId(fixture.first.id) } }
                    assertEquals(revision, fixture.phone.state.value.selectionRevision)
                    assertEquals(PlaybackPhase.Playing, fixture.phone.state.value.phase)
                } finally { main(browser::release) }
                if (index == 9) logPlaybackProbeResources("car-during", main { fixture.engines.size }, 1)
            }
            val token = withTimeout(10_000) {
                var value: PlatformSession.Token? = null
                while (value == null) {
                    @Suppress("DEPRECATION")
                    value = app.getSystemService(NotificationManager::class.java).activeNotifications
                        .firstNotNullOfOrNull { it.notification.extras.getParcelable<PlatformSession.Token>(Notification.EXTRA_MEDIA_SESSION) }
                    if (value == null) delay(50)
                }
                value
            }
            val reply = CompletableDeferred<Bundle>()
            val receiver = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(resultCode: Int, resultData: Bundle) { reply.complete(resultData) }
            }
            main {
                app.startService(Intent().setComponent(ComponentName(instrumentation.context.packageName,
                    ExternalBrowserProbeService::class.java.name)).putExtra("result", receiver).putExtra("token", token))
            }
            val external = withTimeout(15_000) { reply.await() }
            assertNotEquals(Process.myUid(), external.getInt("uid"))
            assertTrue(external.getBoolean("browserRejected"))
            delay(600)
            assertEquals(PlaybackPhase.Playing, fixture.phone.state.value.phase)
            assertEquals(revision, fixture.phone.state.value.selectionRevision)
            assertEquals(1, fixture.firstServer.requestCount)
            assertEquals(1, main { fixture.engines.size })
            Log.i("TuneScapeCarProbe", "external_uid_distinct=true browser_rejected=true " +
                "transport_attempted=${external.getBoolean("transportAttempted")} forged_start_delivered=${external.getBoolean("forgedStartDelivered")}")
            logPlaybackProbeResources("car-after", 1, 1)
            val pause = app.getSystemService(NotificationManager::class.java).activeNotifications
                .flatMap { it.notification.actions?.toList().orEmpty() }
                .firstOrNull { it.title.toString().equals("Pause", ignoreCase = true) }
            assertNotNull("The existing Media3 notification must expose its pause action", pause)
            requireNotNull(pause).actionIntent.send()
            fixture.await(fixture.first.id, PlaybackPhase.Paused)
            assertEquals(1, fixture.firstServer.requestCount)
            fixture.firstServer.enqueue(tone())
            main(fixture.phone::resume)
            fixture.await(fixture.first.id, PlaybackPhase.Playing)
            assertEquals(2, fixture.firstServer.requestCount)
            Log.i("TuneScapeCarProbe", "authenticated_notification_pause=true resumed=true")
            main(fixture.phone::stop)
            fixture.await(null, PlaybackPhase.Idle)
        }
    }

    @Test
    fun declaredHostNameWithoutMatchingCallerIdentityDoesNotGrantLibraryAccess() {
        val trust = CarControllerTrust(app.packageManager)
        for (verified in listOf(false, true)) {
            val forged = MediaSession.ControllerInfo.createTestOnlyControllerInfo(
                "com.google.android.projection.gearhead", 0, Process.myUid(), 1, 1, true, Bundle.EMPTY, verified,
            )
            assertFalse(trust.isVerifiedHost(forged))
        }
    }

    @Test
    fun largeFavoritesDirectoryRemainsBoundedOrderedAndValidatesCurrentMembership() = runBlocking {
        fixture { fixture ->
            repeat(55) { index ->
                assertEquals(FavoriteResult.Applied, fixture.favorites.add(fixture.first.copy(id = "saved-$index", name = "Saved $index")))
            }
            val browser = browser()
            try {
                val firstPage = children(browser, CarLibraryPolicy.FAVORITES)
                assertEquals(50, firstPage.size)
                assertEquals("Saved 54", firstPage.first().mediaMetadata.title)
                assertTrue(firstPage.last().mediaMetadata.isBrowsable == true)
                val nextPage = children(browser, firstPage.last().mediaId)
                assertEquals((5 downTo 0).map { "Saved $it" }, nextPage.map { it.mediaMetadata.title.toString() })
                assertEquals(FavoriteResult.Applied, fixture.favorites.remove("saved-0"))
                assertTrue(main { browser.getItem(nextPage.last().mediaId) }.get(8, TimeUnit.SECONDS).resultCode < 0)
                assertTrue(fixture.radio.started.isEmpty())
                fixture.firstServer.enqueue(tone())
                main { browser.setMediaItem(firstPage.first()); browser.prepare(); browser.play() }
                fixture.await("saved-54", PlaybackPhase.Playing)
                assertEquals(1, fixture.firstServer.requestCount)
                main(browser::stop)
                fixture.await(null, PlaybackPhase.Idle)
            } finally { main(browser::release) }
        }
    }

    @Test
    fun selectedArtworkUsesSharedStoreAndPlaybackErrorExposesOnlySafeMetadata() = withCache { directory ->
        runBlocking {
            val png = artworkFixture(64, 64, Color.CYAN)
            val store = StationArtworkStore(directory, fetch = { _, request, _ ->
                request()
                EncodedArtwork(png, "image/png")
            })
            fixture { fixture ->
                app.stationArtworkForTest = store
                val browser = browser()
                try {
                    fixture.firstServer.enqueue(tone())
                    val popular = children(browser, CarLibraryPolicy.POPULAR)
                    main { browser.setMediaItem(popular.first()); browser.prepare(); browser.play() }
                    fixture.await(fixture.first.id, PlaybackPhase.Playing)
                    awaitCondition { main { browser.mediaMetadata.artworkData != null } }
                    assertTrue(main { browser.mediaMetadata.artworkData!!.size <= 48 * 1024 })
                    assertEquals(1, store.stats().requests)
                    store.setEnabled(false)
                    awaitCondition { main { browser.mediaMetadata.artworkData == null } }
                    assertEquals("android.resource", main { browser.mediaMetadata.artworkUri?.scheme })
                    assertEquals(1, fixture.firstServer.requestCount)

                    val blocked = fixture.first.copy(id = "blocked", name = "Blocked radio", streamUrl = "http://127.0.0.1:8000/private-marker")
                    fixture.catalog.additional = listOf(blocked)
                    val rejected = children(browser, CarLibraryPolicy.POPULAR).last()
                    main { browser.setMediaItem(rejected); browser.prepare(); browser.play() }
                    fixture.await(blocked.id, PlaybackPhase.Error)
                    awaitCondition { main { browser.playerError != null } }
                    assertEquals(PlaybackFailure.Kind.ProhibitedDestination, fixture.phone.state.value.failure?.kind)
                    assertFalse(main { browser.playerError?.message.orEmpty().contains("127.0.0.1") })
                    assertEquals(1, fixture.firstServer.requestCount)
                    main(browser::stop)
                    fixture.await(null, PlaybackPhase.Idle)
                } finally {
                    main(browser::release)
                    app.stationArtworkForTest = null
                }
            }
        }
    }

    private suspend fun browser(listener: MediaBrowser.Listener = object : MediaBrowser.Listener {}): MediaBrowser =
        main { MediaBrowser.Builder(app, SessionToken(app, component)).setListener(listener)
            .setConnectionHints(Bundle().apply { putBoolean(PlaybackSessionService.IN_APP_BROWSER_HINT, true) }).buildAsync() }
            .get(10, TimeUnit.SECONDS)

    private suspend fun <T> result(block: () -> ListenableFuture<LibraryResult<T>>): T {
        val result = main(block).get(10, TimeUnit.SECONDS)
        assertEquals(LibraryResult.RESULT_SUCCESS, result.resultCode)
        @Suppress("UNCHECKED_CAST")
        return result.value as T
    }

    private suspend fun children(browser: MediaBrowser, id: String): List<MediaItem> =
        result { browser.getChildren(id, 0, Int.MAX_VALUE, null) }

    private suspend fun legacyChildren(browser: PlatformBrowser, id: String): List<PlatformBrowser.MediaItem> {
        val result = CompletableDeferred<List<PlatformBrowser.MediaItem>>()
        main { browser.subscribe(id, object : PlatformBrowser.SubscriptionCallback() {
            override fun onChildrenLoaded(parentId: String, children: MutableList<PlatformBrowser.MediaItem>) { result.complete(children) }
            override fun onError(parentId: String) { result.completeExceptionally(AssertionError("Legacy children rejected")) }
        }) }
        return withTimeout(10_000) { result.await() }
    }

    private fun assertSafeItem(item: MediaItem) {
        assertTrue(CarLibraryPolicy.isStationId(item.mediaId))
        assertNull(item.localConfiguration)
        assertNull(item.requestMetadata.mediaUri)
        assertEquals("android.resource", item.mediaMetadata.artworkUri?.scheme)
        assertNull(item.mediaMetadata.extras)
    }

    private fun tone(title: String? = null): MockResponse {
        val tone = progressiveAsset("radio-tone.mp3")
        val bytes = ByteArray(tone.size * 128) { tone[it % tone.size] }
        val body = Buffer()
        val response = MockResponse.Builder().addHeader("Content-Type", "audio/mpeg")
        if (title == null) body.write(bytes) else {
            response.addHeader("icy-metaint", 2048)
            val metadata = "StreamTitle='$title';".encodeToByteArray()
            val padded = (metadata.size + 15) / 16 * 16
            var index = 0
            while (index + 2048 <= bytes.size) {
                body.write(bytes, index, 2048)
                if (index == 0) body.writeByte(padded / 16).write(metadata.copyOf(padded)) else body.writeByte(0)
                index += 2048
            }
            body.write(bytes, index, bytes.size - index)
        }
        return response.chunkedBody(body, 2048)
            .throttleBody(2048, 25, TimeUnit.MILLISECONDS).build()
    }

    private suspend fun <T> main(block: () -> T): T = withContext(Dispatchers.Main) { block() }
    private suspend fun awaitCondition(condition: suspend () -> Boolean) = withTimeout(15_000) {
        while (!condition()) delay(50)
    }

    private suspend fun fixture(block: suspend (Fixture) -> Unit) {
        ControlledRadio().use { radio ->
            val firstServer = radio.server()
            val secondServer = radio.server()
            val country = Country("PL", "Poland")
            val first = RadioStation("car-first", "First Radio", radio.url(firstServer, "private-marker"), country,
                faviconUrl = "https://artwork.fixture.example/first", tags = listOf("rock"))
            val second = RadioStation("car-second", "Second Radio", radio.url(secondServer, "private-marker"), country, tags = listOf("rock"))
            val catalog = Catalog(listOf(first, second), country)
            val path = File(app.cacheDir, "car-fixture-${UUID.randomUUID()}")
            val favorites = SqliteFavoritesRepository(app, databaseFile = { path })
            val engines = mutableListOf<ExoPlayerPlaybackEngine>()
            val output = PlaybackOutputEvidence()
            main {
                app.stationRepositoryForTest = catalog
                app.favoritesRepositoryForTest = favorites
                app.engineForTest = {
                    val policy = StreamNetworkPolicy()
                    ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also {
                        engines.add(it); it.addDiagnostics(output)
                    }
                }
            }
            try {
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    lateinit var phone: SessionPlaybackController
                    scenario.onActivity { phone = SessionPlaybackController(it, it.lifecycle) }
                    awaitCondition { phone.connection.value == SessionPlaybackController.Connection.Connected }
                    try { block(Fixture(radio, firstServer, secondServer, first, second, catalog, favorites, engines, output, phone)) }
                    finally { main { phone.stop(); phone.close() } }
                }
            } finally {
                main { app.stopService(Intent(app, PlaybackSessionService::class.java)) }
                awaitCondition { main { engines.all { it.state.value.failure?.kind == PlaybackFailure.Kind.Released } } }
                favorites.close()
                path.delete()
                File(path.path + "-journal").delete()
                main {
                    app.engineForTest = null
                    app.stationRepositoryForTest = null
                    app.favoritesRepositoryForTest = null
                }
            }
        }
    }

    private data class Fixture(val radio: ControlledRadio, val firstServer: MockWebServer, val secondServer: MockWebServer,
                               val first: RadioStation, val second: RadioStation, val catalog: Catalog,
                               val favorites: SqliteFavoritesRepository, val engines: List<ExoPlayerPlaybackEngine>,
                               val output: PlaybackOutputEvidence, val phone: SessionPlaybackController) {
        suspend fun await(id: String?, phase: PlaybackPhase) = withTimeout(15_000) {
            phone.state.first { it.station?.id == id && it.phase == phase }
        }
    }

    private class Catalog(private val stations: List<RadioStation>, private val country: Country) : FixtureStationRepository {
        @Volatile var fail = false
        @Volatile var delayed = false
        @Volatile var additional = emptyList<RadioStation>()
        val searchStarted = CompletableDeferred<Unit>()
        val searchCancelled = CompletableDeferred<Unit>()
        val searchRelease = CompletableDeferred<Unit>()
        val maxLimit = AtomicInteger()
        private fun window(matches: List<RadioStation>, limit: Int, offset: Int): List<RadioStation> {
            if (fail) throw IOException("Controlled catalog unavailable")
            maxLimit.updateAndGet { maxOf(it, limit) }
            return matches.drop(offset).take(limit)
        }
        override suspend fun getPopularStations(limit: Int, offset: Int) = window(stations + additional, limit, offset)
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) =
            window(stations.filter { it.country?.code == country.code }, limit, offset)
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) =
            window(stations.filter { tag in it.tags }, limit, offset)
        override suspend fun searchStations(query: String, limit: Int, offset: Int): List<RadioStation> {
            if (delayed) {
                searchStarted.complete(Unit)
                try { searchRelease.await() } finally { if (!searchRelease.isCompleted) searchCancelled.complete(Unit) }
            }
            return window(stations.filter { it.name.contains(query, ignoreCase = true) }, limit, offset)
        }
        override suspend fun getCountries() = listOf(country)
        override suspend fun getTags() = emptyList<StationTag>()
    }
}
