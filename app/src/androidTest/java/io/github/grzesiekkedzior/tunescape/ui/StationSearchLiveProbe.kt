package io.github.grzesiekkedzior.tunescape.ui

import android.os.SystemClock
import android.util.Log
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
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Response
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Bounded observation with the same production pipeline and an instrumented call factory. */
class StationSearchLiveProbe {
    @Test
    fun observesOneProductionSearchOnAndroid() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveSearch") == "true")
        val ui = SearchUiDriver()
        val hosts = CopyOnWriteArrayList<String>()
        val statuses = CopyOnWriteArrayList<Int>()
        val sizes = CopyOnWriteArrayList<Long>()
        val tls = CopyOnWriteArrayList<String>()
        val client = radioBrowserHttpClient(RadioBrowserNetworkPolicy(), System::currentTimeMillis)
            .newBuilder().eventListener(object : EventListener() {
                private fun search(call: Call) = call.request().url.queryParameter("name") != null
                override fun callStart(call: Call) {
                    if (search(call)) hosts += call.request().url.host
                }
                override fun responseHeadersEnd(call: Call, response: Response) {
                    if (search(call)) {
                        statuses += response.code
                        response.handshake?.let { tls += it.tlsVersion.javaName }
                    }
                }
                override fun responseBodyEnd(call: Call, byteCount: Long) {
                    if (search(call)) sizes += byteCount
                }
            }).build()
        val repository = RadioBrowserStationRepository(RadioBrowserRemoteDataSource(
            RadioBrowserApiClient(BuildConfig.VERSION_NAME, calls = client),
        ))
        val received = CompletableDeferred<List<RadioStation>>()
        val popularReceived = CompletableDeferred<List<RadioStation>>()
        val started = AtomicLong()
        val completed = AtomicLong()
        withCache { directory ->
            val artwork = StationArtworkStore(directory)
            ui.app.stationArtworkForTest = artwork
            ui.app.stationRepositoryForTest = object : StationRepository by repository {
                override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
                    if (query !is StationQuery.ByName || offset != 0) {
                        return repository.getStationPage(query, limit, offset).also {
                            if (query == StationQuery.Popular && offset == 0) popularReceived.complete(it.stations)
                        }
                    }
                    check(started.compareAndSet(0, SystemClock.elapsedRealtime()))
                    try {
                        return repository.getStationPage(query, limit, offset).also {
                            completed.set(SystemClock.elapsedRealtime())
                            received.complete(it.stations)
                        }
                    } catch (failure: Exception) {
                        received.completeExceptionally(failure)
                        throw failure
                    }
                }
            }
            try {
                ActivityScenario.launch(MainActivity::class.java).use {
                    val popular = runBlocking { withTimeout(24_000) { popularReceived.await() } }
                    ui.await { popular.any { station -> ui.visible(station.name) } }
                    val before = artwork.stats()
                    val input = SystemClock.elapsedRealtime()
                    ui.replace("jazz")
                    val stations = runBlocking { withTimeout(24_000) { received.await() } }
                    val names = stations.map(RadioStation::name).toSet()
                    ui.await {
                        ui.visible("Search results") && ui.nodes().any { row -> row.text?.toString() in names }
                    }
                    val visible = SystemClock.elapsedRealtime()
                    ui.await(timeout = 16_000) {
                        val stats = artwork.stats()
                        stats.requests + stats.memoryHits + stats.diskHits >
                            before.requests + before.memoryHits + before.diskHits &&
                            stats.queue.active == 0 && stats.queue.pending == 0
                    }
                    ui.capture("live-search-results")
                    val after = artwork.stats()
                    val shown = ui.nodes().count { row -> row.text?.toString() in names }
                    check(tls.isNotEmpty()) { "No TLS session was observed for the search response" }
                    ui.click("Clear search")
                    ui.text("Popular stations")
                    ui.await { popular.any { station -> ui.visible(station.name) } }
                    Log.i("TuneScapeSearchLive", "sample=jazz mirrors=${hosts.joinToString(",")}" +
                        " attempts=${hosts.size} status=${statuses.joinToString(",")} tls=${tls.joinToString(",")}" +
                        " body_bytes=${sizes.joinToString(",")} mapped=${stations.size} visible_rows=$shown" +
                        " input_to_request_ms=${started.get() - input} repository_ms=${completed.get() - started.get()}" +
                        " result_to_visible_ms=${visible - completed.get()} input_to_visible_ms=${visible - input}" +
                        " artwork_requests=${after.requests - before.requests} artwork_decoded=${after.decoded - before.decoded}" +
                        " artwork_memory_hits=${after.memoryHits - before.memoryHits} clear=restored")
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
}
