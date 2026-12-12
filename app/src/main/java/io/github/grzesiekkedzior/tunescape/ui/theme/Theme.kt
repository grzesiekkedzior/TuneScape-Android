package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.grzesiekkedzior.tunescape.model.ThemeId

private val LocalTuneScapeColors = staticCompositionLocalOf { ThemePalettes.resolve(ThemeId.Dark, false) }
private val TuneScapeTypography = Typography(bodyMedium = UiType.body, titleMedium = UiType.heading)

internal val UiColors: TuneScapeColors
    @Composable @ReadOnlyComposable get() = LocalTuneScapeColors.current

@Composable
internal fun TuneScapeTheme(
    colors: TuneScapeColors = ThemePalettes.resolve(ThemeId.Dark, false),
    content: @Composable () -> Unit,
) {
    val scheme = remember(colors) {
        (if (colors.isDark) darkColorScheme() else lightColorScheme()).copy(
            primary = colors.action, onPrimary = contrastingInk(colors.action),
            primaryContainer = colors.activeChip, onPrimaryContainer = colors.text,
            secondary = colors.action, onSecondary = contrastingInk(colors.action),
            secondaryContainer = colors.activeChip, onSecondaryContainer = colors.text,
            tertiary = colors.action, onTertiary = contrastingInk(colors.action),
            tertiaryContainer = colors.activeChip, onTertiaryContainer = colors.text,
            background = colors.background, onBackground = colors.text,
            surface = colors.elevated, onSurface = colors.text,
            surfaceVariant = colors.elevated, onSurfaceVariant = colors.secondary,
            surfaceTint = colors.elevated, outline = colors.divider, outlineVariant = colors.divider,
            inverseSurface = colors.elevated, inverseOnSurface = colors.text, inversePrimary = colors.action,
            surfaceBright = colors.elevated, surfaceDim = colors.background,
            surfaceContainerLowest = colors.background, surfaceContainerLow = colors.navigation,
            surfaceContainer = colors.elevated, surfaceContainerHigh = colors.elevated,
            surfaceContainerHighest = colors.hover,
            error = colors.error, onError = contrastingInk(colors.error),
            errorContainer = colors.activeChip, onErrorContainer = colors.text,
        )
    }
    val selection = remember(colors) { TextSelectionColors(colors.action, colors.activeChip) }
    CompositionLocalProvider(LocalTuneScapeColors provides colors) {
        MaterialTheme(scheme, typography = TuneScapeTypography) {
            CompositionLocalProvider(
                LocalTextSelectionColors provides selection,
                LocalContentColor provides colors.text,
                content = content,
            )
        }
    }
}
