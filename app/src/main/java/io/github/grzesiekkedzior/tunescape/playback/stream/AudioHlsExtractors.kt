package io.github.grzesiekkedzior.tunescape.playback.stream

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaChunkExtractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.TrackOutput
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind

@OptIn(markerClass = [UnstableApi::class])
internal class AudioHlsExtractors : HlsExtractorFactory {
    private val source = DefaultHlsExtractorFactory()

    override fun createExtractor(
        uri: Uri,
        format: Format,
        muxedCaptionFormats: List<Format>?,
        timestampAdjuster: TimestampAdjuster,
        responseHeaders: Map<String, List<String>>,
        sniffingExtractorInput: ExtractorInput,
        playerId: PlayerId,
    ): HlsMediaChunkExtractor =
        AudioChunk(source.createExtractor(uri, format, muxedCaptionFormats, timestampAdjuster,
            responseHeaders, sniffingExtractorInput, playerId))

    private class AudioChunk(private val extractor: HlsMediaChunkExtractor) : HlsMediaChunkExtractor by extractor {
        override fun init(extractorOutput: ExtractorOutput) {
            extractor.init(object : ExtractorOutput by extractorOutput {
                override fun track(id: Int, type: Int): TrackOutput {
                    if (type != C.TRACK_TYPE_AUDIO && type != C.TRACK_TYPE_METADATA) {
                        throw StreamException(Kind.UnsupportedHlsFeature)
                    }
                    val output = extractorOutput.track(id, type)
                    return object : TrackOutput by output {
                        override fun format(format: Format) {
                            if (format.drmInitData != null) throw StreamException(Kind.EncryptedStream)
                            if (MimeTypes.isVideo(format.sampleMimeType)) throw StreamException(Kind.UnsupportedHlsFeature)
                            output.format(format)
                        }

                        override fun sampleMetadata(
                            timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?,
                        ) {
                            if (cryptoData != null) throw StreamException(Kind.EncryptedStream)
                            output.sampleMetadata(timeUs, flags, size, offset, null)
                        }
                    }
                }
            })
        }

        override fun recreate(): HlsMediaChunkExtractor = AudioChunk(extractor.recreate())
    }
}
