package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.ui.components.Glyph
import java.util.Locale

/** A static, bounded drawing. Implementations must be immutable and perform no I/O or animation. */
@Immutable
internal fun interface SurfaceTexture {
    fun prepare(scope: CacheDrawScope): DrawScope.() -> Unit
}

@Immutable
internal data class SurfaceStyle(
    val shape: Shape = RectangleShape,
    val outlineWidth: Dp = 0.dp,
    val texture: SurfaceTexture? = null,
    val fill: Color? = null,
    val outlineInk: Color? = null,
    val frameInset: Dp = 0.dp,
    val directOutline: Boolean = false,
)

/** Decoration is independent of sizing, layout, hit testing and semantic colors. */
internal fun Modifier.surfaceDetails(style: SurfaceStyle, ink: Color, width: Dp = style.outlineWidth): Modifier {
    val texture = style.texture
    val decorated = if (texture != null) drawWithCache {
        val outline = style.shape.createOutline(size, layoutDirection, this)
        val path = when (outline) {
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
            is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
            is Outline.Generic -> outline.path
        }
        val drawing = texture.prepare(this)
        onDrawBehind { clipPath(path) { drawing() } }
    } else this
    val borderInk = if (width > style.outlineWidth) ink else style.outlineInk ?: ink
    // Convex technical frames can use an inset native stroke without a border bitmap.
    if (width > 0.dp && style.directOutline && style.shape is ChamferedCornerShape) {
        return decorated.drawWithCache {
            val strokeWidth = width.toPx().coerceAtMost(minOf(size.width, size.height))
            val inset = strokeWidth / 2f
            val outline = style.shape.createOutline(
                Size(size.width - strokeWidth, size.height - strokeWidth), layoutDirection, this,
            ) as Outline.Generic
            val stroke = Stroke(strokeWidth)
            onDrawWithContent {
                drawContent()
                translate(inset, inset) { drawPath(outline.path, borderInk, style = stroke) }
            }
        }
    }
    return if (width > 0.dp) decorated.border(width, borderInk, style.shape) else decorated
}

@Immutable
internal data class ChamferedCornerShape(val corner: Dp) : Shape {
    init {
        require(corner.value.isFinite() && corner.value >= 0f)
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cut = with(density) { corner.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2f)
        return Outline.Generic(Path().apply {
            moveTo(cut, 0f)
            lineTo(size.width - cut, 0f)
            lineTo(size.width, cut)
            lineTo(size.width, size.height - cut)
            lineTo(size.width - cut, size.height)
            lineTo(cut, size.height)
            lineTo(0f, size.height - cut)
            lineTo(0f, cut)
            close()
        })
    }
}

@Immutable
internal data class ComponentStyles(
    val screen: SurfaceStyle = SurfaceStyle(),
    val header: SurfaceStyle = SurfaceStyle(),
    val sectionHeader: SurfaceStyle = SurfaceStyle(),
    val detailHeader: SurfaceStyle = SurfaceStyle(),
    val search: SurfaceStyle = SurfaceStyle(RoundedCornerShape(Metrics.fieldRadius)),
    val pill: SurfaceStyle = SurfaceStyle(CircleShape),
    val stationRow: SurfaceStyle = SurfaceStyle(RoundedCornerShape(Metrics.smallRadius)),
    val artwork: SurfaceStyle = SurfaceStyle(RoundedCornerShape(Metrics.artworkRadius)),
    val largeArtwork: SurfaceStyle = SurfaceStyle(RoundedCornerShape(Metrics.largeRadius)),
    val directoryRow: SurfaceStyle = SurfaceStyle(),
    val directoryIndex: SurfaceStyle = SurfaceStyle(RoundedCornerShape(Metrics.cardRadius)),
    val genreTile: SurfaceStyle = SurfaceStyle(RoundedCornerShape(Metrics.cardRadius)),
    val iconButton: SurfaceStyle = SurfaceStyle(CircleShape),
    val playbackButton: SurfaceStyle = SurfaceStyle(CircleShape),
    val primaryPlaybackButton: SurfaceStyle = SurfaceStyle(CircleShape),
    val primaryPlaybackSize: Dp = Metrics.largePlay,
    val stopButton: SurfaceStyle = SurfaceStyle(CircleShape),
    val favoriteButton: SurfaceStyle = SurfaceStyle(CircleShape),
    val navigation: SurfaceStyle = SurfaceStyle(),
    val navigationItem: SurfaceStyle = SurfaceStyle(RoundedCornerShape(Metrics.smallRadius)),
    val miniPlayer: SurfaceStyle = SurfaceStyle(RoundedCornerShape(Metrics.cardRadius), Metrics.rule),
    val miniPlaybackButton: SurfaceStyle? = null,
    val nowPlaying: SurfaceStyle = SurfaceStyle(),
    val settingsRow: SurfaceStyle = SurfaceStyle(),
    val themeOption: SurfaceStyle = SurfaceStyle(),
    val statePanel: SurfaceStyle = SurfaceStyle(),
    val stationRowGap: Dp = 0.dp,
    val expandedFavoriteButton: SurfaceStyle? = null,
    val playerStatus: SurfaceStyle? = null,
    val miniPlayerHeaderDivider: Boolean = false,
)

/** Optional decorative content inside the existing, inaccessible artwork tile. Use local resources only. */
@Immutable
internal fun interface FallbackArtwork {
    @Composable fun Content(initials: String, large: Boolean)
}

@Immutable
internal data class ArtworkStyle(
    val swatchBlend: Float = .65f,
    val largeElevation: Dp = Metrics.artworkElevation,
    val fallback: FallbackArtwork? = null,
    val expandedFallback: FallbackArtwork? = null,
    val expandedSize: Dp = Metrics.largeArtwork,
)

@Immutable
internal data class GenreStyle(
    val swatchBlend: Float = .65f,
    val showRing: Boolean = true,
    val useThemeInk: Boolean = false,
)

/** Paths use the same local 24-unit coordinate grid as the standard icons. */
@Immutable
internal data class IconOutline(val path: String, val solid: Boolean = false) {
    val parsedPath by lazy { PathParser().parsePathString(path).toPath() }
}

@Immutable
internal fun interface IconArtwork {
    fun outline(glyph: Glyph): IconOutline?
}

@Immutable
internal data class IconStyle(
    val strokeWidth: Float = 1.65f,
    val pauseStrokeWidth: Float = 3.8f,
    val cap: StrokeCap = StrokeCap.Round,
    val join: StrokeJoin = StrokeJoin.Round,
    val artwork: IconArtwork? = null,
    val headerSignalSize: Dp = 25.dp,
    val primaryPlaybackIconSize: Dp = 31.dp,
)

@Immutable
internal data class ThemeVisuals(
    val typography: ThemeTypography = ThemeTypography(),
    val materialTypography: Typography? = null,
    val materialShapes: Shapes? = null,
    val components: ComponentStyles = ComponentStyles(),
    val dividerWidth: Dp = Metrics.rule,
    val focusWidth: Dp = Metrics.focus,
    val artwork: ArtworkStyle = ArtworkStyle(),
    val genre: GenreStyle = GenreStyle(),
    val icons: IconStyle = IconStyle(),
    val miniWaveform: WaveformStyle = DefaultWaveforms.mini,
    val fullWaveform: WaveformStyle = DefaultWaveforms.full,
    val uppercaseLabels: Boolean = false,
    val uppercaseNavigationLabels: Boolean = false,
)

internal val StandardVisuals = ThemeVisuals()

internal fun ThemeVisuals.displayLabel(label: String): String =
    if (uppercaseLabels) label.uppercase(Locale.ROOT) else label

/** Preserve the original spoken label when the visual typography uses uppercase. */
internal fun Modifier.labelSemantics(label: String, displayed: String, isHeading: Boolean = false): Modifier =
    if (label != displayed) clearAndSetSemantics {
        text = AnnotatedString(label)
        if (isHeading) heading()
    } else if (isHeading) semantics { heading() } else this

@Composable
internal fun ThemeDivider() {
    HorizontalDivider(thickness = UiVisuals.dividerWidth, color = UiColors.divider)
}
