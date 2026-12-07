package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = UiColors.accent,
    onPrimary = UiColors.onAccent,
    background = UiColors.background,
    onBackground = UiColors.text,
    surface = UiColors.elevated,
    onSurface = UiColors.text,
    onSurfaceVariant = UiColors.secondary,
    outline = UiColors.navigationDivider,
)

@Composable
internal fun TuneScapeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography(bodyMedium = UiType.body, titleMedium = UiType.heading),
        content = content,
    )
}
