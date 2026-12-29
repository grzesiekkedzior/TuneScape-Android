package io.github.grzesiekkedzior.tunescape.playback

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.metadata.MetadataRenderer
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.extractor.metadata.icy.IcyInfo

/**
 * Media3's default metadata listener attributes a posted callback to the then-current media item.
 * Bind the upstream decoder's output to its renderer period on the playback thread instead.
 */
@OptIn(markerClass = [UnstableApi::class])
internal class IcyRenderersFactory(
    context: Context,
    private val emitTitle: (Long, PlaybackMetadata?) -> Unit,
) : DefaultRenderersFactory(context) {
    override fun buildMetadataRenderers(
        context: Context,
        output: MetadataOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        var timeline = Timeline.EMPTY
        var periodId: MediaPeriodId? = null
        val period = Timeline.Period()
        val window = Timeline.Window()
        // A null output looper delivers the decoded item synchronously from render().
        val renderer = MetadataRenderer({ metadata ->
            val index = periodId?.let { timeline.getIndexOfPeriod(it.periodUid) } ?: -1
            if (index >= 0) {
                val generation = timeline.getWindow(timeline.getPeriod(index, period).windowIndex, window)
                    .mediaItem.mediaId.toLongOrNull()
                if (generation != null) {
                    for (i in 0 until metadata.length()) {
                        (metadata.get(i) as? IcyInfo)?.title?.let { raw ->
                            emitTitle(generation, sanitizeIcyTitle(raw)?.let(::PlaybackMetadata))
                        }
                    }
                }
            }
        }, null)
        out.add(object : ForwardingRenderer(renderer) {
            override fun setTimeline(value: Timeline) {
                timeline = value
                super.setTimeline(value)
            }

            override fun enable(
                configuration: RendererConfiguration,
                formats: Array<out Format>,
                stream: SampleStream,
                positionUs: Long,
                joining: Boolean,
                mayRenderStartOfStream: Boolean,
                startPositionUs: Long,
                offsetUs: Long,
                mediaPeriodId: MediaPeriodId,
            ) {
                periodId = mediaPeriodId
                super.enable(configuration, formats, stream, positionUs, joining, mayRenderStartOfStream,
                    startPositionUs, offsetUs, mediaPeriodId)
            }

            override fun replaceStream(
                formats: Array<out Format>,
                stream: SampleStream,
                startPositionUs: Long,
                offsetUs: Long,
                mediaPeriodId: MediaPeriodId,
            ) {
                // MetadataRenderer can otherwise carry unread metadata into the next period.
                if (periodId != mediaPeriodId) super.resetPosition(startPositionUs, false)
                periodId = mediaPeriodId
                super.replaceStream(formats, stream, startPositionUs, offsetUs, mediaPeriodId)
            }

            override fun disable() {
                periodId = null
                super.disable()
            }
        })
    }
}
