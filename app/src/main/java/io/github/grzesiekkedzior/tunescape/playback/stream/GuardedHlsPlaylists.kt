package io.github.grzesiekkedzior.tunescape.playback.stream

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistParserFactory
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParserFactory
import androidx.media3.exoplayer.upstream.ParsingLoadable
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import java.io.ByteArrayInputStream
import java.io.IOException
import okhttp3.HttpUrl

internal data class HlsResource(val url: HttpUrl, val offset: Long, val length: Long)

/** Network admission uses the references emitted by the validated Media3 parser. */
internal class HlsAdmission(root: HttpUrl) {
    private data class Window(val current: Map<HlsResource, Int>, val previous: Map<HlsResource, Int>)
    private val manifests = mutableSetOf(root)
    private val windows = LinkedHashMap<HttpUrl, Window>(4, 0.75f, true)

    @Synchronized fun admitManifests(urls: List<HttpUrl>) {
        manifests.addAll(urls)
    }

    @Synchronized fun requireManifest(url: HttpUrl) {
        if (url !in manifests) throw StreamException(Kind.InvalidPlaylist)
    }

    @Synchronized fun updateWindow(base: HttpUrl, resources: Map<HlsResource, Int>) {
        val previous = windows.remove(base)?.current.orEmpty()
        windows[base] = Window(resources, previous)
        if (windows.size > 4) windows.remove(windows.keys.first())
    }

    @Synchronized fun bodyLimit(resource: HlsResource): Int =
        windows.values.flatMap { listOfNotNull(it.current[resource], it.previous[resource]) }.minOrNull()
            ?: throw StreamException(Kind.InvalidPlaylist)
}

@OptIn(markerClass = [UnstableApi::class])
internal class GuardedHlsPlaylists(private val admission: HlsAdmission) : HlsPlaylistParserFactory {
    private val source = DefaultHlsPlaylistParserFactory()

    override fun createPlaylistParser(): ParsingLoadable.Parser<HlsPlaylist> =
        guarded(source.createPlaylistParser(), allowMaster = true)

    override fun createPlaylistParser(
        multivariantPlaylist: HlsMultivariantPlaylist,
        previousMediaPlaylist: HlsMediaPlaylist?,
    ): ParsingLoadable.Parser<HlsPlaylist> =
        guarded(source.createPlaylistParser(multivariantPlaylist, previousMediaPlaylist), allowMaster = false)

    private fun guarded(parser: ParsingLoadable.Parser<HlsPlaylist>, allowMaster: Boolean) =
        ParsingLoadable.Parser<HlsPlaylist> { uri, input ->
            val base = StreamUrlPolicy.parse(uri.toString())
            val text = playlistLines(input.readStreamLimit(HLS_MANIFEST_BYTES, Kind.InvalidPlaylist), 1024)
            validateHlsText(text, base)
            val playlist = try {
                parser.parse(uri, ByteArrayInputStream(text.joinToString("\n").encodeToByteArray()))
            } catch (_: IOException) {
                // Media3 parse exceptions can contain the supplied resource address.
                throw StreamException(Kind.InvalidPlaylist)
            } catch (_: IllegalArgumentException) {
                throw StreamException(Kind.InvalidPlaylist)
            } catch (_: IllegalStateException) {
                throw StreamException(Kind.InvalidPlaylist)
            }
            when (playlist) {
                is HlsMediaPlaylist -> playlist.also { registerSegments(base, it) }
                is HlsMultivariantPlaylist -> {
                    if (!allowMaster) throw StreamException(Kind.UnsupportedHlsFeature)
                    selectAudio(base, playlist)
                }
                else -> throw StreamException(Kind.InvalidPlaylist)
            }
        }

    private fun selectAudio(base: HttpUrl, list: HlsMultivariantPlaylist): HlsMultivariantPlaylist {
        if (list.sessionKeyDrmInitData.isNotEmpty()) throw StreamException(Kind.EncryptedStream)
        if (list.videos.isNotEmpty() || list.subtitles.isNotEmpty() || list.closedCaptions.isNotEmpty() ||
            !list.muxedCaptionFormats.isNullOrEmpty() || list.contentSteeringInfo != null
        ) throw StreamException(Kind.UnsupportedHlsFeature)
        val variant = list.variants.firstOrNull() ?: throw StreamException(Kind.InvalidPlaylist)
        val audio = list.audios.filter { it.groupId == variant.audioGroupId }
        val rendition = audio.firstOrNull { it.format.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0 }
            ?: audio.firstOrNull()
        val children = listOfNotNull(variant.url, rendition?.url).map { StreamUrlPolicy.reference(base, it.toString()) }
        if (base in children) throw StreamException(Kind.InvalidPlaylist)
        admission.admitManifests(children)
        // One deterministic variant and at most one alternate audio rendition.
        return HlsMultivariantPlaylist(list.baseUri, list.tags, listOf(variant), emptyList(),
            listOfNotNull(rendition), emptyList(), emptyList(), list.muxedAudioFormat, list.muxedCaptionFormats,
            list.hasIndependentSegments, emptyMap(), emptyList(), null)
    }

    private fun registerSegments(base: HttpUrl, playlist: HlsMediaPlaylist) {
        if (playlist.protectionSchemes != null) throw StreamException(Kind.EncryptedStream)
        if (playlist.trailingParts.isNotEmpty() || playlist.interstitials.isNotEmpty()) {
            throw StreamException(Kind.UnsupportedHlsFeature)
        }
        if (playlist.segments.isEmpty() || playlist.segments.size > 512 ||
            playlist.targetDurationUs !in 1_000_000L..60_000_000L
        ) throw StreamException(Kind.InvalidPlaylist)
        val resources = mutableMapOf<HlsResource, Int>()
        fun admit(segment: HlsMediaPlaylist.Segment, limit: Int) {
            if (segment.fullSegmentEncryptionKeyUri != null || segment.drmInitData != null) {
                throw StreamException(Kind.EncryptedStream)
            }
            val resource = HlsResource(StreamUrlPolicy.reference(base, segment.url),
                segment.byteRangeOffset, segment.byteRangeLength)
            validateHlsRange(resource.offset, resource.length, limit)
            resources.merge(resource, limit) { left, right -> minOf(left, right) }
        }
        for (segment in playlist.segments) {
            admit(segment, HLS_SEGMENT_BYTES)
            segment.initializationSegment?.let { admit(it, HLS_INIT_BYTES) }
        }
        admission.updateWindow(base, resources)
    }
}

private val masterTags = setOf("#EXT-X-STREAM-INF", "#EXT-X-MEDIA", "#EXT-X-SESSION-DATA")
private val mediaTags = setOf("#EXTINF", "#EXT-X-TARGETDURATION", "#EXT-X-MEDIA-SEQUENCE",
    "#EXT-X-DISCONTINUITY", "#EXT-X-DISCONTINUITY-SEQUENCE", "#EXT-X-PROGRAM-DATE-TIME",
    "#EXT-X-MAP", "#EXT-X-BYTERANGE", "#EXT-X-ENDLIST", "#EXT-X-PLAYLIST-TYPE", "#EXT-X-GAP")
private val commonTags = setOf("#EXT-X-VERSION", "#EXT-X-INDEPENDENT-SEGMENTS", "#EXT-X-START", "#EXT-X-KEY")

@OptIn(markerClass = [UnstableApi::class])
internal fun validateHlsText(lines: List<String>, base: HttpUrl) {
    if (lines.firstOrNull() != "#EXTM3U") throw StreamException(Kind.InvalidPlaylist)
    var pendingUri = false
    var master = false
    var media = false
    var variants = 0
    var segments = 0
    for (raw in lines.drop(1)) {
        if (raw.isBlank()) continue
        if (raw != raw.trim() && raw.trimStart().startsWith("#EXT", ignoreCase = true)) {
            throw StreamException(Kind.InvalidPlaylist)
        }
        val line = raw.trim()
        if (!line.startsWith('#')) {
            if (!pendingUri) throw StreamException(Kind.InvalidPlaylist)
            StreamUrlPolicy.reference(base, line)
            pendingUri = false
            continue
        }
        if (!line.startsWith("#EXT", ignoreCase = true)) continue
        val tag = line.substringBefore(':')
        val value = line.substringAfter(':', "")
        when (tag) {
            "#EXT-X-SESSION-KEY" -> throw StreamException(Kind.EncryptedStream)
            "#EXT-X-KEY" -> {
                if (attributes(value) != mapOf("METHOD" to "NONE")) throw StreamException(Kind.EncryptedStream)
            }
            "#EXT-X-SESSION-DATA" -> {
                // Inline station metadata is inert. Never admit external metadata resources.
                val info = attributes(value)
                if (info.keys.any { it !in setOf("DATA-ID", "VALUE", "LANGUAGE") }) {
                    throw StreamException(Kind.UnsupportedHlsFeature)
                }
                if (info["DATA-ID"].isNullOrBlank() || "VALUE" !in info) throw StreamException(Kind.InvalidPlaylist)
            }
            "#EXT-X-STREAM-INF", "#EXT-X-MEDIA" -> {
                if (++variants > 32) throw StreamException(Kind.InvalidPlaylist)
                val info = attributes(value)
                val codecs = info["CODECS"]?.split(',').orEmpty()
                // RTL advertises a frame rate even on its audio-only HE-AAC variant.
                if ("FRAME-RATE" in info && (tag != "#EXT-X-STREAM-INF" || codecs.isEmpty()) ||
                    info.keys.any { it in setOf("VIDEO", "RESOLUTION", "VIDEO-RANGE", "SUBTITLES",
                        "SUPPLEMENTAL-CODECS") } || info["CLOSED-CAPTIONS"]?.let { it != "NONE" } == true ||
                    codecs.any { MimeTypes.getTrackType(MimeTypes.getMediaMimeType(it.trim())) != C.TRACK_TYPE_AUDIO }
                ) throw StreamException(Kind.UnsupportedHlsFeature)
                if (tag == "#EXT-X-MEDIA" && info["TYPE"] != "AUDIO") throw StreamException(Kind.UnsupportedHlsFeature)
                info["URI"]?.let { StreamUrlPolicy.reference(base, it) }
            }
            "#EXT-X-MAP" -> {
                val info = attributes(value)
                StreamUrlPolicy.reference(base, info["URI"] ?: throw StreamException(Kind.InvalidPlaylist))
                info["BYTERANGE"]?.let { checkRangeDeclaration(it, HLS_INIT_BYTES) }
            }
            "#EXT-X-BYTERANGE" -> checkRangeDeclaration(value, HLS_SEGMENT_BYTES)
        }
        when (tag) {
            in masterTags -> master = true
            in mediaTags -> media = true
            in commonTags -> Unit
            else -> throw StreamException(Kind.UnsupportedHlsFeature)
        }
        if (tag == "#EXTINF" || tag == "#EXT-X-STREAM-INF") {
            if (pendingUri) throw StreamException(Kind.InvalidPlaylist)
            pendingUri = true
            if (tag == "#EXTINF" && ++segments > 512) throw StreamException(Kind.InvalidPlaylist)
        }
    }
    if (pendingUri || master == media) throw StreamException(Kind.InvalidPlaylist)
}

private val attribute = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,"]+)(,|$)""")
private val rangeDeclaration = Regex("""([0-9]+)(?:@([0-9]+))?""")

private fun checkRangeDeclaration(value: String, cap: Int) {
    val (length, offset) = rangeDeclaration.matchEntire(value)?.destructured
        ?: throw StreamException(Kind.InvalidPlaylist)
    val size = length.toLongOrNull() ?: throw StreamException(Kind.InvalidPlaylist)
    val start = if (offset.isEmpty()) 0L else offset.toLongOrNull() ?: throw StreamException(Kind.InvalidPlaylist)
    validateHlsRange(start, size, cap)
}

private fun attributes(source: String): Map<String, String> {
    val values = mutableMapOf<String, String>()
    var index = 0
    while (index < source.length) {
        val part = attribute.matchAt(source, index) ?: throw StreamException(Kind.InvalidPlaylist)
        val (key, value, separator) = part.destructured
        index = part.range.last + 1
        if (values.put(key, value.removeSurrounding("\"")) != null ||
            (index == source.length && separator.isNotEmpty())
        ) throw StreamException(Kind.InvalidPlaylist)
    }
    return values
}
