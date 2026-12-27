package io.github.grzesiekkedzior.tunescape.data.updates

import io.github.grzesiekkedzior.tunescape.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val AUTOMATIC = "automatic_v1"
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
) {
    private val current = MutableStateFlow(UpdateState(saving = true))
    val state = current.asStateFlow()
    private var foreground = false
    private var automaticJob: Job? = null
    private var skipped: String? = null
    private var lastAttempt = 0L

    init {
        scope.launch {
            try {
                val values = withContext(Dispatchers.IO) {
                    Triple(read(AUTOMATIC), read(SKIPPED), read(ATTEMPT))
                }
                skipped = values.second as? String
                lastAttempt = values.third as? Long ?: 0L
                current.value = UpdateState(automatic = values.first == true)
                schedule()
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
        if (!enabled) automaticJob?.cancel()
        current.value = current.value.copy(saving = true, saveFailed = false)
        scope.launch {
            val saved = save(AUTOMATIC, enabled)
            current.value = current.value.copy(automatic = enabled && saved, saving = false, saveFailed = !saved)
            if (saved) schedule()
        }
    }

    private fun schedule() {
        if (!foreground || !current.value.automatic || current.value.saving || automaticJob?.isActive == true) return
        automaticJob = scope.launch {
            delay(startupDelay)
            val time = now()
            val inCooldown = lastAttempt > 0 && time - lastAttempt < DAY
            if (current.value.result != null || time <= 0 || inCooldown) return@launch
            // Reserve the interval before dispatch, including failed or cancelled attempts.
            if (!save(ATTEMPT, time)) return@launch
            lastAttempt = time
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
        } catch (_: IllegalStateException) {
            false
        }
    }
}
