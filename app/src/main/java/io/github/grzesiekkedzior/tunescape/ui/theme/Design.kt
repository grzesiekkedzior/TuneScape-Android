package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
internal data class TuneScapeColors(
    val background: Color = Color(0xFF15181F),
    val elevated: Color = Color(0xFF242932),
    val accent: Color = Color(0xFF8CB7FF),
    val text: Color = Color(0xFFEEF1F7),
    val activeStation: Color = Color(0xFF202F46),
    val secondary: Color = Color(0xFF929BAA),
    val inactiveNavigation: Color = Color(0xFF9DA6B6),
    val divider: Color = Color(0xFF252A33),
    val navigationDivider: Color = Color(0xFF303541),
    val chip: Color = Color(0xFF272C35),
    val activeChip: Color = Color(0xFF294B7B),
    val chipText: Color = Color(0xFFB9D5FF),
    val miniPlayer: Color = Color(0xFF28374D),
    val miniSecondary: Color = Color(0xFFA7B9D2),
    val onAccent: Color = Color(0xFF14253B),
)

internal val UiColors = TuneScapeColors()

internal object Metrics {
    val margin = 16.dp
    val compact = 6.dp
    val gap = 8.dp
    val gridGap = 10.dp
    val sectionGap = 16.dp
    val contentWidth = 560.dp
    val touch = 48.dp
    val search = 42.dp
    val row = 71.dp
    val countryRow = 57.dp
    val lineRow = 50.dp
    val artwork = 43.dp
    val miniArtwork = 39.dp
    val largeArtwork = 220.dp
    val largePlay = 64.dp
    val tile = 86.dp
    val mini = 57.dp
    val navigation = 66.dp
    val smallRadius = 8.dp
    val artworkRadius = 9.dp
    val fieldRadius = 10.dp
    val cardRadius = 12.dp
    val largeRadius = 25.dp
    val artworkElevation = 12.dp
    val icon = 21.dp
    val rowIcon = 19.dp
    val smallIcon = 16.dp
    val rule = 1.dp
    val focus = 2.dp
    val tileDecoration = Color.White.copy(alpha = .09f)
}

internal object UiType {
    val brand = TextStyle(fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.8).sp)
    val heading = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val detail = TextStyle(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
    val stationTitle = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val meta = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    val technical = TextStyle(fontSize = 11.sp, lineHeight = 15.sp)
    val chip = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    val tile = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val playerTitle = TextStyle(fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
    val initials = TextStyle(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
    val largeInitials = initials.copy(fontSize = 68.sp, lineHeight = 76.sp)
}

internal val ArtworkColors = listOf(
    Color(0xFF506A7F), Color(0xFF79629B), Color(0xFF337B78), Color(0xFF906A46),
    Color(0xFF4A6D97), Color(0xFF646F86), Color(0xFF665382), Color(0xFF3B587E),
)
