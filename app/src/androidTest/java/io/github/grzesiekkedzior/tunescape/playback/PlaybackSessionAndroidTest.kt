package io.github.grzesiekkedzior.tunescape.playback

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

@OptIn(markerClass = [UnstableApi::class])
class PlaybackSessionAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication

    @Test
    fun backgroundOwnershipAndPlatformTransportPreservePauseResumeStop() = runBlocking<Unit> {
        withService { scenario, radio, engines ->
            val server = radio.server()
            repeat(2) { server.enqueue(icyResponse("Live title")) }
            val first = connect(scenario)
            await(first) { it.phase == PlaybackPhase.Idle }
            onMain { first.resume(); first.play(RadioStation("a", "Test station", radio.url(server, "live"))) }
            await(first) { it.phase == PlaybackPhase.Playing && it.metadata?.title == "Live title" }
            assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
            awaitCondition { isForeground() }

            val platform = platformController()
            awaitCondition { platform.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) == "Live title" }
            assertNull(platform.metadata?.getString(MediaMetadata.METADATA_KEY_MEDIA_URI))
            scenario.recreate()
            assertEquals(SessionPlaybackController.Connection.Closed, first.connection.value)
            var controller = connect(scenario)
            await(controller) { it.phase == PlaybackPhase.Playing }
            assertEquals(1, onMain { engines.size })

            scenario.moveToState(Lifecycle.State.CREATED)
            onMain { controller.close() }
            dispatch("pause")
            awaitCondition { onMain { engines.single().state.value.phase == PlaybackPhase.Paused } }
            val firstCall = radio.finished.poll(5, TimeUnit.SECONDS)
            assertNotNull(firstCall)
            awaitCondition { !isForeground() }
            assertNull(onMain { engines.single().state.value.metadata })

            dispatch("play")
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            awaitCondition { onMain { engines.single().state.value.phase == PlaybackPhase.Playing } }
            awaitCondition { isForeground() }
            scenario.moveToState(Lifecycle.State.RESUMED)
            controller = connect(scenario)
            await(controller) { it.phase == PlaybackPhase.Playing }
            assertEquals(1, onMain { engines.size })
            onMain(controller::stop)
            await(controller) { it.phase == PlaybackPhase.Idle && it.station == null }
            awaitCondition { !isForeground() && notificationToken() == null }
            val secondCall = radio.finished.poll(5, TimeUnit.SECONDS)
            assertNotNull(secondCall)
            assertNotSame(firstCall, secondCall)
            onMain(controller::close)
            awaitCondition { onMain { engines.single().state.value.failure?.kind == PlaybackFailure.Kind.Released } }
        }
    }

    @Test
    fun serviceAllowlistAndPrivateDestinationPolicyHoldForMediaController() = runBlocking<Unit> {
        withService { scenario, radio, engines ->
            val controller = connect(scenario)
            val future = onMain {
                MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackSessionService::class.java)))
                    .buildAsync()
            }
            val media = future.get(8, TimeUnit.SECONDS)
            try {
                val commands = onMain { media.availableCommands }
                assertFalse(commands.contains(Player.COMMAND_SET_MEDIA_ITEM))
                assertFalse(commands.contains(Player.COMMAND_CHANGE_MEDIA_ITEMS))
                assertFalse(commands.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
                assertFalse(commands.contains(Player.COMMAND_PREPARE))
                val server = radio.server(tls = true)
                onMain {
                    media.setMediaItem(MediaItem.fromUri(radio.url(server, "ignored")))
                    media.prepare()
                    media.play()
                }
                assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
                val custom = onMain { media.sendCustomCommand(SessionCommand("unexpected", Bundle.EMPTY), Bundle.EMPTY) }
                assertTrue(custom.get(3, TimeUnit.SECONDS).resultCode < 0)
                val malformed = onMain { media.sendCustomCommand(PlaybackSessionProtocol.selectStation, Bundle.EMPTY) }
                assertTrue(malformed.get(3, TimeUnit.SECONDS).resultCode < 0)
                onMain { controller.play(RadioStation("private", "Private address", "https://127.0.0.1:${server.port}/")) }
                await(controller) { it.failure?.kind == PlaybackFailure.Kind.ProhibitedDestination }
                assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))

                server.enqueue(icyResponse("TLS title"))
                onMain { controller.play(RadioStation("valid", "HTTPS station", radio.url(server, "live"))) }
                await(controller) { it.phase == PlaybackPhase.Playing && it.transport == StreamTransport.Https }
                assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
                assertEquals(1, onMain { engines.size })
                assertLibraryServiceBoundary()
            } finally {
                onMain { MediaController.releaseFuture(future); controller.stop(); controller.close() }
            }
        }
    }

    @Test
    fun repeatedBindAndCanceledConnectionLeaveNoPlaybackOwner() = runBlocking<Unit> {
        withService { scenario, _, engines ->
            repeat(2) {
                val controller = connect(scenario)
                await(controller) { it.phase == PlaybackPhase.Idle }
                onMain(controller::close)
                awaitCondition { onMain { engines.size == it + 1 && engines.last().state.value.failure?.kind == PlaybackFailure.Kind.Released } }
            }
            scenario.onActivity { activity ->
                SessionPlaybackController(activity, activity.lifecycle).also {
                    it.close()
                    assertEquals(SessionPlaybackController.Connection.Closed, it.connection.value)
                }
            }
            assertNull(notificationToken())
        }
    }

    @Test
    fun removingTaskAndTurningOffScreenKeepTheActiveService() = runBlocking<Unit> {
        withService { scenario, radio, engines ->
            val server = radio.server()
            server.enqueue(icyResponse("Screen-off stream"))
            val controller = connect(scenario)
            onMain { controller.play(RadioStation("screen", "Screen-off station", radio.url(server, "live"))) }
            await(controller) { it.phase == PlaybackPhase.Playing }
            awaitCondition { isForeground() }
            scenario.onActivity { it.finishAndRemoveTask() }
            awaitCondition { controller.connection.value == SessionPlaybackController.Connection.Closed }
            val power = app.getSystemService(PowerManager::class.java)
            try {
                shell("input keyevent KEYCODE_SLEEP")
                awaitCondition { !power.isInteractive }
                delay(1_500)
                assertTrue(isForeground())
                assertEquals(PlaybackPhase.Playing, onMain { engines.single().state.value.phase })
                assertEquals(1, server.requestCount)
            } finally {
                shell("input keyevent KEYCODE_WAKEUP")
                shell("wm dismiss-keyguard")
            }
            ActivityScenario.launch(MainActivity::class.java).use { reopened ->
                val reconnected = connect(reopened)
                await(reconnected) { it.phase == PlaybackPhase.Playing }
                onMain(reconnected::stop)
                await(reconnected) { it.phase == PlaybackPhase.Idle }
            }
        }
    }

    @Test
    fun closingOneControllerRetainsItsLastSnapshotWhileAnotherReceivesStop() = runBlocking<Unit> {
        withService { scenario, radio, engines ->
            val server = radio.server()
            server.enqueue(icyResponse("Shared snapshot"))
            val first = connect(scenario)
            val second = connect(scenario)
            onMain { first.play(RadioStation("shared", "Shared station", radio.url(server, "live"))) }
            val last = await(first) { it.phase == PlaybackPhase.Playing && it.metadata != null }
            await(second) { it == last }
            onMain(first::close)
            assertEquals(SessionPlaybackController.Connection.Closed, first.connection.value)
            assertEquals(last, first.state.value)
            onMain(second::stop)
            await(second) { it.phase == PlaybackPhase.Idle }
            assertEquals(last, first.state.value)
            assertEquals(1, onMain { engines.size })
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun selectingWithMissingOrOversizedFieldsProducesNoFixtureCalls() = runBlocking<Unit> {
        withService { scenario, radio, _ ->
            val controller = connect(scenario)
            val future = onMain {
                MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackSessionService::class.java)))
                    .buildAsync()
            }
            val media = future.get(8, TimeUnit.SECONDS)
            try {
                val station = RadioStation("id", "Example", "https://radio.audit.test/live")
                val valid = PlaybackSessionProtocol.encodeSelection(station)
                val cases = listOf(
                    Bundle(valid).apply { remove("id") },
                    Bundle(valid).apply { putInt("name", 17) },
                    Bundle(valid).apply { putString("id", "a".repeat(257)) },
                    Bundle(valid).apply { putString("name", "a".repeat(513)) },
                    Bundle(valid).apply { putString("stream", "a".repeat(8_193)) },
                )
                for (selection in cases) {
                    val result = onMain { media.sendCustomCommand(PlaybackSessionProtocol.selectStation, selection) }
                    assertEquals(SessionError.ERROR_BAD_VALUE, result.get(4, TimeUnit.SECONDS).resultCode)
                }
                assertEquals(PlaybackState(), controller.state.value)
                assertTrue(radio.started.isEmpty())
                assertLibraryServiceBoundary()
            } finally {
                onMain { MediaController.releaseFuture(future) }
            }
        }
    }

    @Test
    fun incompleteSnapshotCannotBeInterpretedAsAuthoritativeIdle() {
        assertNull(PlaybackSessionProtocol.decodeState(Bundle.EMPTY))
        assertNull(PlaybackSessionProtocol.decodeState(Bundle().apply { putString("phase", "invalid") }))
        val reported = PlaybackState(
            station = PlaybackStation("station", "Example"), phase = PlaybackPhase.Paused,
            failure = PlaybackFailure(PlaybackFailure.Kind.HttpFailure, 503, 3_000),
        )
        val payload = PlaybackSessionProtocol.encodeState(reported)
        assertFalse(payload.containsKey("stream"))
        assertEquals(reported, PlaybackSessionProtocol.decodeState(payload))
    }

    @Test
    fun systemStopDuringConnectingCancelsThePendingResponse() = runBlocking<Unit> {
        withService { scenario, radio, _ ->
            val server = radio.server()
            server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
            val controller = connect(scenario)
            onMain { controller.play(RadioStation("connect", "Connecting station", radio.url(server, "live"))) }
            await(controller) { it.phase == PlaybackPhase.Connecting }
            assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
            awaitCondition { isForeground() }

            dispatch("stop")
            await(controller) { it.phase == PlaybackPhase.Idle && it.station == null }
            assertNotNull(radio.finished.poll(5, TimeUnit.SECONDS))
            awaitCondition { !isForeground() && notificationToken() == null }
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun systemStopDuringBufferingClosesTheStartedCall() = runBlocking<Unit> {
        withService { scenario, radio, _ ->
            val server = radio.server()
            server.enqueue(MockResponse.Builder().body("pending audio").bodyDelay(8, TimeUnit.SECONDS).build())
            val controller = connect(scenario)
            onMain { controller.play(RadioStation("buffer", "Buffering station", radio.url(server, "live"))) }
            await(controller) { it.phase == PlaybackPhase.Buffering }
            awaitCondition { isForeground() }
            dispatch("stop")
            await(controller) { it.phase == PlaybackPhase.Idle && it.station == null }
            assertNotNull(radio.finished.poll(5, TimeUnit.SECONDS))
            awaitCondition { !isForeground() && notificationToken() == null }
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun activityRecreationDuringBufferingKeepsTheInFlightStream() = runBlocking<Unit> {
        withService { scenario, radio, engines ->
            val server = radio.server()
            server.enqueue(MockResponse.Builder().body("pending audio").onResponseBody(SocketEffect.Stall).build())
            val original = connect(scenario)
            onMain { original.play(RadioStation("buffer", "Buffering station", radio.url(server, "live"))) }
            val buffering = await(original) { it.phase == PlaybackPhase.Buffering }
            awaitCondition { isForeground() }

            scenario.recreate()
            assertEquals(SessionPlaybackController.Connection.Closed, original.connection.value)
            val replacement = connect(scenario)
            assertEquals(buffering, await(replacement) { it.phase == PlaybackPhase.Buffering })
            assertEquals(1, onMain { engines.size })
            assertEquals(1, radio.started.size)
            assertTrue(radio.finished.isEmpty())

            onMain(replacement::stop)
            await(replacement) { it.phase == PlaybackPhase.Idle }
            assertNotNull(radio.finished.poll(5, TimeUnit.SECONDS))
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun systemPlayPauseToggleWorksWithoutAnActivityController() = runBlocking<Unit> {
        withService { scenario, radio, engines ->
            val server = radio.server()
            repeat(2) { server.enqueue(icyResponse("System toggle")) }
            val controller = connect(scenario)
            onMain { controller.play(RadioStation("toggle", "System toggle", radio.url(server, "live"))) }
            await(controller) { it.phase == PlaybackPhase.Playing }
            awaitCondition { isForeground() && notificationToken() != null }
            scenario.moveToState(Lifecycle.State.CREATED)
            onMain(controller::close)

            dispatch("play-pause")
            awaitCondition {
                val snapshot = onMain { engines.single().state.value }
                snapshot.phase == PlaybackPhase.Paused && !snapshot.playRequested
            }
            assertNotNull(radio.finished.poll(5, TimeUnit.SECONDS))
            awaitCondition { !isForeground() && notificationToken() != null }

            dispatch("play-pause")
            awaitCondition { onMain { engines.single().state.value.phase == PlaybackPhase.Playing } }
            assertEquals(2, server.requestCount)
            dispatch("stop")
            assertNotNull(radio.finished.poll(5, TimeUnit.SECONDS))
            awaitCondition { !isForeground() && notificationToken() == null }
        }
    }

    @Test
    fun pauseNotificationExpiresWhileAControllerRemainsBound() = runBlocking<Unit> {
        withService { scenario, radio, engines ->
            val server = radio.server()
            server.enqueue(icyResponse("Pause retention"))
            val first = connect(scenario)
            onMain { first.play(RadioStation("pause", "Paused station", radio.url(server, "live"))) }
            await(first) { it.phase == PlaybackPhase.Playing }
            onMain(first::pause)
            await(first) { it.phase == PlaybackPhase.Paused && !it.playRequested }
            assertNotNull(radio.finished.poll(5, TimeUnit.SECONDS))
            awaitCondition { !isForeground() && notificationToken() != null }
            val second = connect(scenario)
            await(second) { it.phase == PlaybackPhase.Paused && it.station?.id == "pause" }
            onMain(first::close)
            withTimeout(75_000) { second.state.first { it.phase == PlaybackPhase.Idle } }
            awaitCondition { notificationToken() == null && !isForeground() }
            onMain(second::resume)
            assertEquals(SessionPlaybackController.Connection.Connected, second.connection.value)
            assertEquals(PlaybackState(), second.state.value)
            assertEquals(1, onMain { engines.size })
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun fiftyConnectionsAndFiftyCancellationsLeaveOneOwnerAndReleaseIt() = runBlocking<Unit> {
        withService { scenario, radio, engines ->
            val anchor = connect(scenario)
            await(anchor) { it.phase == PlaybackPhase.Idle }
            logPlaybackProbeResources("bindings-before", 1, 0)
            repeat(50) { index ->
                val attached = connect(scenario)
                assertEquals(PlaybackState(), attached.state.value)
                onMain(attached::close)
                scenario.onActivity { activity ->
                    SessionPlaybackController(activity, activity.lifecycle).also {
                        it.close()
                        assertEquals(SessionPlaybackController.Connection.Closed, it.connection.value)
                    }
                }
                if (index == 24) logPlaybackProbeResources("bindings-during", onMain { engines.size }, 0)
            }
            assertEquals(1, onMain { engines.size })
            assertTrue(radio.started.isEmpty())
            onMain(anchor::close)
            awaitCondition { onMain { engines.single().state.value.failure?.kind == PlaybackFailure.Kind.Released } }
            logPlaybackProbeResources("bindings-after", 0, 0)
        }
    }

    @Test
    fun sleepDeadlineStopsSharedSessionAfterRecreationAndActivityClose() = runBlocking<Unit> {
        withService { scenario, radio, engines ->
            val server = radio.server()
            server.enqueue(icyResponse("Night"))
            val first = connect(scenario)
            await(first) { it.phase == PlaybackPhase.Idle }
            onMain { first.play(RadioStation("a", "Test station", radio.url(server, "live"))) }
            await(first) { it.phase == PlaybackPhase.Playing }
            val platform = platformController()
            val observer = onMain {
                requireNotNull(app.serviceTimer).start(5)
                SessionPlaybackController(app)
            }
            try {
                await(observer) { it.phase == PlaybackPhase.Playing }
                val end = requireNotNull(app.sleepDeadline.value)
                scenario.recreate()
                assertEquals(end, app.sleepDeadline.value)
                scenario.close()
                onMain {
                    app.timerElapsed = end.elapsedMillis
                    assertTrue(requireNotNull(app.serviceTimer).expireIfDue())
                }
                await(observer) { it.phase == PlaybackPhase.Idle && it.station == null }
                awaitCondition { onMain { engines.single().state.value.phase == PlaybackPhase.Idle } }
                awaitCondition { platform.playbackState?.state != android.media.session.PlaybackState.STATE_PLAYING }
                assertNull(app.sleepDeadline.value)
            } finally {
                onMain { app.timerElapsed = null; observer.close() }
            }
        }
    }

    private suspend fun withService(
        test: suspend (ActivityScenario<MainActivity>, ControlledRadio, List<ExoPlayerPlaybackEngine>) -> Unit,
    ) {
        ControlledRadio().use { radio ->
            val engines = mutableListOf<ExoPlayerPlaybackEngine>()
            onMain {
                app.engineForTest = {
                    val policy = StreamNetworkPolicy()
                    ExoPlayerPlaybackEngine(app, policy, radio.client(policy)).also(engines::add)
                }
            }
            try {
                ActivityScenario.launch(MainActivity::class.java).use { test(it, radio, engines) }
            } finally {
                onMain {
                    app.stopService(android.content.Intent(app, PlaybackSessionService::class.java))
                    app.engineForTest = null
                }
                awaitCondition { onMain { engines.all { it.state.value.failure?.kind == PlaybackFailure.Kind.Released } } }
            }
        }
    }

    private suspend fun connect(scenario: ActivityScenario<MainActivity>): SessionPlaybackController {
        lateinit var controller: SessionPlaybackController
        scenario.onActivity { controller = SessionPlaybackController(it, it.lifecycle) }
        val status = withTimeout(8_000) { controller.connection.first { it != SessionPlaybackController.Connection.Connecting } }
        assertEquals(SessionPlaybackController.Connection.Connected, status)
        return controller
    }

    private suspend fun await(controller: SessionPlaybackController, condition: (PlaybackState) -> Boolean) =
        withTimeout(12_000) { controller.state.first(condition) }

    private suspend fun awaitCondition(condition: suspend () -> Boolean) = withTimeout(10_000) {
        while (!condition()) delay(50)
    }

    private suspend fun platformController(): android.media.session.MediaController {
        awaitCondition { notificationToken() != null }
        return android.media.session.MediaController(app, requireNotNull(notificationToken()))
    }

    @Suppress("DEPRECATION")
    private fun notificationToken(): MediaSession.Token? = app.getSystemService(NotificationManager::class.java)
        .activeNotifications.firstNotNullOfOrNull { it.notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) }

    private fun isForeground() = shell("dumpsys activity services ${app.packageName}")
        .lineSequence().any { "isForeground=true" in it }

    private fun dispatch(command: String) {
        val output = shell("cmd media_session dispatch $command")
        assertFalse(output, output.contains("Unknown command"))
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText() }

    @Suppress("DEPRECATION")
    private fun assertLibraryServiceBoundary() {
        val component = ComponentName(app, PlaybackSessionService::class.java)
        // Android Auto requires an exported library endpoint. The old manifest assertion is
        // replaced by transport/library capability tests and an independent external UID probe.
        assertTrue(app.packageManager.getServiceInfo(component, 0).exported)
        for (action in listOf("androidx.media3.session.MediaLibraryService", "android.media.browse.MediaBrowserService")) {
            val matches = app.packageManager.queryIntentServices(android.content.Intent(action).setPackage(app.packageName), 0)
            assertEquals(component.className, matches.single().serviceInfo.name)
        }
    }

    private fun icyResponse(title: String): MockResponse {
        val tone = instrumentation.context.assets.open("radio-tone.mp3").use { it.readBytes() }
        val bytes = ByteArray(tone.size * 8) { tone[it % tone.size] }
        val interval = 2_048
        val metadata = "StreamTitle='$title';".encodeToByteArray()
        val paddedSize = ((metadata.size + 15) / 16) * 16
        val body = Buffer()
        var index = 0
        while (index + interval <= bytes.size) {
            body.write(bytes, index, interval)
            if (index == 0) body.writeByte(paddedSize / 16).write(metadata.copyOf(paddedSize)) else body.writeByte(0)
            index += interval
        }
        body.write(bytes, index, bytes.size - index)
        return MockResponse.Builder().addHeader("Content-Type", "audio/mpeg").addHeader("icy-metaint", interval)
            .body(body).throttleBody(4_096, 200, TimeUnit.MILLISECONDS).build()
    }

    private suspend fun <T> onMain(action: () -> T): T = withContext(Dispatchers.Main) { action() }
}
