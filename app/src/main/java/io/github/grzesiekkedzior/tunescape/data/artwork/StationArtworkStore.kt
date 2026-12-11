package io.github.grzesiekkedzior.tunescape.data.artwork

import android.graphics.Bitmap
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl
import okio.ByteString.Companion.toByteString

internal const val ARTWORK_MEMORY_BUDGET = 8 * 1_024 * 1_024
private const val FAILURE_CAPACITY = 256
private const val FAILURE_TRANSIENT = 60_000L
private const val FAILURE_STABLE = 10 * FAILURE_TRANSIENT

/** Aggregate counters contain no destinations or station identities. */
internal data class ArtworkStats(
    val requests: Int,
    val decoded: Int,
    val failures: Map<ArtworkFailure, Int>,
    val memoryHits: Int,
    val diskHits: Int,
    val misses: Int,
    val bytes: Long,
    val memoryBytes: Int,
    val diskBytes: Long,
    val queue: ArtworkQueueStats,
)

internal class StationArtworkStore(
    cache: () -> File,
    private val clock: () -> Long = System::currentTimeMillis,
    memoryBudget: Int = ARTWORK_MEMORY_BUDGET,
    private val fetch: (suspend (HttpUrl, () -> Unit, (Long) -> Unit) -> EncodedArtwork)? = null,
) {
    constructor(
        cache: File,
        clock: () -> Long = System::currentTimeMillis,
        memoryBudget: Int = ARTWORK_MEMORY_BUDGET,
        fetch: (suspend (HttpUrl, () -> Unit, (Long) -> Unit) -> EncodedArtwork)? = null,
    ) : this({ cache }, clock, memoryBudget, fetch)

    private data class MemoryEntry(val bitmap: Bitmap, val createdAt: Long)

    private val lock = Any()
    private val http by lazy { ArtworkHttpClient() }
    // Android's cacheDir lookup can touch disk. Only workers and off-main diagnostics use this cache.
    private val disk by lazy { ArtworkDiskCache(File(cache(), ARTWORK_CACHE_DIRECTORY), clock) }
    private val memory = object : LruCache<String, MemoryEntry>(memoryBudget) {
        override fun sizeOf(key: String, value: MemoryEntry): Int = value.bitmap.allocationByteCount
    }
    private val failures = LinkedHashMap<String, Long>(16, 0.75f, true)
    private val requests = ArtworkRequests<Bitmap>(CoroutineScope(SupervisorJob() + Dispatchers.IO))
    private val transferred = AtomicLong()
    private val calls = AtomicInteger()
    private val decoded = AtomicInteger()
    private val misses = AtomicInteger()
    private val memoryHits = AtomicInteger()
    private val diskHits = AtomicInteger()
    private val failureCounts = ArtworkFailure.entries.associateWith { AtomicInteger() }

    suspend fun load(raw: String?, variant: ArtworkVariant = ArtworkVariant.Thumbnail): Bitmap? {
        val url = artworkUrl(raw) ?: return null
        val key = artworkKey(url, variant)
        if (hasFailure(key)) return null
        lookupMemory(key)?.let { return it }
        return requests.obtain(key) { loadEntry(url, key, variant) }
    }

    fun trimMemory() = synchronized(lock) { memory.evictAll() }

    /** Called off the main thread by diagnostics. */
    fun stats(): ArtworkStats = ArtworkStats(
        calls.get(), decoded.get(), failureCounts.mapValues { it.value.get() },
        memoryHits.get(), diskHits.get(), misses.get(), transferred.get(), memory.size(),
        disk.bytesUsed(), requests.stats(),
    )

    private suspend fun loadEntry(url: HttpUrl, key: String, variant: ArtworkVariant): Bitmap? {
        if (hasFailure(key)) return null
        lookupMemory(key)?.let { return it }
        disk.read(key)?.let { cached ->
            val bitmap = decodeArtwork(EncodedArtwork(cached.bytes, "image/png"), variant, fromCache = true)
            currentCoroutineContext().ensureActive()
            if (bitmap != null) {
                diskHits.incrementAndGet()
                return saveMemory(key, bitmap, cached.createdAt)
            }
            disk.remove(key)
        }
        misses.incrementAndGet()
        return try {
            val transfer = fetch ?: http::fetch
            val encoded = transfer(url, { calls.incrementAndGet() }, { transferred.addAndGet(it) })
            currentCoroutineContext().ensureActive()
            val bitmap = decodeArtwork(encoded, variant) ?: throw ArtworkException(ArtworkFailure.Image)
            currentCoroutineContext().ensureActive()
            val created = clock()
            decoded.incrementAndGet()
            val output = ByteArrayOutputStream()
            if (bitmap.compress(Bitmap.CompressFormat.PNG, 100, output) && output.size() <= MAX_DISK_IMAGE) {
                currentCoroutineContext().ensureActive()
                disk.write(key, ArtworkDiskEntry(output.toByteArray(), created))
            }
            currentCoroutineContext().ensureActive()
            saveMemory(key, bitmap, created)
        } catch (failure: ArtworkException) {
            currentCoroutineContext().ensureActive()
            rememberFailure(key, failure)
            null
        }
    }

    private fun saveMemory(key: String, bitmap: Bitmap, createdAt: Long): Bitmap = synchronized(lock) {
        memory.put(key, MemoryEntry(bitmap, createdAt))
        bitmap
    }

    private fun lookupMemory(key: String): Bitmap? = synchronized(lock) {
        val entry = memory.get(key) ?: return null
        if (!freshArtwork(entry.createdAt, clock())) {
            memory.remove(key)
            return null
        }
        memoryHits.incrementAndGet()
        entry.bitmap
    }

    private fun hasFailure(key: String): Boolean = synchronized(lock) {
        val expires = failures[key] ?: return false
        if (clock() < expires) return true
        failures.remove(key)
        false
    }

    private fun rememberFailure(key: String, failure: ArtworkException) = synchronized(lock) {
        failureCounts.getValue(failure.reason).incrementAndGet()
        val stable = failure.reason in setOf(ArtworkFailure.Policy, ArtworkFailure.Image) || failure.status == 404
        failures[key] = clock() + if (stable) FAILURE_STABLE else FAILURE_TRANSIENT
        if (failures.size > FAILURE_CAPACITY) failures.remove(failures.keys.first())
    }
}

internal fun artworkKey(url: HttpUrl, variant: ArtworkVariant): String = MessageDigest.getInstance("SHA-256")
    .digest("artwork-v1\n${variant.pixels}\n$url".toByteArray(Charsets.UTF_8)).toByteString().hex()
