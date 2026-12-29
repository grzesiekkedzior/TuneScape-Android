package io.github.grzesiekkedzior.tunescape.data.artwork

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.playback.logPlaybackProbeResources
import io.github.grzesiekkedzior.tunescape.playback.stream.CheckedStreamSocket
import io.github.grzesiekkedzior.tunescape.playback.stream.GuardedSocketFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Dns
import okhttp3.Protocol
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class ArtworkAndroidTest {
    @Test
    fun decodesSupportedFormatsWithAlphaAndSafelySamplesTheThumbnail() {
        val png = artworkFixture(1024, 512, Color.MAGENTA, transparent = true)
        val thumbnail = checkNotNull(decodeArtwork(EncodedArtwork(png, null), ArtworkVariant.Thumbnail))
        assertEquals(128, thumbnail.width)
        assertEquals(64, thumbnail.height)
        assertEquals(0, Color.alpha(thumbnail.getPixel(0, 0)))
        assertEquals(Color.MAGENTA, thumbnail.getPixel(64, 32))
        val larger = checkNotNull(decodeArtwork(EncodedArtwork(png, "image/png"), ArtworkVariant.Large))
        assertEquals(512, larger.width)
        val formats = buildList {
            add(Bitmap.CompressFormat.JPEG to "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(Bitmap.CompressFormat.WEBP_LOSSY to "image/webp")
                add(Bitmap.CompressFormat.WEBP_LOSSLESS to "image/webp")
            } else {
                @Suppress("DEPRECATION")
                add(Bitmap.CompressFormat.WEBP to "image/webp")
            }
        }
        for ((format, mime) in formats) {
            val bytes = artworkFixture(64, 40, Color.CYAN, format = format)
            assertEquals(mime, rasterFormat(bytes))
            val decoded = checkNotNull(decodeArtwork(EncodedArtwork(bytes, mime), ArtworkVariant.Thumbnail))
            assertEquals(64, decoded.width)
            assertEquals(40, decoded.height)
        }
    }

    @Test
    fun rejectsInvalidUnsupportedTruncatedOversizedAndMislabeledContent() {
        val png = artworkFixture(32, 24, Color.MAGENTA)
        val oversized = artworkFixture(2049, 2, Color.MAGENTA)
        val corrupt = png.clone().apply { this[30] = (this[30].toInt() xor 1).toByte() }
        val invalid = listOf(
            EncodedArtwork("not an image".encodeToByteArray(), null),
            EncodedArtwork("<html/>".encodeToByteArray(), "text/html"),
            EncodedArtwork("<svg/>".encodeToByteArray(), "image/svg+xml"),
            EncodedArtwork("GIF89a".encodeToByteArray(), "image/gif"),
            EncodedArtwork(png, "image/jpeg"),
            EncodedArtwork(png.copyOf(MAX_ARTWORK_BODY + 1), "image/png"),
            EncodedArtwork(png.copyOf(png.size - 1), "image/png"),
            EncodedArtwork(corrupt, "application/octet-stream"),
            EncodedArtwork(oversized, "image/png"),
        )
        for (encoded in invalid) assertNull(decodeArtwork(encoded, ArtworkVariant.Thumbnail))
        assertTrue(sourceFits(2048, 2048))
        assertFalse(sourceFits(2048, 2049))
        assertFalse(sourceFits(Int.MAX_VALUE, Int.MAX_VALUE))
    }

    @Test
    fun usesMemoryThenDiskAcrossStoresAndRevalidatesCorruptedOrExpiredEntries() = withCache { directory ->
        runBlocking {
            var now = 1_800_000_000_000L
            val networkReads = AtomicInteger()
            val png = artworkFixture(32, 24, Color.MAGENTA)
            val directoryLookups = AtomicInteger()
            val cache = {
                assertNotSame(Looper.getMainLooper().thread, Thread.currentThread())
                directoryLookups.incrementAndGet()
                directory
            }
            fun store() = StationArtworkStore(cache, clock = { now }, memoryBudget = 3_200, fetch = { _, hit, bytes ->
                assertNotSame(Looper.getMainLooper().thread, Thread.currentThread())
                hit()
                bytes(png.size.toLong())
                networkReads.incrementAndGet()
                EncodedArtwork(png, null)
            })
            val first = withContext(Dispatchers.Main) { store() }
            assertEquals(0, directoryLookups.get())
            val firstLogo = withContext(Dispatchers.Main) { first.load(A) }
            assertEquals(1, directoryLookups.get())
            assertNotNull(firstLogo)
            assertSame(firstLogo, first.load(A))
            assertEquals(1, first.stats().memoryHits)
            assertNotNull(first.load(B))
            assertTrue(first.stats().memoryBytes <= 3_200)
            assertNotSame(firstLogo, first.load(A))
            assertFalse(checkNotNull(firstLogo).isRecycled)
            assertEquals(1, first.stats().diskHits)
            val restarted = store()
            assertNotNull(restarted.load(A))
            assertEquals(1, restarted.stats().diskHits)
            assertEquals(2, networkReads.get())
            val key = artworkKey(checkNotNull(artworkUrl(A)), ArtworkVariant.Thumbnail)
            val file = File(directory, "$ARTWORK_CACHE_DIRECTORY/$key.png")
            // Corrupt the image while retaining a valid cache header.
            file.writeBytes(file.readBytes().apply { this[lastIndex] = 0xff.toByte() })
            assertNotNull(store().load(A))
            assertEquals(3, networkReads.get())
            now += ARTWORK_MAX_AGE
            assertNotNull(restarted.load(A))
            assertEquals(4, networkReads.get())
            restarted.trimMemory()
            assertEquals(0, restarted.stats().memoryBytes)
        }
    }

    @Test
    fun boundsDiskEvictsLeastRecentlyReadAndCleansInterruptedWrites() = withCache { directory ->
        var now = 1_800_000_000_000L
        val bytes = ByteArray(32) { 4 }
        val one = "a".repeat(64)
        val two = "b".repeat(64)
        val three = "c".repeat(64)
        val leftover = File(directory, "$three.tmp").apply { writeText("interrupted") }
        val disk = ArtworkDiskCache(directory, { now }, budget = 90)
        assertNull(disk.read(one))
        assertFalse(leftover.exists())
        disk.write(one, ArtworkDiskEntry(bytes, now))
        disk.write(two, ArtworkDiskEntry(bytes, ++now))
        assertNotNull(disk.read(one).also { now++ })
        ++now
        // Timestamp changes are deliberately separated for deterministic LRU ordering.
        assertNotNull(disk.read(one))
        disk.write(three, ArtworkDiskEntry(bytes, ++now))
        assertTrue(disk.bytesUsed() <= 90)
        assertNull(disk.read(two))
        assertNotNull(disk.read(one))
        val failed = ArtworkDiskCache(directory, { now }, replace = { _, _ -> throw IOException("Fixture") })
        failed.write(one, ArtworkDiskEntry(byteArrayOf(21), now))
        assertFalse(File(directory, "$one.tmp").exists())
        assertArrayEquals(bytes, failed.read(one)?.bytes)
        assertThrows(IllegalArgumentException::class.java) { disk.read("../outside") }
        now += ARTWORK_MAX_AGE
        assertNull(disk.read(one))
        assertFalse(File(directory, "$one.png").exists())
    }

    @Test
    fun negativeCacheExpiresAndConcurrentLoadsOfOtherKeysRemainUsable() = withCache { directory ->
        runBlocking {
            var now = 1_800_000_000_000L
            val png = artworkFixture(32, 24, Color.CYAN)
            val count = AtomicInteger()
            val store = StationArtworkStore(directory, { now }, fetch = { url, hit, _ ->
                hit()
                if (url.encodedPath == "/first" && count.incrementAndGet() == 1) {
                    throw ArtworkException(ArtworkFailure.Timeout)
                }
                EncodedArtwork(png, null)
            })
            assertNull(store.load(A))
            assertNull(store.load(A))
            assertEquals(1, count.get())
            assertTrue((1..12).map { async { store.load("https://radio.example/logo-$it") } }.awaitAll().all { it != null })
            now += 60_000
            assertNotNull(store.load(A))
            assertEquals(2, count.get())
            assertEquals(1, store.stats().failures.getValue(ArtworkFailure.Timeout))
        }
    }

    @Test
    fun repeatedHttpsArtworkLoadsReleaseSlotsAndKeepDecodedAndDiskReuseBounded() = withCache { directory ->
        runBlocking {
            val host = "radio.example"
            val publicAddress = InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
            val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            val certificate = HeldCertificate.Builder().addSubjectAlternativeName(host).build()
            val serverTls = HandshakeCertificates.Builder().heldCertificate(certificate).build()
            val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
            val png = artworkFixture(128, 128, Color.CYAN)
            val response = MockResponse.Builder().addHeader("Content-Type", "image/png")
                .body(Buffer().write(png)).build()
            val pending = response.newBuilder().bodyDelay(3, TimeUnit.SECONDS).build()
            MockWebServer().use { server ->
                server.protocols = listOf(Protocol.HTTP_1_1)
                server.useHttps(serverTls.sslSocketFactory())
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                        "/missing" -> MockResponse(code = 404)
                        "/pending" -> pending
                        else -> response
                    }
                }
                server.start(loopback, 0)
                val client = ArtworkHttpClient(
                    lookup = Dns { listOf(publicAddress) },
                    sockets = GuardedSocketFactory {
                        object : CheckedStreamSocket() {
                            override fun connectPublic(endpoint: InetSocketAddress, timeout: Int) {
                                check(endpoint.address == publicAddress && endpoint.port == server.port)
                                super.connectPublic(InetSocketAddress(loopback, server.port), timeout)
                            }
                        }
                    },
                    tls = clientTls.sslSocketFactory() to clientTls.trustManager,
                )
                val base = "https://$host:${server.port}"
                val store = StationArtworkStore(directory, fetch = client::fetch)
                suspend fun sample(phase: String): ArtworkStats {
                    withTimeout(5_000) {
                        while (store.stats().queue.active != 0) delay(10)
                    }
                    val stats = store.stats()
                    assertEquals(0, stats.queue.pending)
                    assertTrue(stats.memoryBytes <= ARTWORK_MEMORY_BUDGET)
                    assertTrue(stats.diskBytes <= ARTWORK_DISK_BUDGET)
                    assertTrue(stats.queue.peakActive <= MAX_ACTIVE_ARTWORK)
                    assertTrue(stats.queue.peakPending <= MAX_PENDING_ARTWORK)
                    Log.i("TuneScapeArtworkStress", "sample=$phase stats=$stats")
                    logPlaybackProbeResources("artwork-$phase", 0, 0)
                    return stats
                }
                sample("initial")
                repeat(7) { batch ->
                    val indices = batch * 20 until (batch + 1) * 20
                    assertTrue(indices.map { async { store.load("$base/logo-$it") } }.awaitAll().all { it != null })
                    assertEquals((batch + 1) * 20, sample("batch-${batch + 1}").decoded)
                }
                assertNotNull(store.load("$base/logo-139"))
                assertEquals(1, store.stats().memoryHits)
                assertNotNull(store.load("$base/logo-0"))
                assertEquals(1, store.stats().diskHits)
                store.trimMemory()
                assertEquals(0, store.stats().memoryBytes)
                assertNotNull(store.load("$base/logo-139"))
                assertEquals(2, store.stats().diskHits)
                repeat(20) { assertNull(store.load("$base/missing")) }
                assertEquals(141, server.requestCount)

                val canceled = async { store.load("$base/pending") }
                withTimeout(5_000) {
                    while (server.requestCount != 142) delay(10)
                }
                canceled.cancelAndJoin()
                val final = sample("settled")
                assertEquals(1, final.queue.cancelled)
                assertEquals(1, final.failures.getValue(ArtworkFailure.Http))
            }
        }
    }

    private companion object {
        const val A = "https://radio.example/first"
        const val B = "https://radio.example/second"
    }
}

internal inline fun withCache(block: (File) -> Unit) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val directory = File(context.cacheDir, "artwork-fixture-${UUID.randomUUID()}").apply { check(mkdir()) }
    try {
        block(directory)
    } finally {
        directory.deleteRecursively()
    }
}

internal fun artworkFixture(
    width: Int,
    height: Int,
    color: Int,
    transparent: Boolean = false,
    format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG,
): ByteArray {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        bitmap.eraseColor(color)
        if (transparent) {
            for (x in 0 until width / 4) {
                for (y in 0 until height) bitmap.setPixel(x, y, Color.TRANSPARENT)
            }
        }
        return ByteArrayOutputStream().use {
            check(bitmap.compress(format, 100, it))
            it.toByteArray()
        }
    } finally {
        bitmap.recycle()
    }
}
