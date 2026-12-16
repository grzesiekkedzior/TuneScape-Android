package io.github.grzesiekkedzior.tunescape.playback.stream

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.hls.HlsDataSourceFactory
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import java.net.SocketTimeoutException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import okhttp3.HttpUrl
import okhttp3.Request

internal data class HlsRange(val start: Long, val end: Long) {
    val size: Long get() = end - start + 1
}

internal fun validateHlsRange(offset: Long, length: Long, cap: Int): HlsRange? {
    if (offset == 0L && length == -1L) return null
    if (offset < 0 || length !in 1..cap.toLong() || offset > Long.MAX_VALUE - length) {
        throw StreamException(Kind.InvalidPlaylist)
    }
    return HlsRange(offset, offset + length - 1)
}

private val rangeHeader = Regex("""bytes ([0-9]+)-([0-9]+)/([0-9]+|\*)""")

internal fun checkHlsRangeResponse(
    requested: HlsRange, status: Int, contentRange: String?, contentLength: Long, contentEncoding: String?,
) {
    val match = contentRange?.let(rangeHeader::matchEntire)
    if (status != 206 || match == null || (contentEncoding != null && !contentEncoding.equals("identity", true))) {
        throw StreamException(Kind.InvalidMedia)
    }
    val (start, end, size) = match.destructured
    if (start.toLongOrNull() != requested.start || end.toLongOrNull() != requested.end ||
        (size != "*" && (size.toLongOrNull() ?: -1L) <= requested.end) ||
        (contentLength >= 0 && contentLength != requested.size)
    ) throw StreamException(Kind.InvalidMedia)
}

@OptIn(markerClass = [UnstableApi::class])
internal class GuardedHlsDataSources(
    private val calls: StreamCalls,
    private val admission: HlsAdmission,
    private val root: HttpUrl,
    rootManifest: ByteArray,
) : HlsDataSourceFactory {
    private val initial = AtomicReference(rootManifest)
    private val networkSlots = Semaphore(3)

    override fun createDataSource(dataType: Int): DataSource = object : BaseDataSource(true) {
        private var uri: Uri? = null
        private var headers: Map<String, List<String>> = emptyMap()
        private var contents = byteArrayOf()
        private var offset = 0
        private var opened = false

        override fun open(dataSpec: DataSpec): Long {
            if (dataType == C.DATA_TYPE_DRM) throw StreamException(Kind.EncryptedStream)
            if (dataType != C.DATA_TYPE_MANIFEST && dataType != C.DATA_TYPE_MEDIA) {
                throw StreamException(Kind.UnsupportedHlsFeature)
            }
            if (dataSpec.httpMethod != DataSpec.HTTP_METHOD_GET || dataSpec.httpBody != null) {
                throw StreamException(Kind.UnsupportedHlsFeature)
            }
            val url = StreamUrlPolicy.parse(dataSpec.uri.toString())
            val manifest = dataType == C.DATA_TYPE_MANIFEST
            val limit = if (manifest) {
                admission.requireManifest(url)
                HLS_MANIFEST_BYTES
            } else {
                admission.bodyLimit(HlsResource(url, dataSpec.position, dataSpec.length))
            }
            val range = validateHlsRange(dataSpec.position, dataSpec.length, limit)
            if (manifest && range != null) throw StreamException(Kind.InvalidPlaylist)
            transferInitializing(dataSpec)
            val reused = if (manifest && url == root) initial.getAndSet(null) else null
            if (reused != null) {
                uri = Uri.parse(root.toString())
                contents = reused
            } else {
                if (!networkSlots.tryAcquire()) throw StreamException(Kind.ConnectionFailure)
                try {
                    receive(url, manifest, limit, range)
                } finally {
                    networkSlots.release()
                }
            }
            if (!manifest) validateHlsPayload(contents)
            offset = 0
            opened = true
            transferStarted(dataSpec)
            return contents.size.toLong()
        }

        private fun receive(url: HttpUrl, manifest: Boolean, limit: Int, range: HlsRange?) {
            val request = Request.Builder().url(url).header("User-Agent", streamUserAgent).apply {
                if (range != null) {
                    header("Range", "bytes=${range.start}-${range.end}")
                    header("Accept-Encoding", "identity")
                }
            }.build()
            val invalid = if (manifest) Kind.InvalidPlaylist else Kind.InvalidMedia
            val call = calls.newCall(request)
            call.timeout().timeout(if (manifest) 12 else 20, TimeUnit.SECONDS)
            call.execute().use { response ->
                val body = response.body
                val length = body.contentLength()
                if (length > limit ||
                    (range == null && (response.code != 200 || response.header("Content-Range") != null))
                ) throw StreamException(invalid)
                if (range != null) {
                    checkHlsRangeResponse(range, response.code, response.headers.values("Content-Range").singleOrNull(),
                        length, response.header("Content-Encoding"))
                }
                if (response.header("Content-Type").orEmpty().startsWith("multipart/", ignoreCase = true)) {
                    throw StreamException(invalid)
                }
                val downloaded = try {
                    body.byteStream().readStreamLimit(range?.size?.toInt() ?: limit, invalid)
                } catch (_: SocketTimeoutException) {
                    throw StreamException(Kind.ReadInactivity)
                }
                if (downloaded.isEmpty() || (range != null && downloaded.size.toLong() != range.size)) {
                    throw StreamException(invalid)
                }
                contents = downloaded
                uri = Uri.parse(response.request.url.toString())
                headers = response.headers.toMultimap()
            }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (this.offset == contents.size) return C.RESULT_END_OF_INPUT
            val count = minOf(length, contents.size - this.offset)
            contents.copyInto(buffer, offset, this.offset, this.offset + count)
            this.offset += count
            bytesTransferred(count)
            return count
        }

        override fun getUri(): Uri? = uri
        override fun getResponseHeaders(): Map<String, List<String>> = headers
        override fun close() {
            contents = byteArrayOf()
            headers = emptyMap()
            uri = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }
}
