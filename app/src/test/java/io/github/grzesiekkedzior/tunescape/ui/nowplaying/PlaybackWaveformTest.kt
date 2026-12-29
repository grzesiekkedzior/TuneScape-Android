package io.github.grzesiekkedzior.tunescape.ui.nowplaying

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackWaveformTest {
    @Test
    fun earlyWakeNotificationRecoversWhenKeyguardUnlocksWithoutAnotherNotification() = runBlocking {
        var locked = true
        val checked = CompletableDeferred<Unit>()
        val available = async {
            awaitWaveformScreenAvailable({ true }, {
                checked.complete(Unit)
                locked
            })
        }
        withTimeout(2_000) { checked.await() }
        assertFalse(available.isCompleted)
        locked = false
        assertTrue(withTimeout(2_000) { available.await() })
    }

    @Test
    fun screenOffWhileWaitingForUnlockDoesNotEnableAnimation() = runBlocking {
        var interactive = true
        val checked = CompletableDeferred<Unit>()
        val available = async {
            awaitWaveformScreenAvailable({ interactive }, {
                checked.complete(Unit)
                true
            })
        }
        withTimeout(2_000) { checked.await() }
        interactive = false
        assertFalse(withTimeout(2_000) { available.await() })
    }

    @Test
    fun losingEligibilityCancelsPendingUnlockCheck() = runBlocking {
        val checked = CompletableDeferred<Unit>()
        val available = async {
            awaitWaveformScreenAvailable({ true }, {
                checked.complete(Unit)
                true
            })
        }
        withTimeout(2_000) { checked.await() }
        available.cancelAndJoin()
        assertTrue(available.isCancelled)
    }
}
