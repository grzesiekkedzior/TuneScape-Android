package io.github.grzesiekkedzior.tunescape.data.artwork

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.os.Build
import java.io.IOException
import java.nio.ByteBuffer
import java.util.zip.CRC32

internal enum class ArtworkVariant(val pixels: Int) { Thumbnail(128), Large(512) }

private const val MAX_SOURCE_AXIS = 2_048
private const val MAX_SOURCE_PIXELS = 4_194_304L
internal const val MAX_DISK_IMAGE = 1_100_000
private const val PNG = "image/png"
private const val JPEG = "image/jpeg"
private const val WEBP = "image/webp"
private val pngSignature = byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10)

internal fun decodeArtwork(
    encoded: EncodedArtwork,
    variant: ArtworkVariant,
    fromCache: Boolean = false,
): Bitmap? {
    val bytes = encoded.bytes
    if (bytes.size > if (fromCache) MAX_DISK_IMAGE else MAX_ARTWORK_BODY) return null
    val format = rasterFormat(bytes) ?: return null
    if (fromCache && format != PNG) return null
    val declared = encoded.contentType?.substringBefore(';')?.trim()?.lowercase()
    if (declared != null && declared != "application/octet-stream" && declared != format) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outMimeType != format) return null
    val width = bounds.outWidth
    val height = bounds.outHeight
    val target = variant.pixels
    if (!sourceFits(width, height) || (fromCache && (width > target || height > target))) return null
    var sample = 1
    while ((maxOf(width, height) + sample - 1) / sample > target) sample *= 2
    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                decoder.setTargetSampleSize(sample)
                // With no partial-image listener, the decoder rejects partial images.
            }
        } catch (_: IOException) {
            return null
        }
    } else {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = sample
            inScaled = false
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    }
    if (bitmap.width <= target && bitmap.height <= target && bitmap.allocationByteCount <= target * target * 4) {
        return bitmap
    }
    bitmap.recycle()
    return null
}

internal fun sourceFits(width: Int, height: Int): Boolean =
    width in 1..MAX_SOURCE_AXIS && height in 1..MAX_SOURCE_AXIS &&
        width.toLong() * height <= MAX_SOURCE_PIXELS

internal fun rasterFormat(bytes: ByteArray): String? = when {
    bytes.size >= 8 && pngSignature.indices.all { bytes[it] == pngSignature[it] } ->
        PNG.takeIf { validPng(bytes) }
    bytes.size >= 4 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() ->
        JPEG.takeIf { validJpeg(bytes) }
    bytes.size >= 20 && bytes.chunkName(0) == "RIFF" && bytes.chunkName(8) == "WEBP" ->
        WEBP.takeIf { validWebp(bytes) }
    else -> null
}

private fun validPng(bytes: ByteArray): Boolean {
    var offset = 8
    var hasPixels = false
    val crc = CRC32()
    while (offset <= bytes.size - 12) {
        val length = bytes.word(offset)
        if (length !in 0..(bytes.size - offset - 12)) return false
        val end = offset + length + 12
        crc.reset()
        crc.update(bytes, offset + 4, length + 4)
        if (crc.value.toInt() != bytes.word(end - 4)) return false
        val name = bytes.chunkName(offset + 4)
        if ((offset == 8) != (name == "IHDR") || (name == "IHDR" && length != 13)) return false
        when (name) {
            "IDAT" -> hasPixels = true
            "acTL", "fcTL", "fdAT" -> return false
            "IEND" -> return hasPixels && length == 0 && end == bytes.size
        }
        offset = end
    }
    return false
}

private fun validJpeg(bytes: ByteArray): Boolean {
    var offset = 2
    var scan = false
    var hasScan = false
    while (offset < bytes.size) {
        if (scan) {
            while (offset < bytes.size && bytes[offset] != 0xff.toByte()) offset++
        } else if (bytes[offset] != 0xff.toByte()) {
            return false
        }
        while (offset < bytes.size && bytes[offset] == 0xff.toByte()) offset++
        if (offset == bytes.size) return false
        val marker = bytes[offset++].toInt() and 255
        if (scan && (marker == 0 || marker in 0xd0..0xd7)) continue
        if (marker == 0xd9) return hasScan && offset == bytes.size
        if (marker == 0 || marker == 0xd8 || marker in 0xd0..0xd7 || offset > bytes.size - 2) return false
        val length = ((bytes[offset].toInt() and 255) shl 8) or (bytes[offset + 1].toInt() and 255)
        if (length !in 2..(bytes.size - offset)) return false
        scan = marker == 0xda
        hasScan = hasScan || scan
        offset += length
    }
    return false
}

private fun validWebp(bytes: ByteArray): Boolean {
    if (bytes.word(4, littleEndian = true) != bytes.size - 8) return false
    var offset = 12
    var hasPixels = false
    while (offset <= bytes.size - 8) {
        val length = bytes.word(offset + 4, littleEndian = true)
        if (length !in 0..(bytes.size - offset - 8)) return false
        when (bytes.chunkName(offset)) {
            "ANIM", "ANMF" -> return false
            "VP8X" -> if (length != 10 || bytes[offset + 8].toInt() and 2 != 0) return false
            "VP8 ", "VP8L" -> {
                if (length == 0 || hasPixels) return false
                hasPixels = true
            }
        }
        offset += 8 + length + (length and 1)
    }
    return hasPixels && offset == bytes.size
}

private fun ByteArray.chunkName(offset: Int): String = String(this, offset, 4, Charsets.US_ASCII)

private fun ByteArray.word(offset: Int, littleEndian: Boolean = false): Int {
    var result = 0
    for (index in 0..3) {
        val shift = if (littleEndian) index * 8 else (3 - index) * 8
        result = result or ((this[offset + index].toInt() and 255) shl shift)
    }
    return result
}
