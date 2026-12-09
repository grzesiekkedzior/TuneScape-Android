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
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.model.StationTag
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Response
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Uses the production Activity and catalog pipeline with test-only aggregate observation. */
class DiscoverBrowseLiveProbe {
    @Test
    fun observesBoundedProductionBrowseOperationsAndNestedSearch() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveBrowse") == "true")
        val ui = SearchUiDriver()
        val traces = ConcurrentHashMap<String, NetworkTrace>()
        val client = radioBrowserHttpClient(RadioBrowserNetworkPolicy(), System::currentTimeMillis)
            .newBuilder().eventListener(object : EventListener() {
                private fun trace(call: Call): NetworkTrace {
                    val url = call.request().url
                    check(url.isHttps)
                    val key = when (url.encodedPath) {
                        "/json/countrycodes" -> "countries"
                        "/json/tags" -> "tags"
                        else -> url.queryParameter("countrycode")?.let { "country:$it" }
                            ?: url.queryParameter("tag")?.let { "tag:$it" }
                            ?: if (url.queryParameter("name") != null) "search" else "popular"
                    }
                    return traces.computeIfAbsent(key) { NetworkTrace() }
                }

                override fun callStart(call: Call) {
                    trace(call).hosts += call.request().url.host
                }

                override fun responseHeadersEnd(call: Call, response: Response) {
                    val trace = trace(call)
                    trace.statuses += response.code
                    response.handshake?.let { trace.tls += it.tlsVersion.javaName }
                }

                override fun responseBodyEnd(call: Call, byteCount: Long) {
                    trace(call).bytes += byteCount
                }
            }).build()
        val real = RadioBrowserStationRepository(RadioBrowserRemoteDataSource(RadioBrowserApiClient(BuildConfig.VERSION_NAME, calls = client)))
        val recording = RecordingRepository(real)
        withCache { directory ->
            val artwork = StationArtworkStore(directory)
            ui.app.stationArtworkForTest = artwork
            ui.app.stationRepositoryForTest = recording
            try {
                ActivityScenario.launch(MainActivity::class.java).use {
                    ui.text("Popular stations")
                    val countriesStarted = SystemClock.elapsedRealtime()
                    ui.click("Countries")
                    observe("countries", "Countries", recording, traces, ui, countriesStarted)
                    ui.capture("live-countries", "stage-1f4")
                    val countries = recording.countries.awaitResult()
                    val other = countries.filter { it.code != "PL" && ui.visible(it.name) }
                        .maxByOrNull { it.stationCount ?: 0 }
                    if (other != null) country(other, recording, traces, ui)
                    val poland = countries.firstOrNull { it.code == "PL" }
                    if (poland != null) {
                        val order = countries.sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, Country::code))
                        reveal(ui, poland.name, order.map(Country::name))
                        country(poland, recording, traces, ui, "live-country")
                    }
                    ui.click("Genres")
                    ui.text("Browse genres")
                    val jazzStarted = SystemClock.elapsedRealtime()
                    ui.click("Jazz")
                    observe("tag:jazz", "Jazz", recording, traces, ui, jazzStarted)
                    ui.capture("live-genre", "stage-1f4")
                    val smoothStarted = SystemClock.elapsedRealtime()
                    ui.click("Smooth Jazz")
                    observe("tag:smooth jazz", "Jazz", recording, traces, ui, smoothStarted)
                    ui.capture("live-subgenre", "stage-1f4")
                    ui.click("Back")
                    val rockStarted = SystemClock.elapsedRealtime()
                    ui.click("Rock")
                    observe("tag:rock", "Rock", recording, traces, ui, rockStarted)
                    ui.click("Back")
                    reveal(ui, "All Tags")
                    val tagsStarted = SystemClock.elapsedRealtime()
                    ui.click("All Tags")
                    observe("tags", "All Tags", recording, traces, ui, tagsStarted)
                    ui.capture("live-tags", "stage-1f4")
                    val entries = recording.tags.awaitResult()
                    val tag = entries.firstOrNull { it.key == "ambient" } ?: entries.first {
                        it.key !in setOf("rock", "jazz", "smooth jazz") && (it.stationCount ?: 0) > 0
                    }
                    replaceTagFilter(ui, tag.name)
                    val tagStarted = SystemClock.elapsedRealtime()
                    clickTagRow(ui, tag.name)
                    val picked = observe("tag:${tag.name}", tag.name, recording, traces, ui, tagStarted)
                    ui.capture("live-tag", "stage-1f4")
                    val searchStarted = SystemClock.elapsedRealtime()
                    ui.replace("jazz")
                    observe("search", "Search results", recording, traces, ui, searchStarted)
                    ui.capture("live-nested-search", "stage-1f4")
                    ui.click("Clear search")
                    ui.await { ui.visible(tag.name) && ui.nodes().any { row -> row.text?.toString() in picked.names } }
                    check(recording.count("tag:${tag.name}") == 1)
                    val stats = artwork.stats()
                    Log.i("TuneScapeBrowseLive", "restored=true nested_tag_reloads=0 artwork_requests=${stats.requests}" +
                        " artwork_decoded=${stats.decoded} artwork_memory_hits=${stats.memoryHits}" +
                        " peak_artwork_active=${stats.queue.peakActive} artwork_cancelled=${stats.queue.cancelled}")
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

    private fun country(
        country: Country,
        recording: RecordingRepository,
        traces: Map<String, NetworkTrace>,
        ui: SearchUiDriver,
        capture: String? = null,
    ) {
        val started = SystemClock.elapsedRealtime()
        ui.click(country.name)
        observe("country:${country.code}", country.name, recording, traces, ui, started)
        capture?.let { ui.capture(it, "stage-1f4") }
        ui.click("Back")
        ui.text("Countries")
    }

    private fun observe(
        key: String,
        title: String,
        recording: RecordingRepository,
        traces: Map<String, NetworkTrace>,
        ui: SearchUiDriver,
        started: Long,
    ): Observation {
        val result = try {
            recording.observation(key).awaitResult()
        } catch (failure: Exception) {
            val trace = traces[key]
            Log.i("TuneScapeBrowseLive", "operation_failure=$key mirror=${trace?.hosts.orEmpty().joinToString(",")}" +
                " status=${trace?.statuses.orEmpty().joinToString(",")} type=${failure.javaClass.simpleName}")
            throw failure
        }
        ui.await {
            ui.visible(title) && ui.nodes().any { row -> row.text?.toString() in result.names }
        }
        val trace = traces.getValue(key)
        check(trace.tls.isNotEmpty())
        val displayed = SystemClock.elapsedRealtime()
        Log.i("TuneScapeBrowseLive", "operation=$key mirror=${trace.hosts.joinToString(",")} attempts=${trace.hosts.size}" +
            " status=${trace.statuses.joinToString(",")} tls=${trace.tls.joinToString(",")} body_bytes=${trace.bytes.joinToString(",")}" +
            " mapped=${result.count} repository_ms=${result.elapsed} action_to_visible_ms=${displayed - started} visible=content")
        return result
    }

    private class NetworkTrace {
        val hosts = CopyOnWriteArrayList<String>()
        val statuses = CopyOnWriteArrayList<Int>()
        val tls = CopyOnWriteArrayList<String>()
        val bytes = CopyOnWriteArrayList<Long>()
    }

    private data class Observation(val count: Int, val names: Set<String>, val elapsed: Long)

    private class RecordingRepository(private val source: StationRepository) : StationRepository by source {
        private val observations = ConcurrentHashMap<String, CompletableDeferred<Observation>>()
        private val invocations = ConcurrentHashMap<String, AtomicInteger>()
        val countries = CompletableDeferred<List<Country>>()
        val tags = CompletableDeferred<List<StationTag>>()

        fun observation(key: String) = observations.computeIfAbsent(key) { CompletableDeferred() }
        fun count(key: String) = invocations[key]?.get() ?: 0

        override suspend fun getCountries() = record("countries", { it }, Country::name) {
            source.getCountries().also { countries.complete(it) }
        }
        override suspend fun getTags() = record("tags", { it }, StationTag::name) {
            source.getTags().also { tags.complete(it) }
        }

        override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
            val key = when (query) {
                StationQuery.Popular -> "popular"
                is StationQuery.ByName -> "search"
                is StationQuery.ByCountry -> "country:${query.country.code}"
                is StationQuery.ByTag -> "tag:${query.name}"
            }
            return record(key, StationPage::stations, RadioStation::name) {
                source.getStationPage(query, limit, offset).also { page ->
                    when (query) {
                        is StationQuery.ByCountry ->
                            check(page.stations.none { it.country?.code?.let { code -> code != query.country.code } == true })
                        is StationQuery.ByTag -> check(page.stations.all { query.name.lowercase(Locale.ROOT) in it.tags })
                        else -> Unit
                    }
                }
            }
        }

        private suspend fun <T, Row> record(key: String, rows: (T) -> List<Row>, name: (Row) -> String, load: suspend () -> T): T {
            invocations.computeIfAbsent(key) { AtomicInteger() }.incrementAndGet()
            val started = SystemClock.elapsedRealtime()
            try {
                return load().also { result ->
                    val items = rows(result)
                    observation(key).complete(Observation(items.size, items.mapTo(mutableSetOf(), name), SystemClock.elapsedRealtime() - started))
                }
            } catch (failure: Exception) {
                observation(key).completeExceptionally(failure)
                throw failure
            }
        }
    }
}

private fun <T> CompletableDeferred<T>.awaitResult(): T = runBlocking { withTimeout(24_000) { await() } }
