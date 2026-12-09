package io.github.grzesiekkedzior.tunescape.ui

import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.BuildConfig
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.artwork.withCache
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkPolicy
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserRemoteDataSource
import io.github.grzesiekkedzior.tunescape.data.remote.radioBrowserHttpClient
import io.github.grzesiekkedzior.tunescape.data.repository.RadioBrowserStationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Response
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in real mirror traffic, capped at two windows per station criterion. */
class CatalogPaginationLiveProbe {
    @Test
    fun observesPublicContinuationsThroughTheProductionActivity() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("livePagination") == "true")
        val selected = args.getString("paginationScenario") ?: "all"
        val searchTerm = if (args.getString("paginationSearch") == "radio") "radio" else "jazz"
        val traces = ConcurrentHashMap<Window, Trace>()
        val client = radioBrowserHttpClient(RadioBrowserNetworkPolicy(), System::currentTimeMillis)
            .newBuilder().eventListener(object : EventListener() {
                private fun trace(call: Call): Trace {
                    val url = call.request().url
                    check(url.isHttps)
                    val key = url.queryParameter("name")?.let { "search:$it" }
                        ?: url.queryParameter("countrycode")?.let { "country:$it" }
                        ?: url.queryParameter("tag")?.let { "tag:$it" }
                        ?: if (url.encodedPath.endsWith("/countrycodes")) "countries" else "popular"
                    return traces.computeIfAbsent(Window(key, url.queryParameter("offset")!!.toInt())) { Trace() }
                }

                override fun callStart(call: Call) { trace(call).mirrors += call.request().url.host }
                override fun responseHeadersEnd(call: Call, response: Response) {
                    trace(call).status += response.code
                    response.handshake?.let { trace(call).tls += it.tlsVersion.javaName }
                }
                override fun responseBodyEnd(call: Call, byteCount: Long) { trace(call).bytes += byteCount }
            }).build()
        val api = RadioBrowserApiClient(BuildConfig.VERSION_NAME, calls = client)
        val repo = RecordingRepository(RadioBrowserStationRepository(RadioBrowserRemoteDataSource(api)), traces)
        val ui = SearchUiDriver()
        val failures = mutableListOf<String>()
        withCache { directory ->
            val artwork = StationArtworkStore(directory)
            ui.app.stationArtworkForTest = artwork
            ui.app.stationRepositoryForTest = repo
            try {
                ActivityScenario.launch(MainActivity::class.java).use {
                    fun scenario(label: String, run: () -> Unit) {
                        if (selected != "all" && label != selected) return
                        try {
                            run()
                        } catch (failure: Exception) {
                            failures += label
                            Log.i(LOG, "scenario=$label result=incomplete type=${failure.javaClass.simpleName}")
                        }
                    }
                    scenario("popular") { observe("popular", "popular", repo, ui) }
                    scenario("search") {
                        ui.replace(searchTerm)
                        observe("search:$searchTerm", "search", repo, ui)
                    }
                    scenario("country") {
                        ui.click("Countries")
                        val countries = repo.countries.awaitResult()
                        val country = countries.filter { (it.stationCount ?: 0) > 50 }
                            .sortedByDescending { it.stationCount }
                            .firstOrNull { ui.visible(it.name) }
                            ?: countries.first { it.code == "PL" && (it.stationCount ?: 0) > 50 }.also { target ->
                                val order = countries.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
                                reveal(ui, target.name, order.map(Country::name))
                            }
                        ui.click(country.name)
                        observe("country:${country.code}", "country", repo, ui)
                    }
                    scenario("tag") {
                        ui.click("Genres")
                        ui.click("Rock")
                        observe("tag:rock", "tag", repo, ui)
                    }
                    val stats = artwork.stats()
                    Log.i(LOG, "artwork_requests=${stats.requests} artwork_memory_hits=${stats.memoryHits}" +
                        " peak_artwork_active=${stats.queue.peakActive} artwork_cancelled=${stats.queue.cancelled}")
                    check(failures.isEmpty()) { "Incomplete public continuations: " + failures.joinToString() }
                }
            } finally {
                ui.app.stationRepositoryForTest = null
                ui.app.stationArtworkForTest = null
                client.dispatcher.cancelAll()
                client.connectionPool.evictAll()
                client.dispatcher.executorService.shutdown()
            }
        }
    }

    private fun observe(key: String, scenario: String, repo: RecordingRepository, ui: SearchUiDriver) {
        val first = repo.window(key, 0).awaitResult()
        val names = first.page.stations.map { it.name }.toSet()
        ui.await { ui.nodes().any { it.text?.toString() in names } }
        Log.i(LOG, "query=$key offset=0 visible=content retained=${first.page.stations.size}" +
            " request_to_visible_ms=${SystemClock.elapsedRealtime() - first.started}")
        check(first.page.nextOffset == 50)
        val append = repo.window(key, 50)
        repeat(23) {
            if (!append.isCompleted) swipeCatalog(ui)
        }
        val second = append.awaitResult()
        val originalIds = first.page.stations.map { it.id }.toSet()
        val new = second.page.stations.filterNot { it.id in originalIds }
        val addedNames = new.map { it.name }.toSet() - names
        check(addedNames.isNotEmpty())
        repeat(8) {
            if (ui.nodes().none { it.text?.toString() in addedNames }) swipeCatalog(ui)
        }
        ui.await { ui.nodes().any { it.text?.toString() in addedNames } }
        Log.i(LOG, "query=$key offset=50 visible=appended cross_duplicates=${second.page.stations.size - new.size}" +
            " retained=${first.page.stations.size + new.size} request_to_visible_ms=${SystemClock.elapsedRealtime() - second.started}")
        ui.capture("live-$scenario", "stage-1f5a")
    }

    private class RecordingRepository(private val source: StationRepository, private val traces: Map<Window, Trace>) :
        StationRepository by source {
        val countries = CompletableDeferred<List<Country>>()
        private val results = ConcurrentHashMap<Window, CompletableDeferred<ObservedWindow>>()

        fun window(key: String, offset: Int) = results.computeIfAbsent(Window(key, offset)) { CompletableDeferred() }

        override suspend fun getCountries(): List<Country> = try {
            source.getCountries().also { countries.complete(it) }
        } catch (failure: Exception) {
            countries.completeExceptionally(failure)
            throw failure
        }

        override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
            check(offset == 0 || offset == 50) { "Public probe only samples two windows" }
            val key = when (query) {
                StationQuery.Popular -> "popular"
                is StationQuery.ByName -> "search:${query.name}"
                is StationQuery.ByCountry -> "country:${query.country.code}"
                is StationQuery.ByTag -> "tag:${query.name}"
            }
            val result = window(key, offset)
            check(!result.isCompleted) { "Public probe only samples each window once" }
            val started = SystemClock.elapsedRealtime()
            return try {
                source.getStationPage(query, limit, offset).also { page ->
                    val trace = traces[Window(key, offset)]
                    check(trace?.tls?.isNotEmpty() == true)
                    Log.i(LOG, "query=$key offset=$offset limit=$limit ${trace.format()}" +
                        " raw=${page.rawRecordCount} mapped=${page.stations.size} rejected=${page.rejectedRecordCount}" +
                        " duplicates=${page.duplicateRecordCount} next=${page.nextOffset}" +
                        " repository_ms=${SystemClock.elapsedRealtime() - started}")
                    result.complete(ObservedWindow(page, started))
                }
            } catch (cancelled: CancellationException) {
                Log.i(LOG, "query=$key offset=$offset result=cancelled")
                throw cancelled
            } catch (failure: Exception) {
                Log.i(LOG, "query=$key offset=$offset limit=$limit ${traces[Window(key, offset)]?.format()}" +
                    " error=${failure.javaClass.simpleName} repository_ms=${SystemClock.elapsedRealtime() - started}")
                result.completeExceptionally(failure)
                throw failure
            }
        }
    }

    private data class Window(val query: String, val offset: Int)
    private data class ObservedWindow(val page: StationPage, val started: Long)
    private class Trace {
        val mirrors = CopyOnWriteArrayList<String>()
        val status = CopyOnWriteArrayList<Int>()
        val tls = CopyOnWriteArrayList<String>()
        val bytes = CopyOnWriteArrayList<Long>()

        fun format() = "mirrors=${mirrors.joinToString(",")} attempts=${mirrors.size}" +
            " status=${status.joinToString(",")} tls=${tls.joinToString(",")} body_bytes=${bytes.joinToString(",")}"
    }

    private companion object {
        const val LOG = "TuneScapePaginationLive"
        fun <T> CompletableDeferred<T>.awaitResult(): T = runBlocking { withTimeout(24_000) { await() } }

        fun swipeCatalog(ui: SearchUiDriver) {
            val bounds = ui.nodes().filter(AccessibilityNodeInfo::isScrollable)
                .map { Rect().also(it::getBoundsInScreen) }.maxByOrNull { it.height() } ?: return
            if (bounds.height() < 140) return
            val x = bounds.centerX()
            val from = bounds.bottom - bounds.height() / 8
            val to = bounds.top + bounds.height() / 8
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(
                "input swipe $x $from $x $to 360",
            )).use { it.readBytes() }
            SystemClock.sleep(200)
        }
    }
}
