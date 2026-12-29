package io.github.grzesiekkedzior.tunescape.ui

import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.BuildConfig
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.data.mapper.RadioBrowserMappingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkPolicy
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserRemoteDataSource
import io.github.grzesiekkedzior.tunescape.data.remote.radioBrowserHttpClient
import io.github.grzesiekkedzior.tunescape.data.repository.RadioBrowserStationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Response
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in observation of one actual Android request. The normal regression suite runs offline. */
class DiscoverLiveProbe {
    @Test
    fun observeOnePublicPopularPage() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveCatalog") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
        val hosts = CopyOnWriteArrayList<String>()
        val statuses = CopyOnWriteArrayList<Int>()
        val bytes = CopyOnWriteArrayList<Long>()
        val handshakes = CopyOnWriteArrayList<String>()
        val client = radioBrowserHttpClient(RadioBrowserNetworkPolicy(), System::currentTimeMillis).newBuilder()
            .eventListener(object : EventListener() {
                override fun callStart(call: Call) {
                    hosts += call.request().url.host
                }

                override fun secureConnectEnd(call: Call, handshake: Handshake?) {
                    handshake?.let { handshakes += it.tlsVersion.javaName }
                }

                override fun responseHeadersEnd(call: Call, response: Response) {
                    statuses += response.code
                }

                override fun responseBodyEnd(call: Call, byteCount: Long) {
                    bytes += byteCount
                }
            })
            .build()
        val real = RadioBrowserStationRepository(RadioBrowserRemoteDataSource(
            RadioBrowserApiClient(BuildConfig.VERSION_NAME, calls = client),
        ))
        val started = AtomicLong()
        val finished = CompletableDeferred<Observation>()
        app.stationRepositoryForTest = object : StationRepository by real {
            override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
                if (query != StationQuery.Popular || offset != 0) return real.getStationPage(query, limit, offset)
                check(started.compareAndSet(0L, SystemClock.elapsedRealtime()))
                try {
                    val result = real.getStationPage(query, limit, offset)
                    finished.complete(Observation(result.stations.firstOrNull()?.name, result.stations.size, "success",
                        SystemClock.elapsedRealtime() - started.get()))
                    return result
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    val outcome = when (failure) {
                        is RadioBrowserNetworkException -> "network.${failure.kind.name}"
                        is RadioBrowserDecodingException -> "decoding.${failure.kind.name}"
                        is RadioBrowserMappingException -> "mapping"
                        else -> "unexpected"
                    }
                    finished.complete(Observation(null, 0, outcome, SystemClock.elapsedRealtime() - started.get()))
                    throw failure
                }
            }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                val result = runBlocking { withTimeout(22_000) { finished.await() } }
                val start = started.get()
                val deadline = SystemClock.elapsedRealtime() + 6_000
                var visible = "unverified"
                var timeToVisible: Long? = null
                do {
                    val tree = instrumentation.uiAutomation.rootInActiveWindow?.let(::allNodes) ?: emptySequence()
                    val labels = tree.mapNotNull { it.text?.toString() }.toSet()
                    visible = when {
                        result.firstName != null && result.firstName in labels -> "content"
                        labels.any { it.startsWith("No popular stations") } -> "empty"
                        "Retry" in labels -> "error"
                        else -> "unverified"
                    }
                    if (visible != "unverified") {
                        timeToVisible = SystemClock.elapsedRealtime() - start
                        break
                    }
                    SystemClock.sleep(60)
                } while (SystemClock.elapsedRealtime() < deadline)
                val discovery = when {
                    hosts.isNotEmpty() -> "pass"
                    result.outcome == "network.DISCOVERY" -> "failure"
                    else -> "unverified"
                }
                Log.i(TAG, "outcome=${result.outcome} discovery=$discovery mirrors=${hosts.joinToString(",")}" +
                    " attempts=${hosts.size} tls=${handshakes.joinToString(",")} status=${statuses.joinToString(",")}" +
                    " body_bytes=${bytes.joinToString(",")} mapped=${result.mapped} request_ms=${result.requestMs}" +
                    " visible=$visible visible_ms=${timeToVisible ?: "n/a"}")
                check(visible != "unverified") { "No terminal Discover UI was observed." }
            }
        } finally {
            app.stationRepositoryForTest = null
            client.dispatcher.cancelAll()
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    private fun allNodes(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        for (index in 0 until node.childCount) node.getChild(index)?.let { yieldAll(allNodes(it)) }
    }

    private data class Observation(val firstName: String?, val mapped: Int, val outcome: String, val requestMs: Long)

    private companion object {
        const val TAG = "TuneScapeCatalogAudit"
    }
}
