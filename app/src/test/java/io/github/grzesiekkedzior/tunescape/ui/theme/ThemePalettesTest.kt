package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.compose.ui.graphics.Color
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsRepository
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsStorage
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.ui.navigation.Genre
import io.github.grzesiekkedzior.tunescape.ui.settings.label
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class ThemePalettesTest {
    @Test
    fun specificationsReuseApprovedVisualRolesAndOnlySystemChangesWithNightMode() {
        for (choice in ThemeId.entries) {
            for (dark in listOf(false, true)) {
                val specification = ThemeSpecifications.resolve(choice, dark)
                val colors = ThemePalettes.resolve(choice, dark)
                assertSame(colors, specification.colors)
                val expectedVisuals = when (choice) {
                    ThemeId.LastSignal -> LastSignalTheme.specification.visuals
                    ThemeId.Odyssey -> OdysseyTheme.specification.visuals
                    ThemeId.Phosphor, ThemeId.Amber -> TerminalTheme.phosphor.visuals
                    else -> StandardVisuals
                }
                assertSame(expectedVisuals, specification.visuals)
                assertSame(specification, ThemeSpecifications.resolve(choice, dark))
                assertEquals(!colors.isDark, specification.systemBars.darkStatusIcons)
                assertEquals(!colors.isDark, specification.systemBars.darkNavigationIcons)
                val terminal = choice == ThemeId.Phosphor || choice == ThemeId.Amber
                if (expectedVisuals == StandardVisuals) assertEquals(colors.text, colors.selectedControlText)
                assertEquals(if (terminal) colors.background else colors.action, colors.selectedNavigationText)
                assertEquals(colors.accent, specification.visuals.miniWaveform.color(colors))
                assertEquals(if (expectedVisuals != StandardVisuals) colors.accent else colors.action.copy(alpha = .72f),
                    specification.visuals.fullWaveform.color(colors))
            }
            if (choice != ThemeId.System) {
                assertSame(ThemeSpecifications.resolve(choice, false), ThemeSpecifications.resolve(choice, true))
            }
        }
        assertNotSame(ThemeSpecifications.resolve(ThemeId.System, false), ThemeSpecifications.resolve(ThemeId.System, true))
    }

    @Test
    fun inventoryUsesTheOrderedDesktopIdentifiersAndADarkSessionDefault() = runBlocking {
        assertEquals(listOf("system", "dark", "classic", "cyberpunk", "nordic", "graphite", "ivory", "obsidian", "last_signal", "odyssey", "phosphor", "amber"),
            ThemeId.entries.map(ThemeId::id))
        assertEquals(ThemeId.entries.size, ThemeId.entries.map { it.label }.toSet().size)
        val scope = CoroutineScope(SupervisorJob())
        val emptyStore = object : SettingsStorage {
            override fun readThemeValue() = null
            override fun commitTheme(id: String) = true
            override fun readInteractionValue() = null
            override fun commitInteraction(id: String) = true
            override fun readArtworkValue() = null
            override fun commitArtwork(enabled: Boolean) = true
        }
        try {
            withTimeout(5_000) {
                val settings = SettingsRepository(emptyStore, scope)
                assertEquals(ThemeId.Dark, settings.state.first { it.isRestored }.selectedTheme)
                for (theme in ThemeId.entries.reversed()) {
                    settings.selectTheme(theme)
                    assertEquals(theme, settings.state.value.selectedTheme)
                    assertEquals(theme, settings.state.first { it.pendingTheme == null }.confirmed.theme)
                }
                assertEquals(ThemeId.Dark,
                    SettingsRepository(emptyStore, scope).state.first { it.isRestored }.selectedTheme)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun systemFollowsNightModeAndExplicitThemesIgnoreIt() {
        val light = ThemePalettes.resolve(ThemeId.System, false)
        val dark = ThemePalettes.resolve(ThemeId.System, true)
        assertFalse(light.isDark)
        assertTrue(dark.isDark)
        assertEquals(Color.White, light.background)
        assertEquals(Color(0xFF202124), dark.background)
        assertEquals(Color(0xFF3E62BD), dark.accent)
        for (theme in ThemeId.entries - ThemeId.System) {
            assertSame("Explicit $theme", ThemePalettes.resolve(theme, false), ThemePalettes.resolve(theme, true))
        }
    }

    @Test
    fun fixedThemesPreserveDesktopShellAndPlayingRowValues() {
        // Desktop f830258, theme.cpp shellColors and playingRowColor.
        val expected = mapOf(
            ThemeId.Dark to listOf(0x121722, 0x171D2B, 0x1E2534, 0x343D50, 0x5264DC, 0x343E68),
            ThemeId.Classic to listOf(0xF7F5F0, 0xEEEBE3, 0xFFFEFA, 0xD4CFC3, 0x347458, 0xD9EAD3),
            ThemeId.Cyberpunk to listOf(0x101321, 0x1C1529, 0x242037, 0x4B3A5C, 0x246981, 0x323E62),
            ThemeId.Nordic to listOf(0x2E3440, 0x252B35, 0x3B4252, 0x566174, 0x88C0D0, 0x344F5A),
            ThemeId.Graphite to listOf(0x202020, 0x171717, 0x303030, 0x555555, 0xB0B0B0, 0x404040),
            ThemeId.Ivory to listOf(0xF2EFE8, 0xE7E2D8, 0xFFFFFF, 0xB6AC9D, 0x98744C, 0xECE1CA),
            ThemeId.Obsidian to listOf(0x141414, 0x0C0C0C, 0x232323, 0x55483B, 0xD49A58, 0x35352C),
        )
        for ((theme, values) in expected) {
            val palette = ThemePalettes.resolve(theme, false)
            assertEquals(theme.id, values.map { Color(0xFF000000L or it.toLong()) }, listOf(
                palette.background, palette.navigation, palette.elevated, palette.divider, palette.accent,
                palette.activeStation,
            ))
        }
    }

    @Test
    fun visibleColorPairsMeetTheTextAndControlTargets() {
        assertEquals(21f, contrastRatio(Color.White, Color.Black), .01f)
        val appearances = ThemeId.entries.map { it to false } + (ThemeId.System to true)
        for ((theme, dark) in appearances) {
            val p = ThemePalettes.resolve(theme, dark)
            val textPairs = listOf(
                Triple("Primary", p.text, p.background), Triple("Secondary", p.secondary, p.background),
                Triple("Search", p.secondary, p.elevated), Triple("Selected name", p.text, p.activeStation),
                Triple("Selected metadata", p.activeMeta, p.activeStation), Triple("Chip", p.text, p.elevated),
                Triple("Selected chip", p.selectedControlText, p.activeChip), Triple("Mini Player", p.text, p.navigation),
                Triple("Mini metadata", p.miniSecondary, p.navigation), Triple("Inactive navigation", p.miniSecondary, p.navigation),
                Triple("Active navigation", p.selectedNavigationText, p.selectedNavigationBackground),
                Triple("Wordmark", p.brandAccent, p.background),
                Triple("Retry", p.action, p.elevated), Triple("Error", p.error, p.background),
            )
            val swatches = Genre.entries.map { Color(it.color) } + ArtworkSwatches
            for ((role, foreground, background) in textPairs + swatches.map { swatch ->
                val tile = mix(p.elevated, swatch, .65f)
                Triple("Decorative tile", contrastingInk(tile), tile)
            }) assertContrast(theme, role, foreground, background, 4.5f)
            assertContrast(theme, "Selected favorite", p.action, p.activeStation, 3f)
            assertContrast(theme, "Playback circle", p.playButton, p.background, 3f)
            assertContrast(theme, "Playback glyph", p.onAccent, p.playButton, 3f)
            assertContrast(theme, "Disabled glyph", p.disabled, p.background, 3f)
            assertContrast(theme, "Disabled glyph on active station", p.disabled, p.activeStation, 3f)
            assertContrast(theme, "Disabled glyph on playback circle", p.disabledOnAccent, p.playButton, 3f)
            assertContrast(theme, "Selected indicator", p.selectedControlIndicator, p.activeChip, 3f)
        }
    }

    @Test
    fun lastSignalUsesDistinctStaticIndustrialRolesAndAReadableFixedDarkPalette() {
        val theme = ThemeSpecifications.resolve(ThemeId.LastSignal, false)
        assertTrue(theme.colors.isDark)
        assertNotSame(StandardVisuals, theme.visuals)
        assertTrue(theme.visuals.uppercaseLabels)
        assertEquals("TUNESCAPE", theme.visuals.displayLabel("TuneScape"))
        assertTrue(theme.visuals.components.primaryPlaybackButton.shape is ChamferedCornerShape)
        assertNotNull(theme.visuals.components.primaryPlaybackButton.texture)
        assertNotNull(theme.visuals.components.header.texture)
        val components = theme.visuals.components
        for (frame in listOf(components.artwork, components.playbackButton, components.favoriteButton)) {
            assertTrue(frame.shape is ChamferedCornerShape)
            assertTrue(frame.directOutline)
            assertTrue(frame.outlineWidth.value > 0f)
        }
        assertNotNull(components.playbackButton.texture)
        assertNotNull(components.favoriteButton.texture)
        assertNotNull(theme.visuals.artwork.expandedFallback)
        assertNull(theme.visuals.artwork.fallback)
        assertNotNull(theme.visuals.icons.artwork)
        assertEquals(theme.colors.accent, theme.visuals.fullWaveform.color(theme.colors))
        assertContrast(ThemeId.LastSignal, "Selected control", theme.colors.selectedControlText, theme.colors.activeChip, 4.5f)
        assertContrast(ThemeId.LastSignal, "Selected text", theme.colors.text, theme.colors.selectionBackground, 4.5f)
    }

    @Test
    fun odysseyUsesLocalDisplayTypographyAndLightweightConsoleGeometry() {
        val theme = ThemeSpecifications.resolve(ThemeId.Odyssey, false)
        val visuals = theme.visuals
        val components = visuals.components
        assertTrue(theme.colors.isDark)
        assertEquals("TUNESCAPE", visuals.displayLabel("TuneScape"))
        assertNotNull(visuals.typography.brand.fontFamily)
        assertEquals(StandardVisuals.typography.meta, visuals.typography.meta)
        for (frame in listOf(components.header, components.search, components.stationRow,
            components.miniPlayer, components.navigation)) {
            assertTrue(frame.shape is ChamferedCornerShape)
            assertTrue(frame.directOutline)
            assertNull(frame.texture)
        }
        assertEquals(androidx.compose.foundation.shape.CircleShape, components.primaryPlaybackButton.shape)
        assertNotNull(visuals.artwork.expandedFallback)
        assertNull(visuals.artwork.fallback)
        assertNotNull(visuals.icons.artwork)
        assertEquals(theme.colors.accent, visuals.fullWaveform.color(theme.colors))
        assertContrast(ThemeId.Odyssey, "Technical outline", theme.colors.divider, theme.colors.elevated, 3f)
        assertContrast(ThemeId.Odyssey, "Transport glyph", theme.colors.onAccent,
            components.primaryPlaybackButton.fill ?: theme.colors.playButton, 4.5f)
        assertContrast(ThemeId.Odyssey, "Selected text", theme.colors.text, theme.colors.selectionBackground, 4.5f)
    }

    @Test
    fun terminalThemesShareTheirGeometryTypographyAndWaveformsWithReverseVideoPalettes() {
        val green = ThemeSpecifications.resolve(ThemeId.Phosphor, false)
        val amber = ThemeSpecifications.resolve(ThemeId.Amber, false)
        assertSame(green.visuals, amber.visuals)
        assertNotEquals(green.colors.accent, amber.colors.accent)
        val styles = green.visuals
        val components = styles.components
        assertTrue(styles.uppercaseLabels)
        assertNotNull(styles.typography.brand.fontFamily)
        assertEquals(styles.typography.brand.fontFamily, styles.typography.technical.fontFamily)
        assertEquals(styles.typography.brand.fontFamily, styles.typography.stationTitle.fontFamily)
        assertNotNull(components.header.texture)
        assertNotNull(components.detailHeader.texture)
        assertNull(components.screen.texture)
        assertNull(components.miniPlayer.texture)
        assertNull(components.stationRow.texture)
        assertNotNull(styles.icons.artwork)
        assertNotNull(styles.artwork.expandedFallback)
        assertEquals(0f, styles.artwork.swatchBlend, 0f)
        for (frame in listOf(components.header, components.search, components.pill, components.artwork,
            components.miniPlayer, components.primaryPlaybackButton, components.navigationItem)) {
            assertEquals(androidx.compose.ui.graphics.RectangleShape, frame.shape)
            assertTrue(frame.outlineWidth.value > 0f)
        }
        for ((choice, spec) in listOf(ThemeId.Phosphor to green, ThemeId.Amber to amber)) {
            val colors = spec.colors
            assertTrue(colors.isDark)
            assertEquals(colors.accent, colors.activeChip)
            assertEquals(colors.accent, colors.selectedNavigationBackground)
            assertEquals(colors.background, colors.selectedControlText)
            assertEquals(colors.background, colors.selectedNavigationText)
            assertEquals(colors.accent, styles.miniWaveform.color(colors))
            assertEquals(colors.accent, styles.fullWaveform.color(colors))
            assertContrast(choice, "Outline", colors.divider, colors.elevated, 3f)
            assertContrast(choice, "Terminal tile text", colors.text, colors.elevated, 4.5f)
            assertContrast(choice, "Transport glyph", colors.onAccent, colors.background, 4.5f)
            assertContrast(choice, "Selected text", colors.text, colors.selectionBackground, 4.5f)
        }
    }

    private fun assertContrast(theme: ThemeId, role: String, foreground: Color, background: Color, minimum: Float) {
        val ratio = contrastRatio(foreground, background)
        assertTrue("$theme $role has contrast $ratio, expected $minimum", ratio >= minimum)
    }
}
