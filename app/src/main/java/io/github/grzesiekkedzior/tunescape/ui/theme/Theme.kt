package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.grzesiekkedzior.tunescape.model.ThemeId

private val LocalTuneScapeColors = staticCompositionLocalOf { ThemePalettes.resolve(ThemeId.Dark, false) }
private val LocalTuneScapeVisuals = staticCompositionLocalOf { StandardVisuals }

@Immutable
internal data class SystemBarAppearance(val darkStatusIcons: Boolean, val darkNavigationIcons: Boolean)

@Immutable
internal data class ThemeSpecification(
    val colors: TuneScapeColors,
    val visuals: ThemeVisuals = StandardVisuals,
    val systemBars: SystemBarAppearance = SystemBarAppearance(!colors.isDark, !colors.isDark),
)

internal object ThemeSpecifications {
    private val fixed = ThemeId.entries.associateWith {
        when (it) {
            ThemeId.LastSignal -> LastSignalTheme.specification
            ThemeId.Odyssey -> OdysseyTheme.specification
            ThemeId.Phosphor -> TerminalTheme.phosphor
            ThemeId.Amber -> TerminalTheme.amber
            else -> ThemeSpecification(ThemePalettes.resolve(it, false))
        }
    }
    private val systemDark = ThemeSpecification(ThemePalettes.resolve(ThemeId.System, true))

    fun resolve(theme: ThemeId, systemIsDark: Boolean): ThemeSpecification =
        if (theme == ThemeId.System && systemIsDark) systemDark else fixed.getValue(theme)
}

internal val UiColors: TuneScapeColors
    @Composable @ReadOnlyComposable get() = LocalTuneScapeColors.current

internal val UiVisuals: ThemeVisuals
    @Composable @ReadOnlyComposable get() = LocalTuneScapeVisuals.current

internal val UiType: ThemeTypography
    @Composable @ReadOnlyComposable get() = UiVisuals.typography

@Composable
internal fun TuneScapeTheme(
    colors: TuneScapeColors,
    content: @Composable () -> Unit,
) {
    val specification = remember(colors) { ThemeSpecification(colors) }
    TuneScapeTheme(specification, content)
}

@Composable
internal fun TuneScapeTheme(
    specification: ThemeSpecification = ThemeSpecifications.resolve(ThemeId.Dark, false),
    content: @Composable () -> Unit,
) {
    val colors = specification.colors
    val visuals = specification.visuals
    val scheme = remember(colors) {
        (if (colors.isDark) darkColorScheme() else lightColorScheme()).copy(
            primary = colors.action, onPrimary = contrastingInk(colors.action),
            primaryContainer = colors.activeChip, onPrimaryContainer = colors.selectedControlText,
            secondary = colors.action, onSecondary = contrastingInk(colors.action),
            secondaryContainer = colors.activeChip, onSecondaryContainer = colors.selectedControlText,
            tertiary = colors.action, onTertiary = contrastingInk(colors.action),
            tertiaryContainer = colors.activeChip, onTertiaryContainer = colors.selectedControlText,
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
            errorContainer = colors.activeChip, onErrorContainer = colors.selectedControlText,
        )
    }
    val selection = remember(colors) { TextSelectionColors(colors.action, colors.selectionBackground) }
    val typography = remember(visuals.typography, visuals.materialTypography) {
        visuals.materialTypography ?: Typography(bodyMedium = visuals.typography.body, titleMedium = visuals.typography.heading)
    }
    CompositionLocalProvider(LocalTuneScapeColors provides colors, LocalTuneScapeVisuals provides visuals) {
        MaterialTheme(scheme, shapes = visuals.materialShapes ?: MaterialTheme.shapes, typography = typography) {
            val defaultIndication = LocalIndication.current
            val pressIndication = remember(colors.pressedInk, defaultIndication) {
                colors.pressedInk?.let { ripple(color = it) } ?: defaultIndication
            }
            CompositionLocalProvider(
                LocalTextSelectionColors provides selection,
                LocalContentColor provides colors.text,
                LocalIndication provides pressIndication,
                content = content,
            )
        }
    }
}
