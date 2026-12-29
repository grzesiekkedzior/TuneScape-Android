package io.github.grzesiekkedzior.tunescape.playback.stream

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.okhttp.OkHttpDataSource
import io.github.grzesiekkedzior.tunescape.BuildConfig
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.classifyPlaybackFailure
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import okhttp3.HttpUrl

internal val streamUserAgent: String = "TuneScape/${BuildConfig.VERSION_NAME}"

@OptIn(markerClass = [UnstableApi::class])
internal class PlaybackSourceResolver(private val calls: StreamCalls) {
    private val factory = OkHttpDataSource.Factory(calls).setUserAgent(streamUserAgent)
    private val visited = mutableSetOf<HttpUrl>()
    private var playlistBytes = 0
    private var childRequests = 0

    fun resolve(url: HttpUrl): ResolvedStream = resolve(url, 0)

    private fun resolve(url: HttpUrl, depth: Int): ResolvedStream {
        if (!visited.add(url)) throw StreamException(Kind.InvalidPlaylist)
        val source = factory.createDataSource()
        var handedOff = false
        val candidates: List<HttpUrl>
        try {
            val length = source.open(DataSpec.Builder().setUri(url.toString())
                .setHttpRequestHeaders(mapOf("Icy-MetaData" to "1")).setFlags(DataSpec.FLAG_ALLOW_GZIP).build())
            val finalUrl = StreamUrlPolicy.parse(checkNotNull(source.uri).toString())
            if (finalUrl != url && !visited.add(finalUrl)) throw StreamException(Kind.InvalidPlaylist)
            val prefix = source.readPrefix()
            val marker = playlistSignature(prefix)
            if (marker == null) {
                val prepared = PreparedProgressive(source, prefix, length)
                if (!calls.retainPrepared(prepared)) throw StreamException(Kind.ConnectionFailure)
                handedOff = true
                return ResolvedStream.Progressive(finalUrl, DataSource.Factory {
                    ProgressiveHandoff(calls, finalUrl, prepared, factory)
                })
            }
            if (source.responseCode != 200) throw StreamException(Kind.InvalidPlaylist)
            val input = object : InputStream() {
                override fun read(): Int {
                    val single = ByteArray(1)
                    return if (read(single, 0, 1) < 0) -1 else single[0].toInt() and 0xff
                }
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = source.read(buffer, offset, length)
            }
            val traditionalLimit = minOf(TRADITIONAL_PLAYLIST_BYTES, 2 * TRADITIONAL_PLAYLIST_BYTES - playlistBytes)
            val bytes = if (marker == PlaylistSignature.Pls) {
                if (depth >= 2) throw StreamException(Kind.InvalidPlaylist)
                input.readStreamLimit(traditionalLimit, Kind.InvalidPlaylist, prefix)
            } else {
                input.readM3u(prefix, traditionalLimit)
            }
            if (marker == PlaylistSignature.M3u && isHls(playlistLines(bytes, 1024))) {
                return ResolvedStream.Hls(finalUrl, bytes)
            }
            if (depth >= 2) throw StreamException(Kind.InvalidPlaylist)
            playlistBytes += bytes.size
            candidates = traditionalEntries(bytes, marker, finalUrl)
        } finally {
            if (!handedOff) source.close()
        }

        var unavailable: IOException? = null
        for (candidate in candidates) {
            if (childRequests == 2) break
            childRequests++
            try {
                return resolve(candidate, depth + 1)
            } catch (failure: IOException) {
                if (classifyPlaybackFailure(failure).kind != Kind.StationUnavailable) throw failure
                unavailable = failure
            }
        }
        throw unavailable ?: StreamException(Kind.InvalidPlaylist)
    }

    private fun DataSource.readPrefix(): ByteArray {
        val buffer = ByteArray(16)
        var read = 0
        while (read < buffer.size) {
            val count = read(buffer, read, buffer.size - read)
            if (count < 0) break
            read += count
        }
        return buffer.copyOf(read)
    }

    private fun InputStream.readM3u(prefix: ByteArray, traditionalLimit: Int): ByteArray {
        val head = ByteArray(maxOf(prefix.size, traditionalLimit))
        prefix.copyInto(head)
        var size = prefix.size
        while (size < head.size) {
            val count = read(head, size, head.size - size)
            if (count < 0) return head.copyOf(size)
            size += count
        }
        // Only HLS syntax in the bounded probe can change the manifest budget.
        val evidentHls = head.toString(Charsets.UTF_8).lineSequence()
            .any { it.startsWith("#EXT-X-", ignoreCase = true) }
        return readStreamLimit(if (evidentHls) HLS_MANIFEST_BYTES else traditionalLimit,
            Kind.InvalidPlaylist, head)
    }
}

@OptIn(markerClass = [UnstableApi::class])
internal sealed class ResolvedStream(val url: HttpUrl) {
    class Progressive(url: HttpUrl, val factory: DataSource.Factory) : ResolvedStream(url)
    class Hls(url: HttpUrl, val manifest: ByteArray) : ResolvedStream(url)
}

@OptIn(markerClass = [UnstableApi::class])
private class PreparedProgressive(val source: DataSource, val prefix: ByteArray, val length: Long) : Closeable {
    override fun close() = source.close()
}

@OptIn(markerClass = [UnstableApi::class])
private class ProgressiveHandoff(
    private val calls: StreamCalls,
    private val url: HttpUrl,
    private val prepared: PreparedProgressive,
    private val fallback: DataSource.Factory,
) : BaseDataSource(true) {
    private var active: DataSource? = null
    private var replayOffset = 0
    private var replay = false
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        replay = dataSpec.uri.toString() == url.toString() && dataSpec.position == 0L &&
            dataSpec.length == C.LENGTH_UNSET.toLong() && calls.claimPrepared(prepared)
        replayOffset = 0
        val source = if (replay) prepared.source else fallback.createDataSource()
        active = source
        val size = if (replay) prepared.length else source.open(dataSpec)
        opened = true
        transferStarted(dataSpec)
        return size
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = if (replay && replayOffset < prepared.prefix.size) {
            minOf(length, prepared.prefix.size - replayOffset).also {
                prepared.prefix.copyInto(buffer, offset, replayOffset, replayOffset + it)
                replayOffset += it
            }
        } else {
            checkNotNull(active).read(buffer, offset, length)
        }
        if (count > 0) bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = active?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders.orEmpty()
    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }
}
