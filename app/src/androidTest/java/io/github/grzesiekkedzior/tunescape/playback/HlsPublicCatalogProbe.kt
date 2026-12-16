package io.github.grzesiekkedzior.tunescape.playback

import android.app.Instrumentation
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.test.core.app.ActivityScenario
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.PlaybackTestApplication
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackViewModel
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

private data class PublicHlsSample(val label: String, val name: String, val uuid: String, val hls: Boolean)

/** Opt-in observations through the current catalog, app ViewModel and private session. */
@OptIn(markerClass = [UnstableApi::class])
internal fun runHlsPublicCatalogProbe(instrumentation: Instrumentation) = runBlocking {
    val app = instrumentation.targetContext.applicationContext as PlaybackTestApplication
    val samples = listOf(
        PublicHlsSample("esradio-mp3", "esRadio Madrid", "80f3ff2f-3098-4471-b8a0-7e1bdd55ea13", false),
        PublicHlsSample("onda-madrid", "Onda Cero Madrid", "f689bded-29d7-41f4-866d-55e0e18591db", true),
        PublicHlsSample("esradio-aac", "esRadio Madrid", "08b873e3-b047-4239-9c21-f97827f87df7", false),
        PublicHlsSample("onda-sur", "Onda Cero Madrid Sur", "fb0909b1-8aa9-4b0f-9b9b-d2a7043a1595", true),
        PublicHlsSample("kral", "KRAL FM", "02b19b6c-e106-47ac-9628-39c5c5b591ac", true),
    )
    val matches = samples.groupBy { it.name }.flatMap { (name, group) ->
        val page = try {
            withTimeoutOrNull(17_000) {
                app.productionCatalog().getStationPage(StationQuery.ByName(name), limit = 100, offset = 0)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }
        group.map { sample -> sample to page?.stations?.find { it.id == sample.uuid } }
    }.toMap()
    val engines = mutableListOf<ExoPlayerPlaybackEngine>()
    val audio = ProgressiveAudioEvidence()
    val output = PlaybackOutputEvidence()
    val manifests = AtomicInteger()
    val segments = AtomicInteger()
    val bytes = java.util.concurrent.atomic.AtomicLong()
    app.engineForTest = {
        ExoPlayerPlaybackEngine(app).also { engine ->
            engines.add(engine)
            engine.addDiagnostics(audio, muted = true)
            engine.addDiagnostics(output)
            engine.addDiagnostics(object : AnalyticsListener {
                override fun onLoadCompleted(
                    eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData,
                ) {
                    if (mediaLoadData.dataType == C.DATA_TYPE_MANIFEST) manifests.incrementAndGet()
                    if (mediaLoadData.dataType == C.DATA_TYPE_MEDIA) segments.incrementAndGet()
                    bytes.addAndGet(loadEventInfo.bytesLoaded)
                }
            })
        }
    }
    try {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var model: PlaybackViewModel
            scenario.onActivity { model = ViewModelProvider.create(it)[PlaybackViewModel::class] }
            for (sample in samples) {
                val station = matches[sample]
                if (station == null) {
                    Log.i(HLS_AUDIT_TAG, "sample=${sample.label} catalog=exact_uuid_unavailable")
                    continue
                }
                val oldManifests = manifests.get()
                val oldSegments = segments.get()
                val oldBytes = bytes.get()
                val start = TimeSource.Monotonic.markNow()
                onProgressiveMain { model.play(station) }
                val engine = withTimeout(8_000) {
                    var value: ExoPlayerPlaybackEngine?
                    do {
                        value = onProgressiveMain { engines.lastOrNull { it.state.value.station?.id == station.id } }
                        if (value == null) delay(50)
                    } while (value == null)
                    value
                }
                val state = withTimeoutOrNull(18_000) {
                    engine.awaitProgressive {
                        it.station?.id == station.id && (it.phase == PlaybackPhase.Playing || it.failure != null)
                    }
                }
                val startupMs = start.elapsedNow().inWholeMilliseconds
                if (state?.phase == PlaybackPhase.Playing) {
                    val position = audio.awaitPosition()
                    if (sample.hls) withTimeoutOrNull(20_000) {
                        while (manifests.get() - oldManifests < 4) delay(100)
                    }
                    val rendered = output.currentRendered
                    val latest = onProgressiveMain { engine.state.value }
                    Log.i(HLS_AUDIT_TAG, "sample=${sample.label} catalog=exact_uuid phase=${latest.phase}" +
                        " startup_ms=$startupMs rendered=$rendered pos_ms=$position decoder=${audio.decoder}" +
                        " manifests=${manifests.get() - oldManifests} segments=${segments.get() - oldSegments}" +
                        " bytes=${bytes.get() - oldBytes} failure=${latest.failure}")
                    if (sample.hls && latest.phase == PlaybackPhase.Playing) {
                        onProgressiveMain { model.controlPlayer(StationControl.Pause) }
                        engine.awaitProgressive { it.phase == PlaybackPhase.Paused }
                        onProgressiveMain { model.controlPlayer(StationControl.Resume) }
                        val resumed = withTimeoutOrNull(16_000) { engine.awaitProgressive { it.phase == PlaybackPhase.Playing } }
                        Log.i(HLS_AUDIT_TAG, "sample=${sample.label} pause=true resume=${resumed?.phase}")
                    }
                } else {
                    Log.i(HLS_AUDIT_TAG, "sample=${sample.label} catalog=exact_uuid phase=${state?.phase}" +
                        " failure=${state?.failure} manifests=${manifests.get() - oldManifests}" +
                        " segments=${segments.get() - oldSegments} startup_ms=$startupMs")
                    onProgressiveMain(model::stop)
                }
            }
            onProgressiveMain(model::stop)
            withTimeout(10_000) {
                while (onProgressiveMain { model.state.value.station != null }) delay(50)
            }
            Log.i(HLS_AUDIT_TAG, "stop=true owners_created=${engines.size}")
        }
    } finally {
        app.engineForTest = null
    }
}

internal const val HLS_AUDIT_TAG = "TuneScapeHlsAudit"
