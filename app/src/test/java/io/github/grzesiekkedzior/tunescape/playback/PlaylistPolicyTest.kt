package io.github.grzesiekkedzior.tunescape.playback

import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.stream.HlsAdmission
import io.github.grzesiekkedzior.tunescape.playback.stream.HlsResource
import io.github.grzesiekkedzior.tunescape.playback.stream.HLS_INIT_BYTES
import io.github.grzesiekkedzior.tunescape.playback.stream.HLS_SEGMENT_BYTES
import io.github.grzesiekkedzior.tunescape.playback.stream.PlaylistSignature
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamException
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamUrlPolicy
import io.github.grzesiekkedzior.tunescape.playback.stream.checkHlsRangeResponse
import io.github.grzesiekkedzior.tunescape.playback.stream.playlistLines
import io.github.grzesiekkedzior.tunescape.playback.stream.playlistSignature
import io.github.grzesiekkedzior.tunescape.playback.stream.readStreamLimit
import io.github.grzesiekkedzior.tunescape.playback.stream.traditionalEntries
import io.github.grzesiekkedzior.tunescape.playback.stream.validateHlsRange
import io.github.grzesiekkedzior.tunescape.playback.stream.validateHlsText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaylistPolicyTest {
    private val base = StreamUrlPolicy.parse("https://radio.example.org/dir/list?source=one")

    @Test fun bomM3uKeepsOrderAndDropsUnsupportedEntries() {
        val text = "\uFEFF#EXTM3U\r\n#EXTINF:-1,Station\r\n../live?x=%2F\r\nrtsp://other.example.net/live\r\n?next=%2b\r\n"
            .encodeToByteArray()
        assertEquals(PlaylistSignature.M3u, playlistSignature(text.take(16).toByteArray()))
        assertEquals(listOf("https://radio.example.org/live?x=%2F", "https://radio.example.org/dir/list?next=%2b"),
            traditionalEntries(text, PlaylistSignature.M3u, base).map { it.toString() })
    }

    @Test fun plsIndexesAreNumericAndDuplicatesAreRejected() {
        val ordered = "[playlist]\nFile10=late\nFile2=early\nTitle2=Example\nNumberOfEntries=2\n".encodeToByteArray()
        assertEquals(listOf("/dir/early", "/dir/late"), traditionalEntries(ordered, PlaylistSignature.Pls, base)
            .map { it.encodedPath })
        val duplicate = "[playlist]\nFile01=early\nFile1=late".encodeToByteArray()
        assertKind(Kind.InvalidPlaylist) { traditionalEntries(duplicate, PlaylistSignature.Pls, base) }
    }

    @Test fun listInspectionEnforcesByteLineAndEntryLimits() {
        assertKind(Kind.InvalidPlaylist) { playlistLines(byteArrayOf(0xc0.toByte(), 0x80.toByte()), 512) }
        assertKind(Kind.InvalidPlaylist) { playlistLines("\n".repeat(513).encodeToByteArray(), 512) }
        assertKind(Kind.InvalidPlaylist) { ByteArray(9).inputStream().readStreamLimit(8, Kind.InvalidPlaylist) }
        val body = "#EXTM3U\n" + (1..17).joinToString("\n") { "station-$it" }
        assertKind(Kind.InvalidPlaylist) { traditionalEntries(body.encodeToByteArray(), PlaylistSignature.M3u, base) }
    }

    @Test fun playlistReferenceRejectsDowngradeUserInfoAndProhibitedHosts() {
        assertKind(Kind.RedirectPolicy) { StreamUrlPolicy.reference(base, "http://radio.example.org/live") }
        assertKind(Kind.InvalidPlaylist) { StreamUrlPolicy.reference(base, "https://u@radio.example.org/live") }
        assertKind(Kind.ProhibitedDestination) { StreamUrlPolicy.reference(base, "//127.0.0.1/live") }
    }

    @Test fun rangeRequiresExactPartialResponseAndRejectsOverflow() {
        val range = requireNotNull(validateHlsRange(3, 5, HLS_INIT_BYTES))
        checkHlsRangeResponse(range, 206, "bytes 3-7/20", 5, null)
        assertKind(Kind.InvalidMedia) { checkHlsRangeResponse(range, 200, "bytes 3-7/20", 5, null) }
        assertKind(Kind.InvalidMedia) { checkHlsRangeResponse(range, 206, "bytes 3-8/20", 5, null) }
        assertKind(Kind.InvalidMedia) { checkHlsRangeResponse(range, 206, "bytes 3-7/7", 5, null) }
        assertKind(Kind.InvalidMedia) { checkHlsRangeResponse(range, 206, "bytes 3-7/20", 5, "gzip") }
        assertKind(Kind.InvalidPlaylist) { validateHlsRange(Long.MAX_VALUE, 2, HLS_INIT_BYTES) }
        assertKind(Kind.InvalidPlaylist) { validateHlsRange(4, -1, HLS_INIT_BYTES) }
    }

    @Test fun onlyAdmittedManifestAndRecentExactMediaRangesCanOpen() {
        val admission = HlsAdmission(base)
        val child = StreamUrlPolicy.reference(base, "child")
        val first = HlsResource(StreamUrlPolicy.reference(child, "segment.aac"), 0, 100)
        val init = HlsResource(first.url, 100, 50)
        assertKind(Kind.InvalidPlaylist) { admission.requireManifest(child) }
        admission.admitManifests(listOf(child))
        admission.requireManifest(child)
        admission.updateWindow(child, mapOf(first to HLS_SEGMENT_BYTES, init to HLS_INIT_BYTES))
        assertEquals(HLS_INIT_BYTES, admission.bodyLimit(init))
        assertKind(Kind.InvalidPlaylist) { admission.bodyLimit(first.copy(length = 99)) }
        admission.updateWindow(child, mapOf(init to HLS_INIT_BYTES))
        assertEquals(HLS_SEGMENT_BYTES, admission.bodyLimit(first))
        admission.updateWindow(child, mapOf(init to HLS_INIT_BYTES))
        assertKind(Kind.InvalidPlaylist) { admission.bodyLimit(first) }
    }

    @Test fun malformedRangeDeclarationsCannotTurnIntoUnrangedLoads() {
        val header = listOf("#EXTM3U", "#EXT-X-TARGETDURATION:3", "#EXTINF:3,")
        for (invalid in listOf("-1", "0", "10@-1", "10@9223372036854775807", "10@")) {
            assertKind(Kind.InvalidPlaylist) {
                validateHlsText(header + "#EXT-X-BYTERANGE:$invalid" + "seg.aac", base)
            }
        }
        assertKind(Kind.InvalidPlaylist) {
            validateHlsText(header + "#EXT-X-MAP:URI=\"init.mp4\",BYTERANGE=\"-1\"" + "seg.m4s", base)
        }
        validateHlsText(header + "#EXT-X-BYTERANGE:10@42" + "seg.aac", base)
    }

    @Test fun sessionDataIsInlineAndMasterOnly() {
        val metadata = "#EXT-X-SESSION-DATA:DATA-ID=\"test.radio\",VALUE=\"News, live\""
        val master = listOf("#EXTM3U", "#EXT-X-STREAM-INF:BANDWIDTH=64000", "media")
        validateHlsText(master.take(1) + metadata + master.drop(1), base)
        assertKind(Kind.InvalidPlaylist) {
            validateHlsText(listOf("#EXTM3U", metadata, "#EXT-X-TARGETDURATION:3", "#EXTINF:3,", "a"), base)
        }
        assertKind(Kind.UnsupportedHlsFeature) {
            validateHlsText(master + "#EXT-X-SESSION-DATA:DATA-ID=\"id\",URI=\"external\"", base)
        }
        assertKind(Kind.UnsupportedHlsFeature) {
            validateHlsText(listOf("#EXTM3U", "#EXT-X-STREAM-INF:BANDWIDTH=64000,FRAME-RATE=25", "v"), base)
        }
    }

    private fun assertKind(kind: Kind, action: () -> Unit) {
        assertEquals(kind, assertThrows(StreamException::class.java, action).failure.kind)
    }
}
