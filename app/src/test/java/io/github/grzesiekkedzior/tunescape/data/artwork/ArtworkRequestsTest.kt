package io.github.grzesiekkedzior.tunescape.data.artwork

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

class ArtworkRequestsTest {
    @Test
    fun retirementDropsSharedAndPendingResultsButKeepsAnActivePermitUntilCleanup() = runBlocking {
        withTimeout(3_000) {
            val queue = ArtworkRequests<String>(this, activeLimit = 1, pendingLimit = 2)
            val started = CompletableDeferred<Unit>()
            val cleaning = CompletableDeferred<Unit>()
            val finishCleanup = CompletableDeferred<Unit>()
            val one = async(start = CoroutineStart.UNDISPATCHED) {
                queue.obtain("same") {
                    started.complete(Unit)
                    try {
                        awaitCancellation()
                    } finally {
                        withContext(NonCancellable) {
                            cleaning.complete(Unit)
                            finishCleanup.await()
                        }
                    }
                }
            }
            started.await()
            val shared = async(start = CoroutineStart.UNDISPATCHED) {
                queue.obtain("same") { error("Duplicate artwork ran") }
            }
            val pending = async(start = CoroutineStart.UNDISPATCHED) {
                queue.obtain("pending") { error("Retired pending artwork ran") }
            }
            queue.retireAll()
            try {
                assertEquals(listOf(null, null, null), listOf(one, shared, pending).awaitAll())
                cleaning.await()
                assertNull(queue.obtain("blocked", admit = { false }) { error("Disabled artwork ran") })
                val next = async(start = CoroutineStart.UNDISPATCHED) { queue.obtain("same") { "fresh" } }
                assertEquals(1, queue.stats().active)
                assertEquals(1, queue.stats().pending)
                assertFalse(next.isCompleted)
                finishCleanup.complete(Unit)
                assertEquals("fresh", next.await())
                assertEquals(1, queue.stats().peakActive)
            } finally {
                finishCleanup.complete(Unit)
            }
        }
    }
    @Test
    fun lastConsumerCancelsWorkButOtherConsumerKeepsSharedWorkAlive() = runBlocking {
        withTimeout(3_000) {
            val queue = ArtworkRequests<String>(this)
            val started = CompletableDeferred<Unit>()
            val released = CompletableDeferred<Unit>()
            val one = async(start = CoroutineStart.UNDISPATCHED) {
                queue.obtain("same") {
                    try {
                        started.complete(Unit)
                        awaitCancellation()
                    } finally {
                        released.complete(Unit)
                    }
                }
            }
            started.await()
            val two = async(start = CoroutineStart.UNDISPATCHED) {
                queue.obtain("same") { error("Started a duplicate request") }
            }
            one.cancelAndJoin()
            assertFalse(released.isCompleted)
            two.cancelAndJoin()
            released.await()
            assertEquals(1, queue.stats().shared)
            assertEquals(1, queue.stats().cancelled)
            assertEquals("new", queue.obtain("same") { "new" })
        }
    }

    @Test
    fun boundsActiveAndWaitingWorkAndDropsAnObsoletePendingItem() = runBlocking {
        withTimeout(3_000) {
            val queue = ArtworkRequests<Int>(this)
            val entered = Channel<Int>(Channel.UNLIMITED)
            val release = CompletableDeferred<Unit>()
            fun submit(index: Int) = async(start = CoroutineStart.UNDISPATCHED) {
                queue.obtain("$index") { entered.send(index); release.await(); index }
            }
            val first = (0 until MAX_ACTIVE_ARTWORK).map(::submit)
            val waiting = (MAX_ACTIVE_ARTWORK until MAX_ACTIVE_ARTWORK + MAX_PENDING_ARTWORK).map(::submit)
            assertEquals(MAX_ACTIVE_ARTWORK, queue.stats().active)
            assertEquals(MAX_PENDING_ARTWORK, queue.stats().pending)
            assertNull(queue.obtain("overflow") { error("Overflow should never start") })
            assertEquals((0..3).toSet(), List(4) { entered.receive() }.toSet())
            waiting.last().cancelAndJoin()
            val newest = submit(100)
            assertFalse(newest.isCompleted)
            release.complete(Unit)
            assertEquals((0..34).toList(), (first + waiting.dropLast(1)).awaitAll())
            assertEquals(100, newest.await())
            assertEquals(0, queue.stats().pending)
            assertEquals(MAX_ACTIVE_ARTWORK, queue.stats().peakActive)
            assertEquals(MAX_PENDING_ARTWORK, queue.stats().peakPending)
            assertEquals(1, queue.stats().cancelled)
        }
    }

    @Test
    fun hashesArtworkIdentityAndVariantWithoutUsingTheUrlAsAFileName() {
        val first = checkNotNull(artworkUrl("https://radio.example/logo.png?variant=blue"))
        val changed = checkNotNull(artworkUrl("https://radio.example/logo.png?variant=red"))
        val thumbnail = artworkKey(first, ArtworkVariant.Thumbnail)
        assertTrue(thumbnail.matches(Regex("[0-9a-f]{64}")))
        assertEquals(thumbnail, artworkKey(first, ArtworkVariant.Thumbnail))
        assertNotEquals(thumbnail, artworkKey(changed, ArtworkVariant.Thumbnail))
        assertNotEquals(thumbnail, artworkKey(first, ArtworkVariant.Large))
    }
}
