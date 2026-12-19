package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** A decorative visual receives only the normalized phase and semantic ink. */
@Immutable
internal fun interface WaveformDrawing {
    fun DrawScope.draw(phase: Float, color: Color)
}

@Immutable
internal data class WaveformStyle(
    val drawing: WaveformDrawing,
    val useAccent: Boolean,
    val alpha: Float = 1f,
) {
    fun color(colors: TuneScapeColors): Color =
        (if (useAccent) colors.accent else colors.action).copy(alpha = alpha)
}

internal object DefaultWaveforms {
    val full = WaveformStyle(WaveformDrawing { wave, color ->
        val bars = 35
        val pitch = size.width / bars
        val middle = size.height / 2f
        repeat(bars) { index ->
            val x = (index + 0.5f) * pitch
            val position = index.toDouble() / (bars - 1)
            val envelope = sin(PI * position)
            val amplitude = 0.35 + 0.65 * (0.5 + 0.5 * sin(2 * PI * (position * 2.4 - wave)))
            val half = (middle * (0.12 + 0.67 * envelope * amplitude)).toFloat()
            drawLine(color, Offset(x, middle - half), Offset(x, middle + half),
                strokeWidth = minOf(pitch * 0.42f, 3.dp.toPx()), cap = StrokeCap.Round)
        }
    }, useAccent = false, alpha = .72f)

    val mini = WaveformStyle(WaveformDrawing { wave, color ->
        val bars = (size.width / 4.5.dp.toPx()).toInt().coerceIn(24, 72)
        val pitch = size.width / bars
        val middle = size.height / 2f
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
    }, useAccent = true)
}
