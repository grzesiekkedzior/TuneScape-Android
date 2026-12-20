package io.github.grzesiekkedzior.tunescape.ui.theme

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.ui.components.Glyph
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Original space communications console, with static geometric surfaces and local typography. */
internal object OdysseyTheme {
    private val cyan = Color(0xFF8CE5FF)
    private val ice = Color(0xFFE6F0FC)
    private val panel = Color(0xFF151C28)
    private val edge = Color(0xFF597A8D)
    private val ink = Color(0xFF091820)

    val colors = TuneScapeColors(
        isDark = true,
        background = Color(0xFF090C12),
        elevated = panel,
        navigation = Color(0xFF101823),
        text = ice,
        secondary = Color(0xFFA1B4C9),
        divider = edge,
        hover = Color(0xFF1B2935),
        activeStation = Color(0xFF1C3444),
        activeMeta = Color(0xFFB5CCDB),
        activeChip = cyan,
        miniSecondary = Color(0xFFB8CCDD),
        accent = cyan,
        action = cyan,
        playButton = Color(0xFF366577),
        onAccent = Color(0xFFA0EEFF),
        disabled = Color(0xFF8497AA),
        disabledOnAccent = ice,
        error = Color(0xFFFF9FA6),
        selectedControlText = ink,
        selectedControlIndicator = ink,
        selectedNavigationText = cyan,
        selectedStationText = ice,
        selectedStationAction = cyan,
        pressedInk = ice,
        selectedNavigationBackground = Color(0xFF1C3B4D),
        selectedNavigationBorder = cyan,
        selectionBackground = Color(0xFF27465A),
        brandAccent = ice,
        headerSignal = cyan,
    )

    // Keep the original font files intact. Android supplies missing international glyphs.
    private val display = FontFamily(
        Font(R.font.orbitron_medium, FontWeight.Medium, loadingStrategy = FontLoadingStrategy.Async),
        Font(R.font.orbitron_bold, FontWeight.Bold, loadingStrategy = FontLoadingStrategy.Async),
    )
    private val type = ThemeTypography().let { standard ->
        standard.copy(
            brand = standard.brand.copy(fontFamily = display, fontSize = 31.sp, lineHeight = 38.sp,
                fontWeight = FontWeight.Bold, letterSpacing = .4.sp),
            heading = standard.heading.copy(fontFamily = display, fontWeight = FontWeight.Bold),
            detail = standard.detail.copy(fontFamily = display, fontSize = 19.sp, fontWeight = FontWeight.Bold),
            chip = standard.chip.copy(fontFamily = display, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            stationTitle = standard.stationTitle.copy(fontFamily = display, fontSize = 14.sp,
                fontWeight = FontWeight.Bold, lineHeight = 20.sp),
            tile = standard.tile.copy(fontFamily = display, fontWeight = FontWeight.Bold),
            playerTitle = standard.playerTitle.copy(fontFamily = display, fontSize = 24.sp),
            navigation = standard.navigation.copy(fontFamily = display, fontSize = 11.sp,
                lineHeight = 16.sp, fontWeight = FontWeight.Medium),
            stationStatus = standard.stationStatus.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            miniStatus = standard.miniStatus.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            // Explicit span family overrides the surrounding display-font status in the Mini Player.
            miniMetadata = standard.miniMetadata.copy(fontFamily = FontFamily.SansSerif),
            playerStatus = standard.playerStatus.copy(fontFamily = display, fontWeight = FontWeight.Bold),
        )
    }

    private val frame = SurfaceStyle(ChamferedCornerShape(5.dp), 1.dp, directOutline = true)
    private val brightFrame = frame.copy(outlineInk = cyan)
    private val control = SurfaceStyle(CircleShape, 1.dp, outlineInk = cyan, frameInset = 6.dp)
    private val meter = WaveformStyle(WaveformDrawing { phase, color ->
        val bars = (size.width / 4.dp.toPx()).toInt().coerceIn(18, 88)
        val pitch = size.width / bars
        repeat(bars) { index ->
            val position = index.toDouble() / (bars - 1)
            val envelope = .25 + .75 * sin(PI * position)
            val carrier = .5 + .5 * sin(2 * PI * (position * 7 - phase))
            val detail = .55 + .45 * sin(2 * PI * (position * 19 + phase * 2))
            val height = size.height * (.10 + .83 * envelope * carrier * detail).toFloat()
            drawRect(color, Offset((index + .27f) * pitch, (size.height - height) / 2f),
                Size(pitch * .46f, height))
        }
    }, useAccent = true)

    val specification = ThemeSpecification(colors, ThemeVisuals(
        typography = type,
        components = ComponentStyles(
            header = brightFrame.copy(shape = ChamferedCornerShape(9.dp), fill = panel),
            detailHeader = frame.copy(fill = panel),
            search = brightFrame,
            pill = frame,
            stationRow = frame.copy(fill = panel),
            stationRowGap = 4.dp,
            artwork = brightFrame,
            largeArtwork = brightFrame.copy(shape = ChamferedCornerShape(8.dp),
                outlineWidth = 2.dp, frameInset = 3.dp),
            directoryRow = frame,
            directoryIndex = frame,
            genreTile = frame,
            playbackButton = control,
            primaryPlaybackButton = control.copy(fill = panel, outlineWidth = 2.dp, frameInset = 1.dp),
            primaryPlaybackSize = 76.dp,
            stopButton = control.copy(outlineInk = ice),
            expandedFavoriteButton = control.copy(outlineInk = ice),
            navigation = brightFrame.copy(shape = ChamferedCornerShape(7.dp)),
            navigationItem = SurfaceStyle(ChamferedCornerShape(5.dp), frameInset = 3.dp, directOutline = true),
            miniPlayer = brightFrame.copy(shape = ChamferedCornerShape(8.dp)),
            miniPlaybackButton = control,
            themeOption = frame,
            statePanel = frame.copy(frameInset = Metrics.gap),
            playerStatus = brightFrame,
        ),
        artwork = ArtworkStyle(largeElevation = 0.dp, expandedSize = 264.dp,
            expandedFallback = FallbackArtwork { initials, _ -> OdysseyReceiverArtwork(initials) }),
        genre = GenreStyle(swatchBlend = .25f, showRing = false),
        icons = IconStyle(strokeWidth = 1.65f, cap = StrokeCap.Square, join = StrokeJoin.Miter,
            artwork = OdysseyIcons, headerSignalSize = 36.dp, primaryPlaybackIconSize = 34.dp),
        miniWaveform = meter,
        fullWaveform = meter,
        uppercaseLabels = true,
        uppercaseNavigationLabels = true,
    ))
}

/** Original editable paths, all on the existing local 24-unit icon grid. */
private object OdysseyIcons : IconArtwork {
    private val heart = "M12 21 L4 13 Q1 10 3 6 Q7 1 12 7 Q17 1 21 6 Q23 10 20 13 Z"
    private val paths = mapOf(
        Glyph.Search to IconOutline("M16 10 A6 6 0 1 1 4 10 A6 6 0 0 1 16 10 M14.5 14.5 L21 21"),
        Glyph.Play to IconOutline("M7 3.5 L21 12 L7 20.5 Z", true),
        Glyph.Pause to IconOutline("M5 4 H10 V20 H5 Z M14 4 H19 V20 H14 Z", true),
        Glyph.Stop to IconOutline("M5.5 5.5 H18.5 V18.5 H5.5 Z", true),
        Glyph.Heart to IconOutline(heart),
        Glyph.HeartOn to IconOutline(heart, true),
        Glyph.Discover to IconOutline("M12 13 V22 M8 22 H16 M12 7 A3 3 0 1 1 12 13 A3 3 0 1 1 12 7 M6 4 Q0 10 6 16 M18 4 Q24 10 18 16 M3 1 Q-4 10 3 19 M21 1 Q28 10 21 19"),
        Glyph.Gear to IconOutline("M9 2 H15 L16 5 L19 5 L22 10 L20 12 L22 14 L19 19 H16 L15 22 H9 L8 19 H5 L2 14 L4 12 L2 10 L5 5 H8 Z M12 8 A4 4 0 1 0 12 16 A4 4 0 1 0 12 8"),
        Glyph.ChevronUp to IconOutline("M3 16 L12 7 L21 16"),
        Glyph.Back to IconOutline("M20 12 H4 M4 12 L11 5 M4 12 L11 19"),
        Glyph.Forward to IconOutline("M4 12 H20 M20 12 L13 5 M20 12 L13 19"),
        Glyph.HeaderWave to IconOutline("M1 10 V14 M4.5 7 V17 M8 3 V21 M11.5 1 V23 M15 5 V19 M18.5 8 V16 M22 11 V13"),
        Glyph.Wave to IconOutline("M2 9 V15 M7 5 V19 M12 2 V22 M17 6 V18 M22 10 V14"),
        Glyph.Close to IconOutline("M5 5 L19 19 M5 19 L19 5"),
    )
    override fun outline(glyph: Glyph): IconOutline? = paths[glyph]
}

private val receiverLock = Any()
private var receiverBitmap: ImageBitmap? = null

@Composable
private fun OdysseyReceiverArtwork(initials: String) {
    val resources = LocalResources.current
    val bitmap by produceState<ImageBitmap?>(null, resources) {
        value = withContext(Dispatchers.IO) {
            synchronized(receiverLock) {
                // One 512 x 512 local resource, at most 1 MiB decoded, independent of station rows.
                receiverBitmap ?: BitmapFactory.decodeResource(resources, R.drawable.odyssey_receiver,
                    BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap()?.also { receiverBitmap = it }
            }
        }
    }
    val illustration = bitmap
    if (illustration != null) {
        Image(illustration, contentDescription = null, modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit)
    } else {
        Text(initials, style = UiType.largeInitials, color = Color.White)
    }
}
