package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.ui.components.Glyph
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sin

/** One native terminal design shared by both fixed dark phosphor palettes. */
internal object TerminalTheme {
    private val font = FontFamily(Font(R.font.vt323_regular, loadingStrategy = FontLoadingStrategy.Async))

    private fun terminal(size: Int, line: Int) = TextStyle(
        fontFamily = font, fontWeight = FontWeight.Normal, fontSize = size.sp, lineHeight = line.sp,
    )

    private val type = ThemeTypography(
        brand = terminal(40, 44), heading = terminal(23, 26), detail = terminal(24, 28),
        stationTitle = terminal(20, 22), body = terminal(19, 22), meta = terminal(16, 18),
        technical = terminal(16, 18), chip = terminal(20, 22), tile = terminal(22, 25),
        playerTitle = terminal(32, 35), initials = terminal(25, 28), largeInitials = terminal(68, 76),
        navigation = terminal(18, 20), stationStatus = terminal(17, 19), miniStatus = terminal(17, 19),
        miniMetadata = terminal(17, 19), playerStatus = terminal(19, 22),
        playerMetadata = terminal(20, 23), streamTechnical = terminal(18, 21),
    )

    private val frame = SurfaceStyle(outlineWidth = 1.dp)
    private val control = frame.copy(frameInset = 5.dp)
    private val square = RoundedCornerShape(0.dp)
    private val visual = ThemeVisuals(
        typography = type,
        materialTypography = Typography(bodyLarge = type.body, bodyMedium = type.body,
            bodySmall = type.meta, titleLarge = type.detail, titleMedium = type.heading,
            labelLarge = type.chip, labelMedium = type.technical, labelSmall = type.technical),
        materialShapes = Shapes(extraSmall = square, small = square, medium = square,
            large = square, extraLarge = square),
        components = ComponentStyles(
            header = frame.copy(fill = Color.Transparent, texture = scanlines),
            detailHeader = frame.copy(texture = scanlines),
            search = frame,
            pill = frame,
            stationRow = SurfaceStyle(fill = Color.Transparent),
            artwork = frame,
            largeArtwork = frame.copy(outlineWidth = 2.dp, frameInset = 3.dp),
            directoryIndex = frame,
            genreTile = frame,
            iconButton = control,
            playbackButton = control,
            primaryPlaybackButton = control.copy(fill = Color.Transparent, outlineWidth = 2.dp, frameInset = 1.dp),
            primaryPlaybackSize = 76.dp,
            stopButton = control,
            favoriteButton = control,
            navigation = frame,
            navigationItem = frame,
            miniPlayer = frame,
            miniPlaybackButton = control,
            miniPlayerHeaderDivider = true,
            nowPlaying = frame,
            themeOption = frame,
            statePanel = frame.copy(frameInset = Metrics.gap),
            playerStatus = frame,
        ),
        artwork = ArtworkStyle(swatchBlend = 0f, largeElevation = 0.dp, expandedSize = 264.dp,
            fallback = FallbackArtwork { initials, large ->
                Text(initials, style = if (large) UiType.largeInitials else UiType.initials,
                    color = UiColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            expandedFallback = FallbackArtwork { _, _ -> TerminalReceiver() }),
        genre = GenreStyle(swatchBlend = 0f, showRing = false, useThemeInk = true),
        icons = IconStyle(strokeWidth = 1.65f, cap = StrokeCap.Square, join = StrokeJoin.Miter,
            artwork = TerminalIcons, headerSignalSize = 40.dp, primaryPlaybackIconSize = 34.dp),
        miniWaveform = terminalBars,
        fullWaveform = terminalTrace,
        uppercaseLabels = true,
    )

    val phosphor = ThemeSpecification(palette(
        background = 0x070E09, surface = 0x101C12, navigation = 0x0B160D, text = 0x9CF4AC,
        secondary = 0x80BF8A, outline = 0x568F60, hover = 0x1B3320, activeStation = 0x193B22,
        activeMeta = 0xA7DDB0, accent = 0x67EC85, play = 0x397A47, disabled = 0x63956B,
        selection = 0x31543A, error = 0xC7F9B8,
    ), visual)

    val amber = ThemeSpecification(palette(
        background = 0x100C05, surface = 0x21180A, navigation = 0x191205, text = 0xFFD17F,
        secondary = 0xC49E5F, outline = 0xA77B3C, hover = 0x36250D, activeStation = 0x39270F,
        activeMeta = 0xE5BE80, accent = 0xFFBF55, play = 0x91621F, disabled = 0xB0915F,
        selection = 0x4B3519, error = 0xFFE5B5,
    ), visual)

    private fun palette(
        background: Long, surface: Long, navigation: Long, text: Long, secondary: Long,
        outline: Long, hover: Long, activeStation: Long, activeMeta: Long, accent: Long,
        play: Long, disabled: Long, selection: Long, error: Long,
    ): TuneScapeColors {
        fun rgb(value: Long) = Color(0xFF000000 or value)
        val base = rgb(background)
        val ink = rgb(text)
        val signal = rgb(accent)
        return TuneScapeColors(
            isDark = true, background = base, elevated = rgb(surface), navigation = rgb(navigation),
            text = ink, secondary = rgb(secondary), divider = rgb(outline), hover = rgb(hover),
            activeStation = rgb(activeStation), activeMeta = rgb(activeMeta), activeChip = signal,
            miniSecondary = rgb(secondary), accent = signal, action = signal, playButton = rgb(play),
            onAccent = signal, disabled = rgb(disabled), disabledOnAccent = ink, error = rgb(error),
            selectedControlText = base, selectedControlIndicator = base,
            selectedNavigationText = base, selectedStationText = ink, selectedStationAction = signal,
            pressedInk = ink, selectedNavigationBackground = signal, selectedNavigationBorder = signal,
            selectionBackground = rgb(selection), brandAccent = ink, headerSignal = signal,
        )
    }
}

/** Static stripes restricted to small headers after profiling full-area scanlines. */
private val scanlines = SurfaceTexture { scope ->
    with(scope) {
        val pitch = maxOf(3.dp.toPx(), size.height / 512f)
        val thickness = maxOf(1f, .5.dp.toPx())
        val stripes = Path()
        var y = pitch / 2f
        while (y < size.height) {
            stripes.addRect(Rect(0f, y, size.width, minOf(size.height, y + thickness)))
            y += pitch
        }
        val drawing: DrawScope.() -> Unit = { drawPath(stripes, Color(0x48000000)) }
        drawing
    }
}

private val terminalBars = WaveformStyle(WaveformDrawing { phase, color ->
    val count = (size.width / 4.dp.toPx()).toInt().coerceIn(18, 88)
    val pitch = size.width / count
    repeat(count) { index ->
        val position = index.toDouble() / (count - 1)
        val envelope = .3 + .7 * abs(sin(PI * (position * 4 - phase)))
        val pulse = abs(sin(2 * PI * (position * 17 + phase * 2)))
        val height = size.height * (.12 + .8 * envelope * pulse).toFloat()
        val pixel = maxOf(1f, 1.5.dp.toPx())
        val stepped = (round(height / pixel) * pixel).coerceIn(minOf(pixel, size.height), size.height)
        drawRect(color, Offset((index + .2f) * pitch, size.height - stepped), Size(pitch * .55f, stepped))
    }
}, useAccent = true)

/** A decorative stepped trace, driven only by the existing normalized animation phase. */
private val terminalTrace = WaveformStyle(WaveformDrawing { phase, color ->
    val count = (size.width / 3.dp.toPx()).toInt().coerceIn(24, 112)
    val pitch = size.width / count
    val pixel = maxOf(1f, 2.dp.toPx())
    val stroke = 1.45.dp.toPx()
    var previous = size.height / 2f
    repeat(count) { index ->
        val position = index.toDouble() / (count - 1)
        val oscillation = sin(2 * PI * (position * 8 - phase))
        val envelope = .45 + .55 * sin(2 * PI * (position * 2.5 + phase * .5)).let(::abs)
        val y = round((size.height * (.5 + .43 * envelope * oscillation).toFloat()) / pixel) * pixel
        val x = index * pitch
        if (index > 0) drawLine(color, Offset(x, previous), Offset(x, y), stroke, StrokeCap.Square)
        drawLine(color, Offset(x, y), Offset(x + pitch, y), stroke, StrokeCap.Square)
        previous = y
    }
}, useAccent = true)

/** Original terminal glyphs on the shared 24-unit icon grid. */
private object TerminalIcons : IconArtwork {
    private val heart = "M12 21 L3 12 V7 L6 4 H9 L12 7 L15 4 H18 L21 7 V12 Z"
    private val paths = mapOf(
        Glyph.Search to IconOutline("M4 4 H13 L17 8 V13 L13 17 H7 L3 13 V7 Z M15 15 L22 22"),
        Glyph.Play to IconOutline("M6 3.5 L21 12 L6 20.5 Z", true),
        Glyph.Pause to IconOutline("M5 4 H10 V20 H5 Z M14 4 H19 V20 H14 Z", true),
        Glyph.Stop to IconOutline("M5.5 5.5 H18.5 V18.5 H5.5 Z", true),
        Glyph.Heart to IconOutline(heart),
        Glyph.HeartOn to IconOutline(heart, true),
        Glyph.Discover to IconOutline("M12 14 V22 M8 22 H16 M12 7 A3 3 0 1 1 12 13 A3 3 0 1 1 12 7 M6 4 Q0 10 6 16 M18 4 Q24 10 18 16 M3 1 Q-4 10 3 19 M21 1 Q28 10 21 19"),
        Glyph.Gear to IconOutline("M9 2 H15 L16 5 H19 L22 10 L20 12 L22 14 L19 19 H16 L15 22 H9 L8 19 H5 L2 14 L4 12 L2 10 L5 5 H8 Z M12 8 A4 4 0 1 0 12 16 A4 4 0 1 0 12 8"),
        Glyph.ChevronUp to IconOutline("M3 16 L12 7 L21 16"),
        Glyph.Back to IconOutline("M21 12 H4 M4 12 L12 4 M4 12 L12 20"),
        Glyph.Forward to IconOutline("M3 12 H20 M20 12 L12 4 M20 12 L12 20"),
        Glyph.HeaderWave to IconOutline("M1 10 V14 M4 7 V17 M7 5 V19 M10 1 V23 M13 6 V18 M16 9 V15 M19 4 V20 M22 11 V13"),
        Glyph.Wave to IconOutline("M1 12 H4 V6 H8 V18 H12 V3 H16 V12 H23"),
        Glyph.Close to IconOutline("M4 4 L20 20 M4 20 L20 4"),
        Glyph.Music to IconOutline("M8 17 V5 L21 2 V15 M8 17 Q8 21 3 21 V16 H8 M21 15 Q21 19 16 19 V14 H21"),
        Glyph.Tag to IconOutline("M2 3 H11 L22 13 L13 22 L2 11 Z M7 7 H9 V9 H7 Z"),
    )
    override fun outline(glyph: Glyph): IconOutline? = paths[glyph]
}

/** Original receiver drafting on a 300 x 240 grid, prepared once and tinted from theme ink. */
private object ReceiverDrawing {
    val outline = PathParser().parsePathString(
        "M25 92 L39 75 H253 L280 92 V197 L266 210 H39 L20 194 V98 Z " +
            "M28 94 L40 80 H251 L266 94 V195 L256 202 H39 L28 191 Z " +
            "M253 75 L266 94 M266 195 L280 197 M42 210 V219 H66 V210 M229 210 V219 H253 V210 " +
            "M57 75 V69 H75 V75 M65 69 L268 24 M268 24 A3 3 0 1 1 268 30 A3 3 0 1 1 268 24 " +
            "M38 96 H132 V190 H38 Z M44 102 H126 V184 H44 Z " +
            "M141 96 H252 V144 H141 Z M146 101 H247 V139 H146 Z M151 122 H242 M195 105 V135 " +
            "M161 164 A12 12 0 1 0 161 188 A12 12 0 1 0 161 164 M161 169 V177 " +
            "M198 163 A13 13 0 1 0 198 189 A13 13 0 1 0 198 163 M198 168 V177 " +
            "M237 155 A20 20 0 1 0 237 195 A20 20 0 1 0 237 155 M237 160 V175",
    ).toPath()
    val details = Path().apply {
        for (x in 48..124 step 7) {
            moveTo(x.toFloat(), 104f)
            lineTo(x.toFloat(), 182f)
        }
        for (y in 108..180 step 7) {
            moveTo(46f, y.toFloat())
            lineTo(124f, y.toFloat())
        }
        for (x in 154..240 step 8) {
            val height = if ((x - 154) % 16 == 0) 10f else 5f
            moveTo(x.toFloat(), 122f - height)
            lineTo(x.toFloat(), 122f + height)
        }
        for (y in 103..186 step 8) {
            moveTo(271f, y.toFloat())
            lineTo(276f, y.toFloat() + 2f)
        }
        moveTo(146f, 151f)
        lineTo(249f, 151f)
    }
}

@Composable
private fun TerminalReceiver() {
    val ink = UiColors.text
    val detail = UiColors.secondary
    Canvas(Modifier.fillMaxSize()) {
        val factor = minOf(size.width / 300f, size.height / 240f)
        translate((size.width - 300f * factor) / 2f, (size.height - 240f * factor) / 2f) {
            scale(factor, factor, Offset.Zero) {
                drawPath(ReceiverDrawing.outline, ink, style = Stroke(1.7f, cap = StrokeCap.Square))
                drawPath(ReceiverDrawing.details, detail, style = Stroke(1f, cap = StrokeCap.Square))
            }
        }
    }
}
