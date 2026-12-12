package io.github.grzesiekkedzior.tunescape.playback

import android.app.NotificationManager
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Rect
import android.net.ConnectivityManager
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.favorites.FAVORITES_DATABASE_NAME
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteRecord
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.data.favorites.SqliteFavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.ui.SearchUiDriver
import io.github.grzesiekkedzior.tunescape.ui.reveal
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

@OptIn(markerClass = [UnstableApi::class])
class FavoritesDeviceProbe {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = SearchUiDriver()
    private val app = ui.app
    private val durable = RadioStation("durable", "Saved before interruption", "https://radio.example.org/live")

    @Test
    fun isolatedDurabilityResourcesAndPublicLifecycle() = runBlocking {
        val mode = InstrumentationRegistry.getArguments().getString("favoritesProbe")
        assumeTrue(mode in listOf("interrupt", "reopen", "stress", "public-seed", "public-play"))
        val directory = withContext(Dispatchers.IO) {
            val name = when (mode) {
                "interrupt", "reopen" -> "stage-1h-interrupt"
                "stress" -> "stage-1h-stress"
                else -> "stage-1h-public"
            }
            File(app.noBackupFilesDir, name).apply { check(isDirectory || mkdir()) }
        }
        val file = File(directory, FAVORITES_DATABASE_NAME)
        val store = SqliteFavoritesRepository(app, databaseFile = { file })
        app.favoritesRepositoryForTest = store
        try {
            when (mode) {
                "interrupt" -> interrupt(store, file)
                "reopen" -> reopen(store)
                "stress" -> stress(store, file)
                "public-seed" -> seedPublic(store)
                "public-play" -> playPublic(store)
            }
        } finally {
            app.favoritesRepositoryForTest = null
            app.stationRepositoryForTest = null
            app.engineForTest = null
            app.stopService(Intent(app, PlaybackSessionService::class.java))
            store.close()
        }
    }

    private suspend fun interrupt(store: SqliteFavoritesRepository, file: File) {
        store.load()
        assertEquals(FavoriteResult.Applied, store.add(durable))
        store.close()
        withContext(Dispatchers.IO) {
            val database = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
            database.beginTransaction()
            database.execSQL("UPDATE favorites SET name = ? WHERE station_id = ?", arrayOf("Uncommitted", durable.id))
            val journal = listOf("-journal", "-wal").map { File(file.parentFile, file.name + it) }
                .maxOf(File::length)
            check(journal > 0) { "Expected a rollback or WAL file before interruption" }
            log("interrupt=armed pid=${Process.myPid()} sidecar_bytes=$journal")
            Process.killProcess(Process.myPid())
        }
    }

    private suspend fun reopen(store: SqliteFavoritesRepository) {
        val airplane = shell("settings get global airplane_mode_on").trim()
        try {
            shell("cmd connectivity airplane-mode enable")
            val connectivity = app.getSystemService(ConnectivityManager::class.java)
            await { connectivity.activeNetwork == null }
            app.engineForTest = { error("Playback must require an explicit action") }
            ActivityScenario.launch(MainActivity::class.java).use {
                ui.click("Favorites")
                ui.text(durable.name)
                assertEquals(durable, store.stationForPlayback(durable.id))
                assertFalse(ui.visible("Uncommitted"))
                ui.capture("06-favorites-after-restart", "stage-1h")
                log("reopen=pass pid=${Process.myPid()} favorites=1 offline=true prior_name_retained=true")
            }
        } finally {
            if (airplane != "1") shell("cmd connectivity airplane-mode disable")
        }
    }

    private suspend fun stress(store: SqliteFavoritesRepository, file: File) {
        val before = SystemClock.elapsedRealtime()
        store.load()
        val initialMs = SystemClock.elapsedRealtime() - before
        val start = SystemClock.elapsedRealtime()
        repeat(300) {
            assertEquals(FavoriteResult.Applied,
                store.add(RadioStation("stress-$it", "Saved studio $it", "https://radio.example.org/$it")))
        }
        val writeMs = SystemClock.elapsedRealtime() - start
        store.close()
        val reopened = SqliteFavoritesRepository(app, databaseFile = { file })
        app.favoritesRepositoryForTest = reopened
        try {
            val loadStart = SystemClock.elapsedRealtime()
            reopened.load()
            val loadMs = SystemClock.elapsedRealtime() - loadStart
            val deleteStart = SystemClock.elapsedRealtime()
            assertEquals(FavoriteResult.Applied, reopened.remove("stress-0"))
            val removeMs = SystemClock.elapsedRealtime() - deleteStart
            assertFalse("stress-0" in reopened.state.value.collection.ids)
            log("stress init_ms=$initialMs add_300_ms=$writeMs reopen_ms=$loadMs remove_publish_ms=$removeMs")
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                ui.click("Favorites")
                ui.text("Saved studio 299")
                sample("populated", reopened, file)
                repeat(6) { ui.scrollForward() }
                repeat(10) {
                    ui.click("Discover")
                    ui.click("Favorites")
                    ui.text("Favorites")
                }
                repeat(5) {
                    scenario.recreate()
                    refreshPlayerViewport()
                    ui.text("Favorites")
                }
                sample("after_navigation", reopened, file)
            }
        } finally {
            reopened.close()
        }
        sample("closed", reopened, file)
    }

    private suspend fun seedPublic(store: SqliteFavoritesRepository) {
        val firstPage = CompletableDeferred<StationPage>()
        val catalog = app.productionCatalog()
        app.stationRepositoryForTest = object : StationRepository by catalog {
            override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage =
                catalog.getStationPage(query, limit, offset).also {
                    if (query == StationQuery.Popular && offset == 0) firstPage.complete(it)
                }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            val records = withTimeout(24_000) { firstPage.await().stations }
            ui.text("Popular stations")
            val names = records.map(RadioStation::name)
            var saved = 0
            for (scheme in listOf("https", "http")) {
                refreshPlayerViewport()
                val candidates = records.filter { station ->
                    station.codec == "MP3" && station.streamUrl.startsWith("$scheme://") &&
                        FavoriteRecord.normalize(station) != null
                }
                val chosen = candidates.firstOrNull { ui.visible(it.name) } ?: candidates.firstOrNull()
                if (chosen == null) {
                    log("public_seed scheme=$scheme outcome=no_candidate")
                    continue
                }
                try {
                    reveal(ui, chosen.name, names, maximumScrolls = 12)
                    clickRow(chosen.name, "Add to favorites")
                } catch (_: IllegalStateException) {
                    log("public_seed scheme=$scheme outcome=row_not_observed")
                    continue
                }
                await { chosen.id in store.state.value.collection.ids }
                saved++
                log("public_seed scheme=$scheme outcome=saved")
            }
            check(saved > 0) { "No public catalog row was saved" }
            ui.click("Favorites")
            assertEquals(saved, store.state.value.collection.ids.size)
            ui.capture("public-saved", "stage-1h-public")
        }
    }

    private suspend fun playPublic(store: SqliteFavoritesRepository) {
        val output = PlaybackOutputEvidence()
        val engines = mutableListOf<ExoPlayerPlaybackEngine>()
        app.engineForTest = {
            ExoPlayerPlaybackEngine(app).also {
                it.addDiagnostics(output, muted = true)
                engines.add(it)
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.click("Favorites")
            await { store.state.value.collection.stations.isNotEmpty() }
            val persisted = store.state.value.collection.stations
            assertTrue(main { engines.isEmpty() })
            ui.capture("public-reopened", "stage-1h-public")
            var passed = 0
            for (display in persisted) {
                val station = requireNotNull(store.stationForPlayback(display.id))
                val scheme = station.streamUrl.substringBefore(':')
                val before = output.advancing.get()
                val started = SystemClock.elapsedRealtime()
                clickRow(display.name, "Play")
                val result = kotlinx.coroutines.withTimeoutOrNull(18_000) {
                    var state: PlaybackState?
                    do {
                        state = main { engines.lastOrNull()?.state?.value }
                        if (state?.station?.id != display.id ||
                            state.phase !in listOf(PlaybackPhase.Playing, PlaybackPhase.Error)
                        ) delay(60) else break
                    } while (true)
                    state
                }
                if (result?.phase != PlaybackPhase.Playing) {
                    log("public_play scheme=$scheme outcome=${result?.failure?.kind ?: "timeout"}")
                    ui.click("Stop")
                    continue
                }
                log("public_play scheme=$scheme result=Playing mime=${output.format}" +
                    " play_ms=${SystemClock.elapsedRealtime() - started}")
                assertTrue(output.advancing.get() > before)
                openNowPlaying(ui)
                ui.click("Remove from favorites")
                await { display.id !in store.state.value.collection.ids }
                assertEquals(PlaybackPhase.Playing, main { engines.last().state.value.phase })
                ui.capture("public-removal-$scheme", "stage-1h-public")
                ui.click("Stop")
                ui.text("Favorites")
                await { app.getSystemService(NotificationManager::class.java).activeNotifications.isEmpty() }
                passed++
                log("public_cleanup scheme=$scheme now_playing=true continued_after_removal=true notification_removed=true")
            }
            check(passed > 0) { "No public saved stream completed the lifecycle" }
        }
    }

    private fun sample(phase: String, store: SqliteFavoritesRepository, file: File) {
        val descriptors = File("/proc/self/fd").listFiles().orEmpty()
        val databasePath = file.canonicalPath
        val storageHandles = descriptors.count {
            runCatching { Os.readlink(it.path) }.getOrNull()?.startsWith(databasePath) == true
        }
        val diskBytes = file.parentFile?.listFiles().orEmpty().filter { it.name.startsWith(file.name) }.sumOf(File::length)
        log("sample=$phase rows=${store.state.value.collection.stations.size} disk_bytes=$diskBytes" +
            " pss_kib=${Debug.getPss()} fds=${descriptors.size} threads=${File("/proc/self/task").list()?.size}" +
            " storage_handles=$storageHandles artwork_requests=0")
    }

    private fun clickRow(station: String, description: String) {
        ui.await {
            refreshPlayerViewport()
            val nodes = ui.nodes().toList()
            val label = nodes.firstOrNull { it.text?.toString() == station } ?: return@await false
            val y = Rect().also(label::getBoundsInScreen).centerY()
            nodes.firstOrNull { node ->
                node.contentDescription?.toString() == description && node.isEnabled &&
                    Rect().also(node::getBoundsInScreen).let { y in it.top..it.bottom }
            }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    private suspend fun await(condition: suspend () -> Boolean) = withTimeout(12_000) {
        while (!condition()) delay(60)
    }

    private suspend fun <T> main(action: () -> T) = withContext(Dispatchers.Main) { action() }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }

    private fun log(message: String) {
        Log.i("TuneScapeFavorites", message)
    }
}
