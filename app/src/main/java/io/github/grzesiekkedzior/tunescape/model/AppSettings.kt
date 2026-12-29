package io.github.grzesiekkedzior.tunescape.model

internal data class AppSettings(
    val theme: ThemeId = ThemeId.Dark,
    val stationInteraction: StationInteraction = StationInteraction.EntireRow,
    val artworkEnabled: Boolean = true,
)
