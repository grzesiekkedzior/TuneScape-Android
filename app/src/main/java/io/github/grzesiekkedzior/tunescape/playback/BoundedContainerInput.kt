package io.github.grzesiekkedzior.tunescape.playback

import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ForwardingExtractorInput
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamException
import java.io.EOFException
import java.nio.ByteBuffer

internal const val MAX_CONTAINER_HEADERS = 256 * 1024
internal const val MAX_CONTAINER_READ = 512 * 1024

internal fun invalidContainer(): Nothing = throw StreamException(Kind.InvalidMedia)

/** Peek the leading ID3 headers before an extractor can reserve space from their lengths. */
@OptIn(markerClass = [UnstableApi::class])
internal fun checkLeadingId3(input: ExtractorInput) {
    val bounded = BoundedContainerInput(input, MAX_CONTAINER_HEADERS)
    val header = ByteArray(10)
    while (bounded.peekFully(header, 0, 3, true)) {
        if (!header.hasSignature(0, "ID3")) {
            val audioStart = bounded.peekPosition - 3 - bounded.position
            bounded.resetPeekPosition()
            bounded.advancePeekPosition(audioStart.toInt())
            return
        }
        bounded.peekFully(header, 3, 7)
        var length = 0
        for (index in 6..9) {
            val byte = header[index].unsigned
            if (byte > 127) invalidContainer()
            length = (length shl 7) or byte
        }
        bounded.advancePeekPosition(length)
    }
}

/** Cap the furthest position during one synchronous parser call, including lookahead. */
@OptIn(markerClass = [UnstableApi::class])
internal class BoundedContainerInput(input: ExtractorInput, limit: Int) : ForwardingExtractorInput(input) {
    private val start = input.position
    private val budget = limit.toLong()

    private fun checkRange(position: Long, length: Int) {
        if (length < 0 || position - start > budget - length) invalidContainer()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        checkRange(position, length)
        return super.read(buffer, offset, length)
    }

    override fun readFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
        checkRange(position, length)
        return super.readFully(target, offset, length, allowEndOfInput)
    }

    override fun readFully(target: ByteArray, offset: Int, length: Int) {
        readFully(target, offset, length, false)
    }

    override fun skip(length: Int): Int {
        checkRange(position, length)
        return super.skip(length)
    }

    override fun skipFully(length: Int, allowEndOfInput: Boolean): Boolean {
        checkRange(position, length)
        return super.skipFully(length, allowEndOfInput)
    }

    override fun skipFully(length: Int) {
        skipFully(length, false)
    }

    override fun peek(target: ByteArray, offset: Int, length: Int): Int {
        checkRange(peekPosition, length)
        return super.peek(target, offset, length)
    }

    override fun peekFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
        checkRange(peekPosition, length)
        return super.peekFully(target, offset, length, allowEndOfInput)
    }

    override fun peekFully(target: ByteArray, offset: Int, length: Int) {
        peekFully(target, offset, length, false)
    }

    override fun advancePeekPosition(length: Int, allowEndOfInput: Boolean): Boolean {
        checkRange(peekPosition, length)
        return super.advancePeekPosition(length, allowEndOfInput)
    }

    override fun advancePeekPosition(length: Int) {
        advancePeekPosition(length, false)
    }
}

@OptIn(markerClass = [UnstableApi::class])
internal fun validateFlacHeaders(input: ExtractorInput) = checkedHeaders {
    val header = ByteArray(4)
    repeat(64) { index ->
        input.peekFully(header, 0, header.size)
        val type = header[0].unsigned and 0x7f
        val length = header.flacBlockLength()
        if (index == 0) {
            if (type != 0 || length != 34) invalidContainer()
        } else if (type == 0 || type == 127) {
            invalidContainer()
        }
        when (type) {
            3 -> {
                if (length % 18 != 0) invalidContainer()
                input.advancePeekPosition(length)
            }
            4 -> {
                if (length > MAX_CONTAINER_HEADERS) invalidContainer()
                val comments = ByteArray(length)
                input.peekFully(comments, 0, length)
                validateComments(comments, 0)
            }
            else -> input.advancePeekPosition(length)
        }
        if (header[0].unsigned and 0x80 != 0) return@checkedHeaders
    }
    invalidContainer()
}

@OptIn(markerClass = [UnstableApi::class])
internal fun validateOggHeaders(input: ExtractorInput): Boolean = checkedHeaders {
    val packets = OggHeaderPackets(BoundedContainerInput(input, MAX_CONTAINER_HEADERS))
    val identification = packets.next()
    when {
        identification.hasSignature(1, "vorbis") && identification.first() == 1.toByte() -> {
            val comments = packets.next()
            if (!comments.hasSignature(1, "vorbis") || comments.first() != 3.toByte()) invalidContainer()
            validateComments(comments, 7)
        }
        identification.hasSignature(0, "OpusHead") -> {
            val comments = packets.next()
            if (comments.hasSignature(0, "OpusTags")) validateComments(comments, 8)
            else if (comments.hasSignature(0, "OpusHead")) invalidContainer()
        }
        identification.hasSignature(1, "FLAC") && identification.first() == 0x7f.toByte() -> {
            if (identification.size != 51 || !identification.hasSignature(9, "fLaC") ||
                identification[13].unsigned and 0x7f != 0 || identification.flacBlockLength(13) != 34
            ) invalidContainer()
            val count = (identification[7].unsigned shl 8) or identification[8].unsigned
            if (count > 16) invalidContainer()
            repeat(count) {
                val block = packets.next()
                if (block.size < 4 || block.flacBlockLength() != block.size - 4) invalidContainer()
                val type = block[0].unsigned and 0x7f
                if (type == 0 || type == 127 || type == 3 && (block.size - 4) % 18 != 0) invalidContainer()
                if (type == 4) validateComments(block, 4)
            }
            val firstFrame = packets.next()
            if (firstFrame.size < 2 || firstFrame[0].unsigned != 0xff ||
                firstFrame[1].unsigned and 0xfe != 0xf8
            ) invalidContainer()
        }
        else -> return@checkedHeaders false
    }
    true
}

/** Peek only at startup packets, preserving the original bytes for Media3. */
@OptIn(markerClass = [UnstableApi::class])
private class OggHeaderPackets(private val input: ExtractorInput) {
    private val page = ByteArray(27)
    private val laces = ByteArray(255)
    private val packet = ByteArray(MAX_CONTAINER_HEADERS)
    private var segments = 0
    private var segment = 0
    private var serial: Long? = null

    fun next(): ByteArray {
        var size = 0
        while (true) {
            if (segment == segments) readPage(continuation = size != 0)
            val length = laces[segment++].unsigned
            if (length > packet.size - size) invalidContainer()
            input.peekFully(packet, size, length)
            size += length
            if (length < 255) return packet.copyOf(size)
        }
    }

    private fun readPage(continuation: Boolean) {
        input.peekFully(page, 0, page.size)
        if (!page.hasSignature(0, "OggS") || page[4] != 0.toByte()) invalidContainer()
        val flags = page[5].unsigned
        val nextSerial = page.littleEndianInt(14)
        if (serial == null) {
            if (flags and 2 == 0) invalidContainer()
            serial = nextSerial
        } else if (serial != nextSerial || flags and 2 != 0) {
            invalidContainer()
        }
        if ((flags and 1 != 0) != continuation) invalidContainer()
        segments = page.last().unsigned
        if (segments == 0) invalidContainer()
        segment = 0
        input.peekFully(laces, 0, segments)
    }
}

private inline fun <T> checkedHeaders(read: () -> T): T = try {
    read()
} catch (_: EOFException) {
    invalidContainer()
}

private fun validateComments(bytes: ByteArray, start: Int) {
    var offset = start
    fun nextLength(): Int {
        if (bytes.size - offset < 4) invalidContainer()
        val length = bytes.littleEndianInt(offset)
        offset += 4
        if (length > bytes.size - offset) invalidContainer()
        return length.toInt()
    }
    val vendorLength = nextLength()
    offset += vendorLength
    val comments = nextLength()
    if (comments > minOf(1024, (bytes.size - offset) / 4)) invalidContainer()
    repeat(comments) {
        val length = nextLength()
        val end = offset + length
        val separator = (offset until end).firstOrNull { bytes[it] == '='.code.toByte() } ?: invalidContainer()
        val key = "METADATA_BLOCK_PICTURE"
        if (separator - offset == key.length && bytes.hasSignature(offset, key)) {
            validateEmbeddedPicture(bytes, separator + 1, end)
        }
        offset += length
    }
}

// Media3 parses picture comments during track discovery. Check each declared field before it allocates.
private fun validateEmbeddedPicture(bytes: ByteArray, start: Int, end: Int) {
    val decoded = try {
        Base64.decode(bytes, start, end - start, Base64.DEFAULT)
    } catch (_: IllegalArgumentException) {
        invalidContainer()
    }
    val block = ByteBuffer.wrap(decoded)
    if (block.remaining() < 32) invalidContainer()
    block.int // Picture type
    repeat(2) { // MIME type and description
        if (block.remaining() < Int.SIZE_BYTES) invalidContainer()
        val length = block.int
        if (length !in 0..block.remaining()) invalidContainer()
        block.position(block.position() + length)
    }
    if (block.remaining() < 20) invalidContainer()
    block.position(block.position() + 16) // Dimensions, depth and palette size
    val imageLength = block.int
    if (imageLength != block.remaining()) invalidContainer()
}

private fun ByteArray.flacBlockLength(offset: Int = 0): Int =
    (this[offset + 1].unsigned shl 16) or (this[offset + 2].unsigned shl 8) or this[offset + 3].unsigned

private fun ByteArray.littleEndianInt(offset: Int): Long =
    this[offset].unsigned.toLong() or (this[offset + 1].unsigned.toLong() shl 8) or
        (this[offset + 2].unsigned.toLong() shl 16) or (this[offset + 3].unsigned.toLong() shl 24)

private fun ByteArray.hasSignature(offset: Int, signature: String): Boolean =
    size - offset >= signature.length && signature.indices.all { this[offset + it].unsigned == signature[it].code }

private val Byte.unsigned: Int get() = toInt() and 0xff
