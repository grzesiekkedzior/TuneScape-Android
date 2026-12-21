package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.grzesiekkedzior.tunescape.model.ThemeId

@Immutable
internal data class TuneScapeColors(
    val isDark: Boolean,
    val background: Color,
    val elevated: Color,
    val navigation: Color,
    val text: Color,
    val secondary: Color,
    val divider: Color,
    val hover: Color,
    val activeStation: Color,
    val activeMeta: Color,
    val activeChip: Color,
    val miniSecondary: Color,
    val accent: Color,
    val action: Color,
    val playButton: Color,
    val onAccent: Color,
    val disabled: Color,
    val disabledOnAccent: Color,
    val error: Color,
    val selectedControlText: Color = text,
    val selectedControlIndicator: Color = action,
    val selectedNavigationText: Color = action,
    val selectedStationText: Color = text,
    val selectedStationAction: Color = action,
    val pressedInk: Color? = null,
    val selectedNavigationBackground: Color = activeChip,
    val brandAccent: Color = action,
    val headerSignal: Color = secondary,
    val selectedNavigationBorder: Color = divider,
    val selectionBackground: Color = activeChip,
)

// Desktop shellColors and playingRowColor at f830258063643e1d1bcf312e8d6adceb6a3cb560.
private class DesktopColors(
    val background: Long, val sidebar: Long, val surface: Long, val line: Long,
    val text: Long, val muted: Long, val hover: Long, val selected: Long, val accent: Long,
    val record: Long, val playing: Long, val accentText: Long = 0xFFFFFF,
) {
    fun compose() = palette(
        rgb(background), rgb(sidebar), rgb(surface), rgb(line), rgb(text), rgb(muted),
        rgb(hover), rgb(selected), rgb(accent), rgb(record), rgb(playing), rgb(accentText),
    )
}

private fun rgb(hex: Long) = Color(0xFF000000 or hex)

internal object ThemePalettes {
    private val dark = DesktopColors(
        0x121722, 0x171D2B, 0x1E2534, 0x343D50, 0xF1F3FB, 0xB6C0D5,
        0x222A3A, 0x303960, 0x5264DC, 0xFF898E, 0x343E68,
    ).compose()
    private val classic = DesktopColors(
        0xF7F5F0, 0xEEEBE3, 0xFFFEFA, 0xD4CFC3, 0x222B2A, 0x555F5B,
        0xEAE8DF, 0xD7E8DC, 0x347458, 0xA72235, 0xD9EAD3,
    ).compose()
    private val cyberpunk = DesktopColors(
        0x101321, 0x1C1529, 0x242037, 0x4B3A5C, 0xF2ECFF, 0xC9B8DC,
        0x28253D, 0x343252, 0x246981, 0xFF8CAC, 0x323E62,
    ).compose()
    private val nordic = DesktopColors(
        0x2E3440, 0x252B35, 0x3B4252, 0x566174, 0xECEFF4, 0xB4BFCE,
        0x434D60, 0x4B596E, 0x88C0D0, 0xFF898E, 0x344F5A, 0x252B35,
    ).compose()
    private val graphite = DesktopColors(
        0x202020, 0x171717, 0x303030, 0x555555, 0xF0F0F0, 0xB5B5B5,
        0x383838, 0x4A4A4A, 0xB0B0B0, 0xFF797E, 0x404040, 0x171717,
    ).compose()
    private val ivory = DesktopColors(
        0xF2EFE8, 0xE7E2D8, 0xFFFFFF, 0xB6AC9D, 0x38342E, 0x696052,
        0xE8E3D9, 0xDFCFB8, 0x98744C, 0xB32135, 0xECE1CA, 0xFFFFFF,
    ).compose()
    private val obsidian = DesktopColors(
        0x141414, 0x0C0C0C, 0x232323, 0x55483B, 0xF1E9DF, 0xB5A89B,
        0x302A24, 0x493C30, 0xD49A58, 0xFF797E, 0x35352C, 0x141414,
    ).compose()
    private val systemLight = system(0xFFFFFF, 0xFAFAFA, 0x212121, 0x3E62BD, 0xAD2336)
    private val systemDark = system(0x202124, 0x171717, 0xF1F3F4, 0x9BB1EF, 0xFF898E)

    fun resolve(theme: ThemeId, systemIsDark: Boolean): TuneScapeColors = when (theme) {
        ThemeId.System -> if (systemIsDark) systemDark else systemLight
        ThemeId.Dark -> dark
        ThemeId.Classic -> classic
        ThemeId.Cyberpunk -> cyberpunk
        ThemeId.Nordic -> nordic
        ThemeId.Graphite -> graphite
        ThemeId.Ivory -> ivory
        ThemeId.Obsidian -> obsidian
        ThemeId.LastSignal -> LastSignalTheme.colors
        ThemeId.Odyssey -> OdysseyTheme.colors
        ThemeId.Phosphor -> TerminalTheme.phosphor.colors
        ThemeId.Amber -> TerminalTheme.amber.colors
    }

    private fun system(base: Long, window: Long, ink: Long, highlight: Long, record: Long): TuneScapeColors {
        val background = rgb(base)
        val text = rgb(ink)
        val selected = mix(background, rgb(highlight), .23f)
        return palette(background, rgb(window), mix(background, text, .045f), mix(background, text, .25f),
            text, mix(background, text, .74f), mix(background, text, .07f), selected,
            rgb(0x3E62BD), rgb(record), selected, Color.White)
    }
}

private fun palette(
    background: Color, sidebar: Color, surface: Color, line: Color, text: Color, muted: Color,
    hover: Color, selected: Color, accent: Color, record: Color, playing: Color, accentText: Color,
): TuneScapeColors {
    val accentControl = accessible(accent, text, 3f, listOf(background))
    val onAccent = if (contrastRatio(accentText, accentControl) >= 4.5f) accentText else contrastingInk(accentControl)
    return TuneScapeColors(
        isDark = text.luminance() > background.luminance(),
        background = background, elevated = surface, navigation = sidebar,
        text = text, secondary = accessible(muted, text, 4.5f, listOf(background, surface)),
        divider = line, hover = hover, activeStation = playing,
        activeMeta = accessible(muted, text, 4.5f, listOf(playing)), activeChip = selected,
        miniSecondary = accessible(muted, text, 4.5f, listOf(sidebar)), accent = accent,
        action = accessible(accent, text, 4.5f, listOf(background, sidebar, surface, playing, selected)),
        playButton = accentControl, onAccent = onAccent,
        disabled = accessible(mix(background, text, .55f), text, 3f, listOf(background, sidebar, playing)),
        disabledOnAccent = accessible(mix(accentControl, onAccent, .55f), onAccent, 3f, listOf(accentControl)),
        error = accessible(record, text, 4.5f, listOf(background, surface)),
    )
}

// Qt interpolates sRGB channels. Compose's color lerp uses a perceptual color space.
internal fun mix(base: Color, ink: Color, amount: Float): Color = Color(
    base.red + (ink.red - base.red) * amount,
    base.green + (ink.green - base.green) * amount,
    base.blue + (ink.blue - base.blue) * amount,
)

internal fun contrastRatio(first: Color, second: Color): Float {
    val a = first.luminance()
    val b = second.luminance()
    return (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
}

internal fun contrastingInk(background: Color): Color =
    if (contrastRatio(Color.White, background) >= contrastRatio(Color.Black, background)) Color.White else Color.Black

private fun accessible(candidate: Color, ink: Color, minimum: Float, surfaces: List<Color>): Color {
    fun passes(color: Color) = surfaces.all { contrastRatio(color, it) >= minimum }
    if (passes(candidate)) return candidate
    var low = 0f
    var high = 1f
    repeat(10) {
        val midpoint = (low + high) / 2f
        if (passes(mix(candidate, ink, midpoint))) high = midpoint else low = midpoint
    }
    return mix(candidate, ink, high)
}
