package io.github.grzesiekkedzior.tunescape.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ForwardingExtractor
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.flac.FlacExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.ogg.OggExtractor
import androidx.media3.extractor.ts.AdtsExtractor
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamException
import java.io.EOFException

@OptIn(markerClass = [UnstableApi::class])
internal object ProgressiveStreamExtractors : ExtractorsFactory {
    override fun createExtractors(): Array<Extractor> = arrayOf(
        BoundedOggExtractor(),
        BoundedFlacExtractor(),
        LeadingAdtsExtractor(),
        PlaylistAwareMp3Extractor(),
        AdtsExtractor(),
    )
}

@OptIn(markerClass = [UnstableApi::class])
private class PlaylistAwareMp3Extractor : ForwardingExtractor(
    Mp3Extractor(Mp3Extractor.FLAG_DISABLE_ID3_METADATA or Mp3Extractor.FLAG_DISABLE_ARTWORK_METADATA),
) {
    override fun sniff(input: ExtractorInput): Boolean {
        rejectHls(input)
        input.resetPeekPosition()
        checkLeadingId3(input)
        input.resetPeekPosition()
        return super.sniff(input)
    }

    // This probe never supplies a MediaSource or resolves a playlist reference.
    private fun rejectHls(input: ExtractorInput) {
        val signature = ByteArray(7)
        if (!input.peekFully(signature, 0, signature.size, true)) return
        if (signature[0] == 0xef.toByte() && signature[1] == 0xbb.toByte() && signature[2] == 0xbf.toByte()) {
            input.resetPeekPosition()
            input.advancePeekPosition(3)
            input.peekFully(signature, 0, signature.size)
        }
        if (!signature.contentEquals("#EXTM3U".encodeToByteArray())) return

        val line = StringBuilder()
        val next = ByteArray(1)
        var firstLine = true
        repeat(4096) {
            if (!input.peekFully(next, 0, 1, true)) return
            when (val char = (next[0].toInt() and 0xff).toChar()) {
                '\n' -> {
                    if (firstLine && line.isNotEmpty()) return
                    if (!firstLine && hlsDirectives.any { line.startsWith(it) && line.length > it.length }) {
                        throw StreamException(Kind.UnsupportedProtocol)
                    }
                    firstLine = false
                    line.setLength(0)
                }
                '\r' -> Unit
                else -> line.append(char)
            }
        }
    }

    private companion object {
        val hlsDirectives = listOf("#EXT-X-STREAM-INF:", "#EXT-X-TARGETDURATION:", "#EXT-X-MEDIA-SEQUENCE:")
    }
}

@OptIn(markerClass = [UnstableApi::class])
private class LeadingAdtsExtractor : ForwardingExtractor(AdtsExtractor()) {
    override fun sniff(input: ExtractorInput): Boolean {
        // MP3 can otherwise scan 128 KiB before the ADTS extractor sees a slow live stream.
        checkLeadingId3(input)
        val sync = ByteArray(2)
        if (!input.peekFully(sync, 0, sync.size, true) ||
            sync[0] != 0xff.toByte() || sync[1].toInt() and 0xf6 != 0xf0
        ) return false
        input.resetPeekPosition()
        return super.sniff(BoundedContainerInput(input, MAX_CONTAINER_HEADERS))
    }
}

@OptIn(markerClass = [UnstableApi::class])
private class BoundedOggExtractor : BoundedContainerExtractor(OggExtractor()) {
    override fun sniff(input: ExtractorInput): Boolean {
        val marker = ByteArray(4)
        if (!input.peekFully(marker, 0, marker.size, true) ||
            !marker.contentEquals("OggS".encodeToByteArray())
        ) return false
        input.resetPeekPosition()
        if (!super.sniff(input)) throw StreamException(Kind.UnsupportedMedia)
        input.resetPeekPosition()
        return validateOggHeaders(input)
    }
}

@OptIn(markerClass = [UnstableApi::class])
private class BoundedFlacExtractor : BoundedContainerExtractor(
    FlacExtractor(FlacExtractor.FLAG_DISABLE_ID3_METADATA or FlacExtractor.FLAG_DISABLE_ARTWORK_METADATA),
) {
    private var frameOutput: BoundedFlacFrameOutput? = null

    override fun init(output: ExtractorOutput) {
        super.init(object : ExtractorOutput by output {
            override fun track(id: Int, type: Int): TrackOutput =
                BoundedFlacFrameOutput(output.track(id, type)).also { frameOutput = it }
        })
    }

    override fun seek(position: Long, timeUs: Long) {
        frameOutput?.reset()
        super.seek(position, timeUs)
    }

    override fun sniff(input: ExtractorInput): Boolean {
        val bounded = BoundedContainerInput(input, MAX_CONTAINER_HEADERS)
        val marker = ByteArray(4)
        if (!bounded.peekFully(marker, 0, marker.size, true) ||
            !marker.contentEquals("fLaC".encodeToByteArray())
        ) return false
        bounded.resetPeekPosition()
        if (!super.sniff(bounded)) return false
        validateFlacHeaders(bounded)
        return true
    }
}

@OptIn(markerClass = [UnstableApi::class])
private class BoundedFlacFrameOutput(private val output: TrackOutput) : TrackOutput by output {
    private var bytesSinceFrame = 0

    fun reset() { bytesSinceFrame = 0 }

    override fun sampleData(data: ParsableByteArray, length: Int) =
        sampleData(data, length, TrackOutput.SAMPLE_DATA_PART_MAIN)

    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
        // The native extractor streams bytes to the track before finding the next frame boundary.
        if (length < 0 || length > MAX_FLAC_FRAME - bytesSinceFrame) invalidContainer()
        bytesSinceFrame += length
        output.sampleData(data, length, sampleDataPart)
    }

    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
        output.sampleMetadata(timeUs, flags, size, offset, cryptoData)
        bytesSinceFrame = offset
    }

    private companion object { const val MAX_FLAC_FRAME = 1024 * 1024 }
}

@OptIn(markerClass = [UnstableApi::class])
private abstract class BoundedContainerExtractor(delegate: Extractor) : ForwardingExtractor(delegate) {
    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int =
        try {
            super.read(BoundedContainerInput(input, MAX_CONTAINER_READ), seekPosition)
        } catch (_: EOFException) {
            invalidContainer()
        } catch (_: IndexOutOfBoundsException) {
            invalidContainer()
        } catch (_: IllegalArgumentException) {
            invalidContainer()
        }
}
