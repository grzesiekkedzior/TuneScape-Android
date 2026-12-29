package io.github.grzesiekkedzior.tunescape.data.artwork

import android.graphics.Bitmap
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val staleResults: Int,
)

internal enum class ArtworkClearResult { Cleared, Incomplete }

internal data class ArtworkStoreState(
    val enabled: Boolean,
    val generation: Long = 0,
    val demandRevision: Long = 0,
    val clearing: Boolean = false,
    val usageMeasured: Boolean = false,
    val usage: ArtworkDiskUsage? = null,
    val clearResult: ArtworkClearResult? = null,
)

internal class StationArtworkStore(
    cache: () -> File,
    private val clock: () -> Long = System::currentTimeMillis,
    memoryBudget: Int = ARTWORK_MEMORY_BUDGET,
    private val fetch: (suspend (HttpUrl, () -> Unit, (Long) -> Unit) -> EncodedArtwork)? = null,
    initiallyEnabled: Boolean = true,
    private val decode: (EncodedArtwork, ArtworkVariant, Boolean) -> Bitmap? = ::decodeArtwork,
) {
    constructor(
        cache: File,
        clock: () -> Long = System::currentTimeMillis,
        memoryBudget: Int = ARTWORK_MEMORY_BUDGET,
        fetch: (suspend (HttpUrl, () -> Unit, (Long) -> Unit) -> EncodedArtwork)? = null,
        initiallyEnabled: Boolean = true,
        decode: (EncodedArtwork, ArtworkVariant, Boolean) -> Bitmap? = ::decodeArtwork,
    ) : this({ cache }, clock, memoryBudget, fetch, initiallyEnabled, decode)

    private data class MemoryEntry(val bitmap: Bitmap, val createdAt: Long)

    private val lock = Any()
    private val http by lazy { ArtworkHttpClient() }
    // Android's cacheDir lookup can touch disk. Only workers and off-main diagnostics use this cache.
    private val disk by lazy { ArtworkDiskCache(File(cache(), ARTWORK_CACHE_DIRECTORY), clock) }
    private val memory = object : LruCache<String, MemoryEntry>(memoryBudget) {
        override fun sizeOf(key: String, value: MemoryEntry): Int = value.bitmap.allocationByteCount
    }
    private val failures = LinkedHashMap<String, Long>(16, 0.75f, true)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requests = ArtworkRequests<Bitmap>(scope, lock = lock)
    private val current = MutableStateFlow(ArtworkStoreState(initiallyEnabled))
    val state = current.asStateFlow()
    private val diskRevision = MutableStateFlow(0L)
    private val transferred = AtomicLong()
    private val calls = AtomicInteger()
    private val decoded = AtomicInteger()
    private val misses = AtomicInteger()
    private val memoryHits = AtomicInteger()
    private val diskHits = AtomicInteger()
    private val staleResults = AtomicInteger()
    private val failureCounts = ArtworkFailure.entries.associateWith { AtomicInteger() }

    suspend fun load(
        raw: String?, variant: ArtworkVariant = ArtworkVariant.Thumbnail, expectedGeneration: Long? = null,
    ): Bitmap? {
        val snapshot = current.value
        if (!snapshot.enabled || snapshot.clearing ||
            (expectedGeneration != null && snapshot.generation != expectedGeneration)
        ) return null
        val generation = snapshot.generation
        val url = artworkUrl(raw) ?: return null
        val key = artworkKey(url, variant)
        synchronized(lock) {
            if (!eligible(generation) || hasFailure(key)) return null
            lookupMemory(key)?.let { return it }
        }
        val result = requests.obtain(key, admit = { eligible(generation) }) { loadEntry(url, key, variant, generation) }
        return result?.takeIf { eligible(generation) }
    }

    fun setEnabled(enabled: Boolean) = synchronized(lock) {
        val snapshot = current.value
        if (snapshot.enabled == enabled) return@synchronized
        current.value = snapshot.copy(
            enabled = enabled,
            generation = snapshot.generation + 1,
            demandRevision = snapshot.demandRevision + if (enabled) 1 else 0,
        )
        if (!enabled) {
            memory.evictAll()
            requests.retireAll()
        }
        diskRevision.update { it + 1 }
    }

    fun clearCache() {
        synchronized(lock) {
            val snapshot = current.value
            if (snapshot.clearing) return
            current.value = snapshot.copy(clearing = true, generation = snapshot.generation + 1, clearResult = null)
            requests.retireAll()
            memory.evictAll()
            failures.clear()
        }
        scope.launch {
            var result: ArtworkDiskClear? = null
            try {
                result = disk.clear()
            } catch (_: SecurityException) {
                // The user receives incomplete maintenance if private storage became unavailable.
            } finally {
                synchronized(lock) {
                    current.value = current.value.copy(
                        clearing = false, usageMeasured = true, usage = result?.usage,
                        clearResult = if (result?.complete == true) ArtworkClearResult.Cleared else ArtworkClearResult.Incomplete,
                    )
                }
            }
        }
    }

    /** Collected only while Settings is visible. Changes during a scan coalesce into the next sample. */
    suspend fun observeDiskUsage() {
        diskRevision.collect {
            val before = current.value
            if (!before.clearing) {
                val usage = withContext(Dispatchers.IO) {
                    try { disk.measure() } catch (_: SecurityException) { null }
                }
                synchronized(lock) {
                    val latest = current.value
                    if (!latest.clearing && latest.generation == before.generation) {
                        current.value = latest.copy(usage = usage, usageMeasured = true)
                    }
                }
            }
            delay(250)
        }
    }

    fun trimMemory() = synchronized(lock) { memory.evictAll() }

    /** Called off the main thread by diagnostics. */
    fun stats(): ArtworkStats = ArtworkStats(
        calls.get(), decoded.get(), failureCounts.mapValues { it.value.get() },
        memoryHits.get(), diskHits.get(), misses.get(), transferred.get(), memory.size(),
        disk.bytesUsed(), requests.stats(), staleResults.get(),
    )

    private fun eligible(generation: Long): Boolean = current.value.let {
        it.enabled && !it.clearing && it.generation == generation
    }

    private fun discardStale(generation: Long): Boolean {
        if (eligible(generation)) return false
        staleResults.incrementAndGet()
        return true
    }

    private suspend fun loadEntry(url: HttpUrl, key: String, variant: ArtworkVariant, generation: Long): Bitmap? {
        synchronized(lock) {
            if (!eligible(generation) || hasFailure(key)) return null
            lookupMemory(key)?.let { return it }
        }
        disk.read(key) { eligible(generation) }?.let { cached ->
            val bitmap = decode(EncodedArtwork(cached.bytes, "image/png"), variant, true)
            if (discardStale(generation)) return null
            currentCoroutineContext().ensureActive()
            if (bitmap != null) {
                diskHits.incrementAndGet()
                return saveMemory(key, bitmap, cached.createdAt, generation)
            }
            disk.remove(key) { eligible(generation) }
            diskRevision.update { it + 1 }
        }
        if (discardStale(generation)) return null
        misses.incrementAndGet()
        return try {
            val transfer = fetch ?: http::fetch
            val encoded = transfer(url, {
                if (!eligible(generation)) throw CancellationException("Artwork generation retired")
                calls.incrementAndGet()
            }, { transferred.addAndGet(it) })
            if (discardStale(generation)) return null
            currentCoroutineContext().ensureActive()
            val bitmap = decode(encoded, variant, false) ?: throw ArtworkException(ArtworkFailure.Image)
            if (discardStale(generation)) return null
            currentCoroutineContext().ensureActive()
            val created = clock()
            decoded.incrementAndGet()
            val output = ByteArrayOutputStream()
            if (bitmap.compress(Bitmap.CompressFormat.PNG, 100, output) && output.size() <= MAX_DISK_IMAGE) {
                currentCoroutineContext().ensureActive()
                disk.write(key, ArtworkDiskEntry(output.toByteArray(), created)) { eligible(generation) }
                diskRevision.update { it + 1 }
            }
            if (discardStale(generation)) return null
            currentCoroutineContext().ensureActive()
            saveMemory(key, bitmap, created, generation)
        } catch (failure: ArtworkException) {
            currentCoroutineContext().ensureActive()
            synchronized(lock) { if (eligible(generation)) rememberFailure(key, failure) }
            null
        }
    }

    private fun saveMemory(key: String, bitmap: Bitmap, createdAt: Long, generation: Long): Bitmap? = synchronized(lock) {
        if (discardStale(generation)) return null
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
