package io.github.grzesiekkedzior.tunescape.data.artwork

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class ArtworkQueueStats(
    val active: Int = 0,
    val pending: Int = 0,
    val peakActive: Int = 0,
    val peakPending: Int = 0,
    val shared: Int = 0,
    val cancelled: Int = 0,
)

/** Owns work only while a caller is interested. An active slot lasts until its job ends. */
internal class ArtworkRequests<T>(
    private val scope: CoroutineScope,
    private val activeLimit: Int = MAX_ACTIVE_ARTWORK,
    private val pendingLimit: Int = MAX_PENDING_ARTWORK,
    private val lock: Any = Any(),
) {
    private class Work<T>(val key: String, val load: suspend () -> T?) {
        val result = CompletableDeferred<T?>()
        var users = 1
        var job: Job? = null
    }

    private val byKey = mutableMapOf<String, Work<T>>()
    private val pending = ArrayDeque<Work<T>>()
    private var stats = ArtworkQueueStats()

    fun stats(): ArtworkQueueStats = synchronized(lock) { stats }

    suspend fun obtain(key: String, admit: () -> Boolean = { true }, load: suspend () -> T?): T? {
        val work = synchronized(lock) {
            if (!admit()) return null
            val existing = byKey[key]
            if (existing != null) {
                existing.users++
                stats = stats.copy(shared = stats.shared + 1)
                existing
            } else {
                if (stats.active == activeLimit && pending.size == pendingLimit) return null
                Work(key, load).also {
                    byKey[key] = it
                    if (stats.active < activeLimit) {
                        start(it)
                    } else {
                        pending.addLast(it)
                        stats = stats.copy(pending = pending.size, peakPending = maxOf(stats.peakPending, pending.size))
                    }
                }
            }
        }
        try {
            return work.result.await()
        } finally {
            val job = synchronized(lock) {
                work.users--
                if (work.users > 0 || work.result.isCompleted) return@synchronized null
                byKey.remove(key, work)
                stats = stats.copy(cancelled = stats.cancelled + 1)
                if (pending.remove(work)) {
                    stats = stats.copy(pending = pending.size)
                    work.result.cancel()
                }
                work.job
            }
            job?.cancel()
        }
    }

    fun retireAll() {
        val activeJobs = synchronized(lock) {
            val retired = byKey.values.toList()
            byKey.clear()
            pending.clear()
            stats = stats.copy(pending = 0, cancelled = stats.cancelled + retired.size)
            retired.mapNotNull { work ->
                work.result.complete(null)
                work.job
            }
        }
        if (activeJobs.isNotEmpty()) scope.launch { activeJobs.forEach { it.cancel() } }
    }

    // Called with lock held. Lazy creation ensures the job is published before its completion callback.
    private fun start(work: Work<T>) {
        val active = stats.active + 1
        stats = stats.copy(active = active, peakActive = maxOf(stats.peakActive, active))
        val job = scope.launch(start = CoroutineStart.LAZY) { work.result.complete(work.load()) }
        work.job = job
        job.invokeOnCompletion { failure ->
            synchronized(lock) {
                byKey.remove(work.key, work)
                stats = stats.copy(active = stats.active - 1)
                val next = pending.removeFirstOrNull()
                stats = stats.copy(pending = pending.size)
                if (next != null) start(next)
            }
            if (failure != null) work.result.cancel()
        }
        job.start()
    }
}
