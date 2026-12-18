package io.github.grzesiekkedzior.tunescape.ui.nowplaying

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

internal fun waveformMayAnimate(playing: Boolean, resumed: Boolean, windowFocused: Boolean, screenAvailable: Boolean) =
    playing && resumed && windowFocused && screenAvailable

internal suspend fun awaitWaveformScreenAvailable(isInteractive: () -> Boolean, isKeyguardLocked: () -> Boolean): Boolean {
    // A wake or user-present notification can precede the keyguard's final state transition.
    // Retry only while the display is interactive and the player still owns a resumed, focused window.
    while (isInteractive()) {
        if (!isKeyguardLocked()) return true
        delay(100)
    }
    return false
}

@Composable
internal fun PlaybackWaveform(playing: Boolean, modifier: Modifier) {
    val phase = rememberPlaybackWaveformPhase(playing)
    val color = UiColors.action.copy(alpha = 0.72f)
    Canvas(modifier.widthIn(max = 320.dp).fillMaxWidth(0.76f).testTag("playback-waveform")) {
        val bars = 35
        val pitch = size.width / bars
        val middle = size.height / 2f
        val wave = phase.floatValue
        repeat(bars) { index ->
            val x = (index + 0.5f) * pitch
            val position = index.toDouble() / (bars - 1)
            val envelope = sin(PI * position)
            val amplitude = 0.35 + 0.65 * (0.5 + 0.5 * sin(2 * PI * (position * 2.4 - wave)))
            val half = (middle * (0.12 + 0.67 * envelope * amplitude)).toFloat()
            drawLine(color, Offset(x, middle - half), Offset(x, middle + half),
                strokeWidth = minOf(pitch * 0.42f, 3.dp.toPx()), cap = StrokeCap.Round)
        }
    }
}

@Composable
internal fun MiniPlayerWaveform(playing: Boolean, modifier: Modifier) {
    val phase = rememberPlaybackWaveformPhase(playing, frameDelayMillis = 33)
    val color = UiColors.accent
    Canvas(modifier.fillMaxWidth().testTag("mini-player-waveform")) {
        val bars = (size.width / 4.5.dp.toPx()).toInt().coerceIn(24, 72)
        val pitch = size.width / bars
        val middle = size.height / 2f
        val wave = phase.floatValue
        repeat(bars) { index ->
            val x = (index + 0.5f) * pitch
            val position = index.toDouble() / (bars - 1)
            val crest = 0.5 + 0.5 * sin(2 * PI * (position * 3.4 - wave))
            val texture = 0.5 + 0.5 * sin(2 * PI * (position * 21 - wave * 2))
            val envelope = sin(PI * position)
            val half = (middle * (0.09 + envelope * crest * (0.33 + 0.55 * texture))).toFloat()
            drawLine(color, Offset(x, middle - half), Offset(x, middle + half),
                strokeWidth = minOf(pitch * 0.46f, 2.dp.toPx()), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun rememberPlaybackWaveformPhase(playing: Boolean, frameDelayMillis: Long = 0): FloatState {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val resumed = lifecycleState == Lifecycle.State.RESUMED
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val eligible = playing && resumed && windowFocused
    val screenAvailable by produceState(false, context, eligible) {
        value = false
        if (!eligible) return@produceState

        val power = context.getSystemService(PowerManager::class.java)
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val changes = Channel<Unit>(Channel.CONFLATED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) value = false
                changes.trySend(Unit)
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            // Revalidate on every resumed/focused entry, even if a broadcast was missed or arrived early.
            changes.trySend(Unit)
            for (change in changes) {
                value = awaitWaveformScreenAvailable({ power.isInteractive }, { keyguard.isKeyguardLocked })
            }
        } finally {
            context.unregisterReceiver(receiver)
            changes.close()
        }
    }
    val animate = waveformMayAnimate(playing, resumed, windowFocused, screenAvailable)
    val durationScale = produceState(0f, context, animate) {
        value = 0f
        if (!animate) return@produceState

        val resolver = context.contentResolver
        val setting = Settings.Global.ANIMATOR_DURATION_SCALE
        val changes = Channel<Unit>(Channel.CONFLATED)
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { changes.trySend(Unit) }
        }
        try {
            resolver.registerContentObserver(Settings.Global.getUriFor(setting), false, observer)
            // Read the current value on entry, including changes made while this screen was absent.
            changes.trySend(Unit)
            for (change in changes) {
                val scale = withContext(Dispatchers.IO) { Settings.Global.getFloat(resolver, setting, 1f) }
                value = scale.takeIf { it.isFinite() && it > 0f } ?: 0f
            }
        } finally {
            resolver.unregisterContentObserver(observer)
            changes.close()
        }
    }.value
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate, durationScale, frameDelayMillis) {
        phase.floatValue = 0f
        if (!animate || durationScale <= 0f) return@LaunchedEffect
        val start = withFrameNanos { it }
        val cycle = 1_550_000_000.0 * durationScale
        while (isActive) {
            if (frameDelayMillis > 0) delay(frameDelayMillis)
            withFrameNanos { now -> phase.floatValue = (((now - start) % cycle) / cycle).toFloat() }
        }
    }
    return phase
}
