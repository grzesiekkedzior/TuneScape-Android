package io.github.grzesiekkedzior.tunescape.playback.stream

import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import okhttp3.HttpUrl

internal const val TRADITIONAL_PLAYLIST_BYTES = 64 * 1024
internal const val HLS_MANIFEST_BYTES = 128 * 1024
internal const val HLS_SEGMENT_BYTES = 4 * 1024 * 1024
internal const val HLS_INIT_BYTES = 512 * 1024

internal enum class PlaylistSignature { M3u, Pls }

internal fun playlistSignature(prefix: ByteArray): PlaylistSignature? {
    val start = prefix.toString(Charsets.UTF_8).removePrefix("\uFEFF")
    fun beginsWithLine(marker: String) = start.startsWith(marker, ignoreCase = true) &&
        (start.length == marker.length || start[marker.length] in "\r\n")
    return when {
        beginsWithLine("#EXTM3U") || start.startsWith("http://", true) || start.startsWith("https://", true) ->
            PlaylistSignature.M3u
        beginsWithLine("[playlist]") -> PlaylistSignature.Pls
        else -> null
    }
}

internal fun playlistLines(bytes: ByteArray, lineLimit: Int): List<String> {
    val decoded = try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
    } catch (_: CharacterCodingException) {
        throw StreamException(Kind.InvalidPlaylist)
    }
    val lines = decoded.lineSequence().take(lineLimit + 1).toList()
    if (lines.size > lineLimit || lines.any { line -> line.any { it.isISOControl() && it != '\t' } }) {
        throw StreamException(Kind.InvalidPlaylist)
    }
    return lines
}

internal fun isHls(lines: List<String>): Boolean =
    lines.any { it.trimStart().startsWith("#EXT-X-", ignoreCase = true) }

internal fun traditionalEntries(bytes: ByteArray, signature: PlaylistSignature, base: HttpUrl): List<HttpUrl> {
    if (bytes.size > TRADITIONAL_PLAYLIST_BYTES) throw StreamException(Kind.InvalidPlaylist)
    val all = playlistLines(bytes, 512)
    val lines = if (all.firstOrNull().equals("#EXTM3U", true) || signature == PlaylistSignature.Pls) all.drop(1) else all
    val entries = if (signature == PlaylistSignature.M3u) {
        lines.map(String::trim).filter { it.isNotEmpty() && !it.startsWith('#') }
    } else {
        parsePls(lines)
    }
    if (entries.isEmpty() || entries.size > 16) throw StreamException(Kind.InvalidPlaylist)
    return entries.mapNotNull { entry ->
        try {
            StreamUrlPolicy.reference(base, entry)
        } catch (failure: StreamException) {
            // A station list can mix unsupported formats with usable HTTP entries.
            if (failure.failure.kind == Kind.UnsupportedScheme || failure.failure.kind == Kind.InvalidPlaylist) null
            else throw failure
        }
    }.distinct().ifEmpty { throw StreamException(Kind.InvalidPlaylist) }
}

private fun parsePls(lines: List<String>): List<String> {
    val files = sortedMapOf<Int, String>()
    var declared: Int? = null
    for (line in lines.map(String::trim)) {
        if (line.isEmpty() || line.first() in "#;") continue
        if (line.startsWith('[') || '=' !in line) throw StreamException(Kind.InvalidPlaylist)
        val name = line.substringBefore('=').trim()
        val value = line.substringAfter('=').trim()
        if (name.equals("NumberOfEntries", true)) {
            if (declared != null) throw StreamException(Kind.InvalidPlaylist)
            declared = value.toIntOrNull()?.takeIf { it in 1..16 } ?: throw StreamException(Kind.InvalidPlaylist)
        }
        if (!name.startsWith("File", true)) continue
        val index = name.substring(4).toIntOrNull()?.takeIf { it > 0 } ?: throw StreamException(Kind.InvalidPlaylist)
        if (value.isBlank() || files.put(index, value) != null || files.size > 16) {
            throw StreamException(Kind.InvalidPlaylist)
        }
    }
    if (declared != null && declared != files.size) throw StreamException(Kind.InvalidPlaylist)
    return files.values.toList()
}

internal fun InputStream.readStreamLimit(limit: Int, failure: Kind, prefix: ByteArray = byteArrayOf()): ByteArray {
    if (prefix.size > limit) throw StreamException(failure)
    val output = ByteArrayOutputStream(minOf(8_192, limit))
    output.write(prefix)
    val buffer = ByteArray(8_192)
    while (true) {
        val count = read(buffer, 0, minOf(buffer.size, limit - output.size() + 1))
        if (count < 0) return output.toByteArray()
        if (count == 0 || count > limit - output.size()) throw StreamException(failure)
        output.write(buffer, 0, count)
    }
}
