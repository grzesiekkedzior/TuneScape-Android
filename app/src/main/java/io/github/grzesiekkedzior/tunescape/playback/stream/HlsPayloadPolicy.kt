package io.github.grzesiekkedzior.tunescape.playback.stream

import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind

/** Validate resource framing before Media3 sizes its extractor buffers. */
internal fun validateHlsPayload(bytes: ByteArray) {
    val offset = packedAudioOffset(bytes)
    if (offset + 2 <= bytes.size && bytes.u8(offset) == 0xff && bytes.u8(offset + 1) and 0xf6 == 0xf0) return
    if (offset == 0 && bytes.size >= 188 && bytes.size % 188 == 0 &&
        (0 until bytes.size step 188).all { bytes.u8(it) == 0x47 }
    ) return
    if (offset == 0 && bytes.size >= 8 && bytes.ascii(4, 4) in mp4Start) {
        FragmentedAudioBounds(bytes).check()
        return
    }
    throw StreamException(Kind.UnsupportedMedia)
}

private fun packedAudioOffset(bytes: ByteArray): Int {
    var offset = 0
    while (offset + 3 <= bytes.size && bytes.ascii(offset, 3) == "ID3") {
        if (offset + 10 > bytes.size) invalidMedia()
        var length = 0
        for (index in offset + 6 until offset + 10) {
            val part = bytes.u8(index)
            if (part > 127) invalidMedia()
            length = (length shl 7) or part
        }
        if (length > bytes.size - offset - 10 || offset + 10 + length > 64 * 1024) invalidMedia()
        offset += 10 + length
    }
    return offset
}

private val mp4Start = setOf("ftyp", "styp", "sidx", "moov", "moof", "emsg", "free", "prft")
private val mp4Containers = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "dinf", "mvex", "moof", "traf")
private val emptyInitTables = setOf("stts", "stsc", "stco", "co64", "ctts", "stss")
private val encryptedBoxes = setOf("pssh", "sinf", "tenc", "senc", "saiz", "saio", "sgpd", "sbgp", "uuid")

private class FragmentedAudioBounds(private val bytes: ByteArray) {
    private var boxes = 0
    private var samples = 0L

    fun check() = scan(0, bytes.size, 0)

    private fun scan(start: Int, end: Int, depth: Int) {
        if (depth > 8) invalidMedia()
        var position = start
        while (position < end) {
            if (++boxes > 512 || end - position < 8) invalidMedia()
            val size = bytes.u32(position)
            // This subset uses ordinary, explicit 32-bit box lengths.
            if (size !in 8..(end - position).toLong()) invalidMedia()
            val next = position + size.toInt()
            val type = bytes.ascii(position + 4, 4)
            val data = position + 8
            fun field(relative: Int): Long {
                if (next - data < relative + 4) invalidMedia()
                return bytes.u32(data + relative)
            }
            when (type) {
                in encryptedBoxes -> throw StreamException(Kind.EncryptedStream)
                in mp4Containers -> scan(data, next, depth + 1)
                in emptyInitTables -> if (field(4) != 0L) invalidMedia()
                "stsz", "stz2" -> if (field(8) != 0L) invalidMedia()
                "stsd" -> {
                    if (field(4) != 1L || next - data < 16 || field(8) != (next - data - 8).toLong()) invalidMedia()
                    when (bytes.ascii(data + 12, 4)) {
                        "enca", "encv" -> throw StreamException(Kind.EncryptedStream)
                        "mp4a" -> Unit
                        else -> throw StreamException(Kind.UnsupportedHlsFeature)
                    }
                }
                "hdlr" -> {
                    field(8)
                    if (bytes.ascii(data + 8, 4) != "soun") throw StreamException(Kind.UnsupportedHlsFeature)
                }
                "trun" -> {
                    samples += field(4)
                    if (samples > 16_384L) invalidMedia()
                }
                "elst" -> if (field(4) > 4L) invalidMedia()
            }
            position = next
        }
    }
}

private fun ByteArray.ascii(offset: Int, count: Int): String = String(this, offset, count, Charsets.US_ASCII)
private fun ByteArray.u8(offset: Int): Int = this[offset].toInt() and 0xff
private fun ByteArray.u32(offset: Int): Long =
    (u8(offset).toLong() shl 24) or (u8(offset + 1).toLong() shl 16) or
        (u8(offset + 2).toLong() shl 8) or u8(offset + 3).toLong()

private fun invalidMedia(): Nothing = throw StreamException(Kind.InvalidMedia)
