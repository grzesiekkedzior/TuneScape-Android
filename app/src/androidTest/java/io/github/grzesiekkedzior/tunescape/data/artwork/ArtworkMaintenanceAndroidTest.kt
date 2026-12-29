package io.github.grzesiekkedzior.tunescape.data.artwork

import android.graphics.Color
import android.os.Looper
import android.os.Debug
import android.os.SystemClock
import android.system.Os
import android.util.Log
import java.io.File
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Dns
import org.junit.Assert.*
import org.junit.Test

class ArtworkMaintenanceAndroidTest {
    @Test
    fun disablingDuringSecureDnsCancelsTheLookupAndNeverReachesPublication() = withCache { directory ->
        runBlocking {
            val entered = CompletableDeferred<Unit>()
            val exited = CompletableDeferred<Unit>()
            val resolve = CountDownLatch(1)
            val client = ArtworkHttpClient(lookup = Dns {
                try {
                    entered.complete(Unit)
                    check(resolve.await(5, TimeUnit.SECONDS))
                    listOf(InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 215.toByte(), 14)))
                } finally {
                    exited.complete(Unit)
                }
            })
            val store = StationArtworkStore(directory, fetch = client::fetch)
            val url = "https://dns-fixture.example/logo"
            val old = async { store.load(url) }
            try {
                withTimeout(5_000) { entered.await() }
                store.setEnabled(false)
                assertNull(old.await())
                withTimeout(5_000) { exited.await() }
                awaitFinished(store)
                assertEquals(1, store.stats().requests)
                assertEquals(0, store.stats().decoded)
                assertEquals(0L, store.stats().diskBytes)
                assertNull(store.load(url))
            } finally {
                resolve.countDown()
            }
        }
    }

    @Test
    fun boundedCandidateAndMaintenanceStressMakesNoArtworkRequestsWhileDisabled() = withCache { directory ->
        runBlocking {
            val png = artworkFixture(32, 24, Color.CYAN)
            val store = StationArtworkStore(directory, fetch = { _, request, _ ->
                request()
                EncodedArtwork(png, "image/png")
            })
            val candidates = List(100) { "https://fixture.example/fixture-$it" }
            for (batch in candidates.chunked(25)) {
                val loaded = batch.map { url -> async { store.load(url) } }.awaitAll()
                assertTrue(loaded.all { it != null })
            }
            val enabled = store.stats()
            assertEquals(100, enabled.requests)
            assertTrue(enabled.queue.peakActive <= MAX_ACTIVE_ARTWORK)
            assertTrue(enabled.queue.peakPending <= MAX_PENDING_ARTWORK)
            assertTrue(enabled.diskBytes in 1..ARTWORK_DISK_BUDGET)
            assertTrue(enabled.memoryBytes in 1..ARTWORK_MEMORY_BUDGET)
            assertNotNull(store.load(candidates.last()))
            val durations = mutableListOf<Long>()
            repeat(30) { store.setEnabled(it % 2 == 0) }
            assertFalse(store.state.value.enabled)
            assertTrue(candidates.all { store.load(it) == null })
            assertEquals(100, store.stats().requests)
            repeat(20) {
                val started = SystemClock.elapsedRealtime()
                store.clearCache()
                val result = withTimeout(5_000) { store.state.first { !it.clearing && it.clearResult != null } }
                assertEquals(ArtworkClearResult.Cleared, result.clearResult)
                assertEquals(ArtworkDiskUsage(0, 0), result.usage)
                durations += SystemClock.elapsedRealtime() - started
            }
            Log.i("TuneScapeArtworkSettings", "candidates=100 network=${enabled.requests} active_peak=${enabled.queue.peakActive}" +
                " pending_peak=${enabled.queue.peakPending} disk_bytes=${enabled.diskBytes} disk_entries=100" +
                " memory_bytes=${enabled.memoryBytes} cache_hits=${store.stats().memoryHits} disabled_network_delta=0" +
                " clearing_ms=${durations.joinToString(",")} pss_kib=${Debug.getPss()}" +
                " fds=${File("/proc/self/fd").list()?.size} threads=${File("/proc/self/task").list()?.size}")
        }
    }

    @Test
    fun measuresAndClearsOnlyOwnedFilesAndReportsAnUnsafeEntry() = withCache { directory ->
        val owned = File(directory, ARTWORK_CACHE_DIRECTORY)
        val disk = ArtworkDiskCache(owned)
        val empty = ArtworkDiskUsage(0, 0)
        assertEquals(empty, disk.measure())
        assertEquals(ArtworkDiskClear(true, empty), disk.clear())
        assertFalse(owned.exists())
        check(owned.mkdir())
        val unrelated = File(directory, "outside").apply { writeText("keep") }
        val unowned = File(owned, "unrelated.png").apply { writeText("also keep") }
        val entry = File(owned, "${"a".repeat(64)}.png").apply { writeBytes(ByteArray(42)) }
        val interrupted = File(owned, "${"b".repeat(64)}.tmp").apply { writeBytes(ByteArray(7)) }
        assertEquals(ArtworkDiskUsage(49, 1), disk.measure())

        val link = File(owned, "${"c".repeat(64)}.png")
        Os.symlink(unrelated.path, link.path)
        try {
            assertNull(disk.measure())
            assertEquals(ArtworkDiskClear(false, null), disk.clear())
            assertFalse(entry.exists())
            assertFalse(interrupted.exists())
            assertEquals("keep", unrelated.readText())
            assertEquals("also keep", unowned.readText())
        } finally {
            check(link.delete())
        }
        assertEquals(ArtworkDiskClear(true, empty), disk.clear())
    }

    @Test
    fun clearSerializesWithAtomicRenameAndRejectsAnInvalidatedReplacement() = withCache { directory ->
        runBlocking {
            val eligible = AtomicBoolean(true)
            val beforeRename = CompletableDeferred<Unit>()
            val releaseRename = CountDownLatch(1)
            val disk = ArtworkDiskCache(directory, replace = { from, to ->
                beforeRename.complete(Unit)
                check(releaseRename.await(5, TimeUnit.SECONDS))
                Os.rename(from.path, to.path)
            })
            val key = "a".repeat(64)
            val write = async(Dispatchers.IO) {
                disk.write(key, ArtworkDiskEntry(ByteArray(40), System.currentTimeMillis()), eligible::get)
            }
            try {
                withTimeout(5_000) { beforeRename.await() }
                eligible.set(false)
                val enteredClear = CompletableDeferred<Unit>()
                val clear = async(Dispatchers.IO) {
                    enteredClear.complete(Unit)
                    disk.clear()
                }
                withTimeout(5_000) { enteredClear.await() }
                assertFalse(clear.isCompleted)
                releaseRename.countDown()
                assertEquals(ArtworkDiskClear(true, ArtworkDiskUsage(0, 0)), clear.await())
                write.await()
                assertNull(disk.read(key))
            } finally {
                releaseRename.countDown()
            }
        }
    }

    @Test
    fun disableAndClearRetireSharedDownloadsAndPreserveDiskUntilExplicitClear() = withCache { directory ->
        runBlocking {
            val png = artworkFixture(32, 24, Color.MAGENTA)
            val downloading = CompletableDeferred<Unit>()
            val releaseDownload = CompletableDeferred<Unit>()
            val paths = AtomicInteger()
            val store = StationArtworkStore(cache = {
                assertNotSame(Looper.getMainLooper().thread, Thread.currentThread())
                paths.incrementAndGet()
                directory
            }, initiallyEnabled = false, fetch = { url, request, _ ->
                request()
                if (url.encodedPath == "/held") {
                    downloading.complete(Unit)
                    withContext(NonCancellable) { releaseDownload.await() }
                }
                EncodedArtwork(png, "image/png")
            })
            val normal = "https://fixture.example/normal"
            val held = "https://fixture.example/held"
            assertNull(withContext(Dispatchers.Main) { store.load(normal) })
            assertEquals(0, paths.get())
            store.setEnabled(true)
            assertNotNull(store.load(normal))
            val stored = store.stats().diskBytes
            assertTrue(stored > 0)
            val old = async { store.load(held) }
            withTimeout(5_000) { downloading.await() }
            val shared = async(start = CoroutineStart.UNDISPATCHED) { store.load(held) }
            try {
                withContext(Dispatchers.Main) { store.setEnabled(false) }
                assertNull(old.await())
                assertNull(shared.await())
                assertNull(store.load(normal))
                assertEquals(stored, store.stats().diskBytes)
                assertEquals(0, store.stats().memoryBytes)
                store.setEnabled(true)
                assertNotNull(store.load(normal))
                assertEquals(1, store.stats().diskHits)
                assertEquals(2, store.stats().requests)
                store.setEnabled(false)
                withContext(Dispatchers.Main) { store.clearCache() }
                val cleared = withTimeout(5_000) { store.state.first { it.clearResult != null } }
                assertEquals(ArtworkClearResult.Cleared, cleared.clearResult)
                assertEquals(ArtworkDiskUsage(0, 0), cleared.usage)
                assertFalse(cleared.enabled)
                assertEquals(1, store.stats().queue.active)
            } finally {
                releaseDownload.complete(Unit)
            }
            awaitFinished(store)
            assertEquals(0L, store.stats().diskBytes)
        }
    }

    @Test
    fun clearingDuringDecodeRejectsLateBitmapAndKeepsTheDecoderPermit() = withCache { directory ->
        runBlocking {
            val expired = CompletableDeferred<Unit>()
            val decoderReleased = CountDownLatch(1)
            val first = AtomicBoolean(true)
            val png = artworkFixture(32, 24, Color.CYAN)
            val store = StationArtworkStore(directory, fetch = { _, request, _ ->
                request()
                EncodedArtwork(png, "image/png")
            }, decode = { encoded, variant, fromCache ->
                val bitmap = decodeArtwork(encoded, variant, fromCache)
                if (first.getAndSet(false)) {
                    expired.complete(Unit)
                    check(decoderReleased.await(5, TimeUnit.SECONDS))
                }
                bitmap
            })
            val url = "https://fixture.example/decoding"
            val earlier = async { store.load(url) }
            try {
                withTimeout(5_000) { expired.await() }
                val previous = store.state.value.generation
                store.clearCache()
                assertNull(earlier.await())
                val cleared = withTimeout(5_000) { store.state.first { it.clearResult != null } }
                assertEquals(previous + 1, cleared.generation)
                assertEquals(ArtworkClearResult.Cleared, cleared.clearResult)
                assertEquals(1, store.stats().queue.active)
                assertEquals(0, store.stats().memoryBytes)
                assertNull(store.load(url, expectedGeneration = previous))
            } finally {
                decoderReleased.countDown()
            }
            awaitFinished(store)
            assertTrue(store.stats().staleResults > 0)
            assertEquals(0L, store.stats().diskBytes)
            assertNotNull(store.load(url))
            assertEquals(2, store.stats().requests)
        }
    }

    @Test
    fun concurrentClearsShareOneMaintenanceAndUseTheLatestPreferenceAfterward() = withCache { directory ->
        runBlocking {
            val maintenance = CompletableDeferred<Unit>()
            val allowMaintenance = CountDownLatch(1)
            val store = StationArtworkStore(cache = {
                maintenance.complete(Unit)
                check(allowMaintenance.await(5, TimeUnit.SECONDS))
                directory
            })
            try {
                store.clearCache()
                withTimeout(5_000) { maintenance.await() }
                repeat(20) { store.clearCache() }
                assertTrue(store.state.value.clearing)
                assertEquals(1L, store.state.value.generation)
                repeat(30) { store.setEnabled(it % 2 == 0) }
                assertNull(store.load("https://fixture.example/while-clearing"))
            } finally {
                allowMaintenance.countDown()
            }
            val finished = withTimeout(5_000) { store.state.first { it.clearResult != null } }
            assertFalse(finished.enabled)
            assertFalse(finished.clearing)
            assertEquals(ArtworkClearResult.Cleared, finished.clearResult)
            assertEquals(ArtworkDiskUsage(0, 0), finished.usage)
        }
    }

    private suspend fun awaitFinished(store: StationArtworkStore) = withTimeout(5_000) {
        while (store.stats().queue.active != 0) delay(15)
    }
}
