package io.github.grzesiekkedzior.tunescape.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.ui.components.Artwork
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppContent
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.Detail
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerStatus
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerUi
import io.github.grzesiekkedzior.tunescape.ui.navigation.TuneScapeAppShell
import io.github.grzesiekkedzior.tunescape.ui.theme.TuneScapeTheme

internal object UiFixture {
    val countries = listOf(
        Country("PL", "Poland"), Country("DE", "Germany"), Country("GB", "United Kingdom"),
        Country("US", "USA"), Country("CH", "Switzerland"), Country("FR", "France"),
    )

    val stations = listOf(
        station("paradise", "Radio Paradise", listOf("Rock", "Alternative"), "MP3", "US"),
        station("soma", "SomaFM Groove Salad", listOf("Ambient", "Electronic"), "MP3", "US"),
        station("bbc6", "BBC Radio 6 Music", listOf("Alternative", "Rock"), "AAC", "GB"),
        station("jazz24", "Jazz24", listOf("Jazz", "Blues"), "MP3", "US"),
        station("swisspop", "Radio Swiss Pop", listOf("Pop", "Rock"), "MP3", "CH"),
        station("swissjazz", "Radio Swiss Jazz", listOf("Jazz", "Blues"), "AAC", "CH"),
        station("smooth", "Smooth Jazz Radio", listOf("Smooth Jazz", "Jazz"), "MP3", "US"),
        station("blues", "Blues Radio", listOf("Blues", "Jazz"), "MP3", "US"),
    )

    val tags = listOf("Alternative", "Ambient", "Blues", "Chillout", "Classical", "Electronic",
        "Hip-Hop", "Indie", "Jazz", "Metal", "Pop", "Rock", "Smooth Jazz")
    val paradise get() = stations.first()
    val content get() = AppContent(stations, countries, tags, listOf(stations[3]),
        PlayerUi(paradise, PlayerStatus.Playing),
        stations.map { it.id }.zip(listOf("RP", "S", "6", "J24", "SP", "SJ", "SJR", "BR")
            .mapIndexed { index, label -> Artwork(label, index) }).toMap())

    private fun station(id: String, name: String, tags: List<String>, codec: String, code: String) =
        RadioStation(id, name, "https://fixture.invalid/$id", countries.first { it.code == code },
            tags = tags, codec = codec, bitrate = 128)
}

internal class PlayerPreviews : PreviewParameterProvider<PlayerUi> {
    override val values = sequenceOf(
        PlayerUi(UiFixture.paradise, PlayerStatus.Playing),
        PlayerUi(UiFixture.paradise, PlayerStatus.Connecting),
        PlayerUi(UiFixture.paradise, PlayerStatus.Buffering),
        PlayerUi(UiFixture.paradise, PlayerStatus.Paused),
        PlayerUi(UiFixture.paradise, PlayerStatus.Disconnected),
        PlayerUi(UiFixture.paradise.copy(name = "The International Alternative Radio Paradise Broadcast"),
            PlayerStatus.Playing, "Live acoustic performance"),
    )
}

@Preview(widthDp = 365, heightDp = 730)
@Composable
private fun MiniPlayerVariants(@PreviewParameter(PlayerPreviews::class) player: PlayerUi) {
    TuneScapeTheme {
        TuneScapeAppShell(remember { AppViewModel() }, UiFixture.content.copy(player = player),
            onStationPlayback = {}, onFavorite = {}, onPlayerToggle = {}, onPlayerStop = {})
    }
}

@Preview(widthDp = 365, heightDp = 730)
@Composable
private fun NowPlayingPreview() {
    val navigation = remember { AppViewModel().apply { open(Detail.NowPlaying) } }
    TuneScapeTheme { TuneScapeAppShell(navigation, UiFixture.content, onFavorite = {}, onPlayerToggle = {}, onPlayerStop = {}) }
}
