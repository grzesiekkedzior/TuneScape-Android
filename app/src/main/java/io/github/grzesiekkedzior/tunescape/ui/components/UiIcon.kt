package io.github.grzesiekkedzior.tunescape.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.SurfaceStyle
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.surfaceDetails

// Local outline drawings on a 24-unit grid.
internal enum class Glyph(outline: String, val solid: Boolean = false) {
    Search("M16.5 10 A6.5 6.5 0 1 1 3.5 10 A6.5 6.5 0 0 1 16.5 10 M15 15 L21 21"),
    History("M3 11 A9 9 0 1 1 5 18 M3 5 V11 H9 M12 7 V12 L16 15"),
    Heart("M12 21 L3.7 12.9 C-2.8 6.7 6.6 0.4 12 6.6 C17.4 0.4 26.8 6.7 20.3 12.9 Z"),
    HeartOn("M12 21 L3.7 12.9 C-2.8 6.7 6.6 0.4 12 6.6 C17.4 0.4 26.8 6.7 20.3 12.9 Z", true),
    Play("M7 4 L21 12 L7 20 Z", true),
    Pause("M8 5 V19 M16 5 V19"),
    Stop("M6 6 H18 V18 H6 Z", true),
    Discover("M22 12 A10 10 0 1 1 2 12 A10 10 0 0 1 22 12 M16.5 7.5 L14 14 L7.5 16.5 L10 10 Z"),
    Gear("M8.75 4.15 L10.38 3.66 L10.54 1.6 L13.46 1.6 L13.62 3.66 L15.25 4.15 L15.25 4.15 L16.75 4.95 L18.32 3.61 L20.39 5.68 L19.05 7.25 L19.85 8.75 L19.85 8.75 L20.34 10.38 L22.4 10.54 L22.4 13.46 L20.34 13.62 L19.85 15.25 L19.85 15.25 L19.05 16.75 L20.39 18.32 L18.32 20.39 L16.75 19.05 L15.25 19.85 L15.25 19.85 L13.62 20.34 L13.46 22.4 L10.54 22.4 L10.38 20.34 L8.75 19.85 L8.75 19.85 L7.25 19.05 L5.68 20.39 L3.61 18.32 L4.95 16.75 L4.15 15.25 L4.15 15.25 L3.66 13.62 L1.6 13.46 L1.6 10.54 L3.66 10.38 L4.15 8.75 L4.15 8.75 L4.95 7.25 L3.61 5.68 L5.68 3.61 L7.25 4.95 L8.75 4.15 Z M15.5 12 A3.5 3.5 0 1 1 8.5 12 A3.5 3.5 0 0 1 15.5 12"),
    Back("M15 4 L7 12 L15 20"),
    Forward("M9 5 L16 12 L9 19"),
    ChevronUp("M4 16 L12 8 L20 16"),
    Music("M8 17 V5 L21 2 V15 M8 17 C8 21 2 22 2 18 C2 14 8 13 8 17 Z M21 15 C21 19 15 20 15 16 C15 12 21 11 21 15 Z"),
    Wave("M1 12 H5 L8 3 L12 21 L16 7 L19 12 H23"),
    HeaderWave("M2 12 H5 C7 12 7 6 9 6 C11 6 11 18 13 18 C15 18 15 9 17 9 C19 9 19 12 21 12 H22"),
    Tag("M2 3 H11 L22 13 L13 22 L2 11 Z M7.5 7.5 L7.6 7.5"),
    Close("M5 5 L19 19 M19 5 L5 19");

    val path by lazy { PathParser().parsePathString(outline).toPath() }
}

@Composable
internal fun UiIcon(glyph: Glyph, color: Color, modifier: Modifier = Modifier, size: Dp = Metrics.icon) {
    val style = UiVisuals.icons
    val outline = style.artwork?.outline(glyph)
    val path = outline?.parsedPath ?: glyph.path
    val solid = outline?.solid ?: glyph.solid
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, this.size.height / 24f, Offset.Zero) {
            if (solid) drawPath(path, color)
            else drawPath(path, color, style = Stroke(
                width = if (glyph == Glyph.Pause) style.pauseStrokeWidth else style.strokeWidth,
                cap = style.cap,
                join = style.join,
            ))
        }
    }
}

@Composable
internal fun IconAction(
    glyph: Glyph,
    description: String,
    color: Color,
    action: (() -> Unit)?,
    modifier: Modifier = Modifier,
    target: Dp = Metrics.touch,
    iconSize: Dp = Metrics.icon,
    background: Color = Color.Transparent,
    frame: SurfaceStyle? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val styles = UiVisuals.components
    val surface = frame ?: when (glyph) {
        Glyph.Play, Glyph.Pause -> if (background == Color.Transparent) styles.playbackButton else styles.primaryPlaybackButton
        Glyph.Stop -> styles.stopButton
        Glyph.Heart, Glyph.HeartOn -> styles.favoriteButton
        else -> styles.iconButton
    }
    val fill = surface.fill ?: background
    val decoration = Modifier.clip(surface.shape).background(fill)
        .surfaceDetails(
            if (focused) surface.copy(outlineInk = null) else surface,
            if (focused) UiColors.text else color,
            if (focused) UiVisuals.focusWidth else surface.outlineWidth,
        )
    val interaction = Modifier
        .onFocusChanged { focused = it.isFocused }
        .semantics { contentDescription = description }
        .clickable(enabled = action != null, role = Role.Button) { action?.invoke() }
    val inset = surface.frameInset
    val disabled = if (background == Color.Transparent || surface.fill != null) UiColors.disabled else UiColors.disabledOnAccent
    val ink = if (action == null) disabled else color
    Box(
        modifier.size(target).then(if (inset > 0.dp) {
            // Draw the inset frame within the same actionable node. A nested layout can expose
            // the label as a separate non-clickable accessibility node on Android.
            interaction.padding(inset).then(decoration)
        } else decoration.then(interaction)),
        contentAlignment = Alignment.Center,
    ) {
        UiIcon(glyph, ink, size = iconSize)
    }
}
