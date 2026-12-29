package io.github.grzesiekkedzior.tunescape.playback

internal val sleepMinutes = listOf(5, 15, 30, 45, 60, 90)

internal data class SleepDeadline(val elapsedMillis: Long) {
    fun remainingSeconds(now: Long) = ((elapsedMillis - now).coerceAtLeast(0) + 999) / 1000
}

/** Serialized on the service looper. Identity distinguishes replacements in the same millisecond. */
internal class SleepTimer(
    private val now: () -> Long,
    private val schedule: (Long, () -> Unit) -> ScheduledPlaybackTask,
    private val publish: (SleepDeadline?) -> Unit,
    private val stopPlayback: () -> Unit,
) {
    private var active: SleepDeadline? = null
    private var task: ScheduledPlaybackTask? = null

    fun start(minutes: Int) {
        require(minutes in sleepMinutes)
        val deadline = SleepDeadline(now() + minutes * 60_000L)
        task?.cancel()
        active = deadline
        arm(deadline)
        publish(deadline)
    }

    private fun arm(deadline: SleepDeadline) {
        task = schedule(deadline.elapsedMillis - now()) {
            if (active === deadline) {
                if (!expireIfDue()) {
                    task?.cancel()
                    arm(deadline)
                }
            }
        }
    }

    fun expireIfDue(): Boolean {
        val deadline = active ?: return false
        if (now() < deadline.elapsedMillis) return false
        cancel()
        stopPlayback()
        return true
    }

    fun cancel() {
        active = null
        task?.cancel()
        task = null
        publish(null)
    }
}
