package io.github.grzesiekkedzior.tunescape.data.updates

import io.github.grzesiekkedzior.tunescape.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

internal const val AUTOMATIC = "automatic_v1"
private const val SKIPPED = "skipped_v1"
private const val ATTEMPT = "attempt_v1"
private const val DAY = 86_400_000L

internal sealed interface CheckResult {
    data object Checking : CheckResult
    data object Current : CheckResult
    data object Failed : CheckResult
    data class Available(val release: Release, val latest: Version) : CheckResult
}

internal data class UpdateState(
    val automatic: Boolean = false,
    val confirmedAutomatic: Boolean = false,
    val unsavedAutomatic: Boolean? = null,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val result: CheckResult? = null,
)

/** One process-wide owner. All events are serialized on Main, storage runs on IO. */
internal class UpdateCoordinator(
    private val scope: CoroutineScope,
    private val read: (String) -> Any?,
    private val commit: (String, Any) -> Boolean,
    private val source: ReleaseSource,
    private val now: () -> Long = System::currentTimeMillis,
    private val startupDelay: Long = 5000,
    private val elapsed: (() -> Long)? = null,
    private val bootCount: () -> Int = { -1 },
) {
    private val current = MutableStateFlow(UpdateState(saving = true))
    val state = current.asStateFlow()
    private var foreground = false
    private var automaticJob: Job? = null
    private var skipped: String? = null
    private var lastAttempt = 0L
    private var lastElapsed: Long? = null
    private var boot = -1

    init {
        scope.launch {
            try {
                val values = withContext(Dispatchers.IO) {
                    boot = bootCount()
                    Triple(read(AUTOMATIC), read(SKIPPED), read(ATTEMPT))
                }
                skipped = values.second as? String
                val stamp = values.third.toString().split(':')
                lastAttempt = stamp.first().toLongOrNull() ?: 0L
                if (boot >= 0 && stamp.getOrNull(2)?.toIntOrNull() == boot) {
                    lastElapsed = stamp.getOrNull(1)?.toLongOrNull()
                }
                val enabled = values.first == true
                current.value = UpdateState(automatic = enabled, confirmedAutomatic = enabled)
                schedule()
            } catch (_: IOException) {
                current.value = UpdateState(saveFailed = true)
            } catch (_: IllegalStateException) {
                current.value = UpdateState(saveFailed = true)
            }
        }
    }

    fun setForeground(active: Boolean) {
        foreground = active
        if (active) schedule() else automaticJob?.cancel()
    }

    fun setAutomatic(enabled: Boolean) {
        if (current.value.saving) return
        if (enabled == current.value.confirmedAutomatic && current.value.unsavedAutomatic != null) {
            current.value = current.value.copy(automatic = enabled, unsavedAutomatic = null)
            schedule()
            return
        }
        if (!enabled) automaticJob?.cancel()
        current.value = current.value.copy(
            automatic = false,
            saving = true,
            unsavedAutomatic = null,
        )
        scope.launch {
            val saved = save(AUTOMATIC, enabled)
            current.value = current.value.copy(
                automatic = enabled && saved,
                confirmedAutomatic = if (saved) enabled else current.value.confirmedAutomatic,
                unsavedAutomatic = if (saved) null else enabled,
                saving = false,
            )
            if (saved) schedule()
        }
    }

    private suspend fun reserve(time: Long, uptime: Long?): Boolean {
        val stamp = if (uptime == null) time else "$time:$uptime:$boot"
        // A foreground transition can cancel the caller while the disk write is already running.
        return withContext(NonCancellable) {
            val saved = save(ATTEMPT, stamp)
            if (saved) {
                lastAttempt = time
                lastElapsed = uptime
            }
            saved
        }
    }

    private fun schedule() {
        if (!foreground || !current.value.automatic || current.value.saving || automaticJob?.isActive == true) return
        val retiring = automaticJob
        automaticJob = scope.launch {
            delay(startupDelay)
            retiring?.join()
            val time = now()
            if (current.value.result != null || time <= 0) return@launch
            val uptime = elapsed?.invoke()
            val previous = lastElapsed
            if (uptime != null && previous != null && uptime >= previous) {
                if (uptime - previous < DAY) return@launch
            } else if (lastAttempt > time) {
                // Unknown elapsed interval after reboot or a legacy future date. Start one quiet day.
                reserve(time, uptime)
                return@launch
            } else if (lastAttempt > 0 && time - lastAttempt < DAY) return@launch
            // Reserve the interval before dispatch, including failed or cancelled attempts.
            if (!reserve(time, uptime)) return@launch
            currentCoroutineContext().ensureActive()
            if (current.value.result == null) checkRelease(manual = false)
        }
    }

    fun manualCheck() {
        if (current.value.result != null) return
        automaticJob?.cancel()
        current.value = current.value.copy(result = CheckResult.Checking)
        scope.launch { checkRelease(manual = true) }
    }

    private suspend fun checkRelease(manual: Boolean) {
        val release = source.latest()
        currentCoroutineContext().ensureActive()
        val latest = release?.let { version(it.tag) }
        val installed = version(BuildConfig.VERSION_NAME)
        val result = when {
            latest == null || installed == null -> CheckResult.Failed
            latest <= installed -> CheckResult.Current
            else -> CheckResult.Available(release, latest)
        }
        if (manual || result is CheckResult.Available && result.latest.toString() != skipped) {
            current.value = current.value.copy(result = result)
        }
    }

    fun dismiss() {
        if (current.value.result != CheckResult.Checking) current.value = current.value.copy(result = null)
    }

    fun skip() {
        val available = current.value.result as? CheckResult.Available ?: return
        skipped = available.latest.toString()
        dismiss()
        scope.launch {
            if (!save(SKIPPED, available.latest.toString())) current.value = current.value.copy(saveFailed = true)
        }
    }

    private suspend fun save(key: String, value: Any) = withContext(Dispatchers.IO) {
        try {
            commit(key, value)
        } catch (_: IOException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }
}
