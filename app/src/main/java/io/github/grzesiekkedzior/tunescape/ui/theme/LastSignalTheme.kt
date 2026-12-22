package io.github.grzesiekkedzior.tunescape.ui.theme

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import java.util.Random
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Original industrial visual treatment, resolved from the shared theme registry. */
internal object LastSignalTheme {
    private val sand = Color(0xFFD9C69E)
    private val amber = Color(0xFFE3AC56)
    private val copper = Color(0xFFB78050)
    private val olive = Color(0xFF363B2B)
    private val plate = Color(0xFF292D23)
    private val edge = Color(0xFF77775C)

    val colors = TuneScapeColors(
        isDark = true,
        background = Color(0xFF141612),
        elevated = plate,
        navigation = Color(0xFF1E2119),
        text = sand,
        secondary = Color(0xFFB4B694),
        divider = edge,
        hover = Color(0xFF36392D),
        activeStation = Color(0xFF34382A),
        activeMeta = Color(0xFFC1C1A0),
        activeChip = amber,
        miniSecondary = Color(0xFFC4B994),
        accent = amber,
        action = amber,
        playButton = Color(0xFF6D7053),
        onAccent = Color(0xFFF4E0B8),
        disabled = Color(0xFF96967E),
        disabledOnAccent = Color(0xFFF0E0BD),
        error = Color(0xFFFFA38B),
        selectedControlText = Color(0xFF191B13),
        selectedControlIndicator = Color(0xFF191B13),
        selectedNavigationText = amber,
        selectedStationText = sand,
        selectedStationAction = amber,
        pressedInk = Color(0xFFF9E5BB),
        selectedNavigationBackground = Color(0xFF47382A),
        selectedNavigationBorder = copper,
        selectionBackground = Color(0xFF4A4430),
        brandAccent = sand,
        headerSignal = amber,
    )

    private val stencil = FontFamily(Font(R.font.black_ops_one, loadingStrategy = FontLoadingStrategy.Async))
    private val type = ThemeTypography().let { standard ->
        standard.copy(
            brand = standard.brand.copy(fontFamily = stencil, fontSize = 38.sp,
                fontWeight = FontWeight.Normal, letterSpacing = 0.sp, lineHeight = 44.sp),
            heading = standard.heading.copy(fontFamily = stencil, fontWeight = FontWeight.Normal),
            detail = standard.detail.copy(fontFamily = stencil, fontWeight = FontWeight.Normal),
            chip = standard.chip.copy(fontFamily = stencil, fontSize = 14.sp),
            stationTitle = standard.stationTitle.copy(fontSize = 17.sp, lineHeight = 21.sp,
                fontWeight = FontWeight.Bold),
            meta = standard.meta.copy(fontSize = 13.sp, lineHeight = 17.sp),
            technical = standard.technical.copy(fontSize = 12.sp, lineHeight = 16.sp),
            miniMetadata = standard.miniMetadata.copy(fontSize = 13.sp, lineHeight = 17.sp),
            playerTitle = standard.playerTitle.copy(fontFamily = stencil, fontWeight = FontWeight.Normal),
            navigation = standard.navigation.copy(fontFamily = stencil, fontSize = 12.sp,
                lineHeight = 17.sp, fontWeight = FontWeight.Normal),
            tile = standard.tile.copy(fontFamily = stencil, fontWeight = FontWeight.Normal),
        )
    }

    private val panelTexture = metalTexture(6f, rivets = true)
    private val lightTexture = metalTexture(4f, rasterizeSmallSurfaces = true)
    private val headerTexture = metalTexture(8f, rivets = true, warningMarks = true)
    private val transportTexture = metalTexture(8f, rivets = true, reinforced = true)
    private val framed = SurfaceStyle(ChamferedCornerShape(5.dp), 1.dp, lightTexture)
    private val control = framed.copy(fill = olive, outlineInk = edge, frameInset = 5.dp)
    private val panel = SurfaceStyle(ChamferedCornerShape(7.dp), 1.dp, panelTexture)
    private val meter = WaveformStyle(WaveformDrawing { phase, color ->
        val bars = (size.width / 4.dp.toPx()).toInt().coerceIn(18, 84)
        val pitch = size.width / bars
        repeat(bars) { index ->
            val position = index.toDouble() / (bars - 1)
            val crest = .5 + .5 * sin(2 * PI * (position * 3.5 - phase))
            val pulse = .5 + .5 * sin(2 * PI * (position * 16 - phase * 2))
            val envelope = sin(PI * position)
            val height = size.height * (.13 + .75 * crest * pulse * envelope).toFloat()
            drawRect(color, Offset((index + .2f) * pitch, size.height - height),
                Size(pitch * .55f, height))
        }
    }, useAccent = true)

    val specification = ThemeSpecification(colors, ThemeVisuals(
        typography = type,
        components = ComponentStyles(
            screen = SurfaceStyle(texture = metalTexture(0f)),
            header = SurfaceStyle(ChamferedCornerShape(8.dp), 1.dp, headerTexture, fill = plate),
            sectionHeader = SurfaceStyle(),
            detailHeader = panel.copy(fill = plate),
            search = framed,
            pill = framed.copy(texture = panelTexture),
            stationRow = SurfaceStyle(ChamferedCornerShape(3.dp)),
            // Repeated station frames use the cached native inset stroke to avoid generic
            // per-row border bitmaps. Retain the chamfer, ink and original grain drawings.
            artwork = framed.copy(texture = null, directOutline = true),
            largeArtwork = panel.copy(outlineWidth = 2.dp, outlineInk = copper, frameInset = 4.dp),
            directoryRow = SurfaceStyle(ChamferedCornerShape(4.dp)),
            directoryIndex = framed,
            genreTile = panel,
            iconButton = control.copy(fill = plate),
            playbackButton = control.copy(directOutline = true),
            primaryPlaybackButton = SurfaceStyle(ChamferedCornerShape(9.dp), 2.dp, transportTexture,
                fill = plate, outlineInk = copper, frameInset = 1.dp),
            primaryPlaybackSize = 82.dp,
            stopButton = control,
            favoriteButton = control.copy(fill = Color(0xFF20231B), directOutline = true),
            navigation = SurfaceStyle(texture = lightTexture),
            navigationItem = panel.copy(fill = plate, frameInset = 3.dp),
            miniPlayer = panel.copy(outlineInk = copper),
            miniPlaybackButton = control.copy(fill = plate, outlineInk = copper, outlineWidth = 2.dp,
                texture = transportTexture),
            nowPlaying = SurfaceStyle(),
            settingsRow = SurfaceStyle(),
            themeOption = framed.copy(texture = null),
            statePanel = framed,
        ),
        artwork = ArtworkStyle(largeElevation = 4.dp, expandedSize = 304.dp, expandedFallback = FallbackArtwork { initials, _ ->
            ReceiverArtwork(initials)
        }),
        genre = GenreStyle(swatchBlend = .25f, showRing = false),
        icons = IconStyle(strokeWidth = 1.8f, cap = StrokeCap.Square, join = StrokeJoin.Miter,
            artwork = IndustrialIcons, headerSignalSize = 44.dp, primaryPlaybackIconSize = 39.dp),
        miniWaveform = meter,
        fullWaveform = meter,
        uppercaseLabels = true,
    ))
}

/**
 * Original deterministic metal grain. Paths, gradient, and hardware positions are prepared once
 * per drawing cache invalidation. The bounded paths are replayed without generating noise.
 */
private data class MetalBounds(val width: Float, val height: Float, val density: Float)

private fun metalTexture(
    cornerDp: Float,
    rivets: Boolean = false,
    warningMarks: Boolean = false,
    reinforced: Boolean = false,
    rasterizeSmallSurfaces: Boolean = false,
) : SurfaceTexture {
    // Lazy lists repeatedly create identical small frames. Retain a bounded set of prepared paths
    // per treatment, sharing geometry across rows and releasing oldest sizes after reconfiguration.
    val drawings = LinkedHashMap<MetalBounds, DrawScope.() -> Unit>(12, .75f, true)
    return SurfaceTexture { cache ->
        with(cache) {
            val width = size.width
            val height = size.height
            val densityScale = 1.dp.toPx()
            val key = MetalBounds(width, height, densityScale)
            drawings[key] ?: run {
                val corner = (cornerDp * densityScale).coerceAtMost(minOf(width, height) / 2f)
                val random = Random(1977)
                val grain = Path()
                val scratches = Path()
                val patina = Path()
                val count = (width * height / (densityScale * densityScale * 46f)).toInt().coerceIn(8, 460)
                repeat(count) {
                    val x = random.nextFloat() * width
                    val y = random.nextFloat() * height
                    val speck = (.25f + random.nextFloat() * .65f) * densityScale
                    grain.addRect(androidx.compose.ui.geometry.Rect(x, y, x + speck * 1.7f, y + speck))
                }
                if (cornerDp > 0) repeat(minOf(count / 2, 55)) {
                    val x = random.nextFloat() * width
                    val distance = random.nextFloat() * 3.5f * densityScale
                    val y = if (it % 2 == 0) distance else height - distance
                    scratches.moveTo(x, y)
                    scratches.lineTo(x + (1f + random.nextFloat() * 4f) * densityScale, y + .5f * densityScale)
                    val patinaSize = (.4f + random.nextFloat() * 1.4f) * densityScale
                    val px = if (it % 4 < 2) x else if (it % 4 == 2) distance else width - distance
                    val py = if (it % 4 < 2) y else random.nextFloat() * height
                    patina.addRect(androidx.compose.ui.geometry.Rect(px, py, px + patinaSize * 2f, py + patinaSize))
                }
                val bevel = Path()
                if (cornerDp > 0) {
                    val inset = (if (reinforced) 3f else 1.8f) * densityScale
                    val cut = maxOf(corner, inset * 1.5f)
                    bevel.apply {
                        moveTo(cut, inset)
                        lineTo(width - cut, inset)
                        lineTo(width - inset, cut)
                        lineTo(width - inset, height - cut)
                        lineTo(width - cut, height - inset)
                        lineTo(cut, height - inset)
                        lineTo(inset, height - cut)
                        lineTo(inset, cut)
                        close()
                    }
                }
                val gradient = Brush.verticalGradient(listOf(Color(0x197F8160), Color.Transparent, Color(0x29000000)))
                val rivetInset = minOf(6.dp.toPx(), minOf(width, height) / 4f)
                val positions = if (rivets) listOf(
                    Offset(rivetInset, rivetInset), Offset(width - rivetInset, rivetInset),
                    Offset(rivetInset, height - rivetInset), Offset(width - rivetInset, height - rivetInset),
                ) else emptyList()
                val marks = Path()
                if (warningMarks) repeat(3) { index ->
                    val x = width - (12f + index * 10f) * densityScale
                    marks.apply {
                        moveTo(x, 0f)
                        lineTo(x + 5f * densityScale, 0f)
                        lineTo(x - 3f * densityScale, 8f * densityScale)
                        lineTo(x - 8f * densityScale, 8f * densityScale)
                        close()
                    }
                }
                val scratchStroke = Stroke(.95f * densityScale)
                val edgeStroke = Stroke((if (reinforced) 1.2f else .65f) * densityScale)
                val edgeInk = if (reinforced) Color(0xCCC18E53) else Color(0x536E7156)
                val drawing: DrawScope.() -> Unit = {
                    if (cornerDp > 0) drawRect(gradient)
                    drawPath(grain, Color(0x17D5C393))
                    drawPath(scratches, Color(0x999E6944), style = scratchStroke)
                    drawPath(patina, Color(0x8AB27848))
                    drawPath(bevel, edgeInk, style = edgeStroke)
                    drawPath(marks, Color(0xBBD69C52))
                    for (position in positions) {
                        drawCircle(Color(0xB9171813), 2.5f * densityScale, position)
                        drawCircle(Color(0xFF77745D), 1.55f * densityScale, position)
                        drawLine(Color(0xFF302C21), position - Offset(.65f * densityScale, .65f * densityScale),
                            position + Offset(.65f * densityScale, .65f * densityScale), .7f * densityScale)
                    }
                }
                // Small control frames repeat this same static drawing in many lazy rows.
                // Cache its exact-size transparent image alongside the existing size LRU.
                // The shared LRU retains at most twelve 256 x 256 ARGB images (3 MiB).
                // Large surfaces and nonintegral dimensions keep their vector drawing.
                val prepared: DrawScope.() -> Unit = if (rasterizeSmallSurfaces &&
                    width in 1f..256f && height in 1f..256f &&
                    width.toInt().toFloat() == width && height.toInt().toFloat() == height) {
                    val image = ImageBitmap(width.toInt(), height.toInt())
                    CanvasDrawScope().draw(this, layoutDirection, Canvas(image), size, drawing)
                    val rasterDrawing: DrawScope.() -> Unit = { drawImage(image) }
                    rasterDrawing
                } else drawing
                drawings[key] = prepared
                if (drawings.size > 12) drawings.remove(drawings.keys.first())
                prepared
            }
        }
    }
}

/** Original paths on a shared 24-unit grid. */
private object IndustrialIcons : IconArtwork {
    private val heart = "M12 21 L3 12 L3 7 L6 4 H9 L12 7 L15 4 H18 L21 7 V12 Z"
    private val paths = mapOf(
        Glyph.Play to IconOutline("M6 3 L21 12 L6 21 Z", true),
        Glyph.Pause to IconOutline("M5 3 H10 V21 H5 Z M14 3 H19 V21 H14 Z", true),
        Glyph.Stop to IconOutline("M5 5 H19 V19 H5 Z", true),
        Glyph.Heart to IconOutline(heart),
        Glyph.HeartOn to IconOutline(heart, true),
        Glyph.Discover to IconOutline("M12 14 V23 M12 7 A3 3 0 1 1 12 13 A3 3 0 1 1 12 7 M6 4 Q0 10 6 16 M18 4 Q24 10 18 16 M3 1 Q-5 10 3 19 M21 1 Q29 10 21 19"),
        Glyph.Gear to IconOutline("M9 2 H15 L16 5 L19 5 L22 10 L20 12 L22 14 L19 19 H16 L15 22 H9 L8 19 H5 L2 14 L4 12 L2 10 L5 5 H8 Z M12 8 A4 4 0 1 0 12 16 A4 4 0 1 0 12 8 Z", true),
        Glyph.Search to IconOutline("M4 4 H13 L17 8 V13 L13 17 H7 L3 13 V7 Z M15 15 L22 22"),
        Glyph.ChevronUp to IconOutline("M3 16 L12 7 L21 16"),
        Glyph.Back to IconOutline("M21 12 H4 M4 12 L12 4 M4 12 L12 20"),
        Glyph.Forward to IconOutline("M3 12 H20 M20 12 L12 4 M20 12 L12 20"),
        Glyph.HeaderWave to IconOutline("M1 11 V13 M4 8 V16 M7 5 V19 M10 2 V22 M13 6 V18 M16 9 V15 M19 4 V20 M22 11 V13"),
        Glyph.Wave to IconOutline("M1 12 H4 L7 4 L11 20 L15 5 L18 12 H23"),
        Glyph.Close to IconOutline("M4 4 L20 20 M4 20 L20 4"),
    )
    override fun outline(glyph: Glyph): IconOutline? = paths[glyph]
}

private val receiverLock = Any()
private var receiverBitmap: ImageBitmap? = null

@Composable
private fun ReceiverArtwork(initials: String) {
    val resources = LocalResources.current
    val bitmap by produceState<ImageBitmap?>(null, resources) {
        value = withContext(Dispatchers.IO) {
            synchronized(receiverLock) {
                receiverBitmap ?: BitmapFactory.decodeResource(resources, R.drawable.last_signal_radio,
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
