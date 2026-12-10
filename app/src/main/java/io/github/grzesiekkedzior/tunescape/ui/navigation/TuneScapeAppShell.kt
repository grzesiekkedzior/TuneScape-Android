package io.github.grzesiekkedzior.tunescape.ui.navigation

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.ui.components.Glyph
import io.github.grzesiekkedzior.tunescape.ui.components.StationListItem
import io.github.grzesiekkedzior.tunescape.ui.components.UiIcon
import io.github.grzesiekkedzior.tunescape.ui.components.stationLogo
import io.github.grzesiekkedzior.tunescape.ui.discover.DiscoverScreen
import io.github.grzesiekkedzior.tunescape.ui.discover.BrowseSnapshot
import io.github.grzesiekkedzior.tunescape.ui.discover.PageIntent
import io.github.grzesiekkedzior.tunescape.ui.discover.PopularUiState
import io.github.grzesiekkedzior.tunescape.ui.discover.SearchQuery
import io.github.grzesiekkedzior.tunescape.ui.discover.SearchUiState
import io.github.grzesiekkedzior.tunescape.ui.discover.StationListTarget
import io.github.grzesiekkedzior.tunescape.ui.favorites.FavoritesScreen
import io.github.grzesiekkedzior.tunescape.ui.nowplaying.MiniPlayer
import io.github.grzesiekkedzior.tunescape.ui.nowplaying.NowPlaying
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackPresentation
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import io.github.grzesiekkedzior.tunescape.ui.settings.SettingsScreen
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType

@Composable
internal fun TuneScapeAppShell(
    navigation: AppViewModel,
    content: AppContent = AppContent(),
    onStationPlayback: ((RadioStation) -> Unit)? = null,
    onFavorite: ((RadioStation) -> Unit)? = null,
    onPlayerToggle: (() -> Unit)? = null,
    onPlayerStop: (() -> Unit)? = null,
    popular: PopularUiState? = null,
    onPopularRetry: () -> Unit = {},
    stationArtwork: StationArtworkStore? = null,
    search: SearchUiState? = null,
    onSearchSubmit: () -> Unit = {},
    onSearchRetry: (SearchQuery) -> Unit = {},
    browse: BrowseSnapshot? = null,
    onBrowseRetry: (BrowseSnapshot) -> Unit = {},
    onStationPage: (StationListTarget, PageIntent) -> Unit = { _, _ -> },
    playback: PlaybackPresentation? = null,
) {
    val state by navigation.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    BackHandler(enabled = state.canGoBack, onBack = navigation::back)
    val player = content.player
    val inPlayer = state.detail == Detail.NowPlaying && player != null
    val inDiscovery = state.primary == Primary.Discover || Detail.NowPlaying in state.details
    val discoverPosition = rememberSaveableStateHolder()
    val openTag: (String) -> Unit = { navigation.open(Detail.TagStations(it)) }
    Column(
        Modifier.fillMaxSize().background(UiColors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopBar(Modifier.widthIn(max = Metrics.contentWidth))
        Box(Modifier.weight(1f).widthIn(max = Metrics.contentWidth).fillMaxWidth()) {
            val row: @Composable (RadioStation, Bitmap?) -> Unit = { station, logo ->
                val selected = (playback?.station?.id ?: player?.station?.id) == station.id
                val status = playback?.status?.takeIf { selected }
                val playing = selected && (status ?: player?.status) == PlayerStatus.Playing
                StationListItem(
                    station, selected, playing,
                    content.favorites.any { it.id == station.id }, content.artwork[station.id],
                    onFavorite?.let { { it(station) } }, onStationPlayback?.let { { it(station) } },
                    logo,
                    playbackStatus = status,
                    control = if (playback != null) playback.rowControl(station.id)
                    else if (playing) StationControl.Pause else StationControl.Play,
                )
            }
            when {
                inPlayer -> NowPlaying(
                    player, content.artwork[player.station.id],
                    content.favorites.any { it.id == player.station.id },
                    navigation::back, openTag, onFavorite?.let { { it(player.station) } }, onPlayerToggle, onPlayerStop,
                )
                inDiscovery -> discoverPosition.SaveableStateProvider("discover") {
                    DiscoverScreen(
                        state, navigation, content, { row(it, null) }, popular, onPopularRetry,
                        catalogRow = { station, visible ->
                            row(station, stationLogo(stationArtwork, station.faviconUrl, visible))
                        },
                        search = search, onSearchSubmit = onSearchSubmit, onSearchRetry = onSearchRetry,
                        browse = browse, onBrowseRetry = onBrowseRetry, onStationPage = onStationPage,
                    )
                }
                state.primary == Primary.Favorites -> FavoritesScreen(content.favorites) { row(it, null) }
                else -> SettingsScreen()
            }
        }
        val liveStation = playback?.station
        val liveStatus = playback?.status
        if (playback != null && liveStation != null && liveStatus != null) {
            Box(Modifier.widthIn(max = Metrics.contentWidth)) {
                val control = playback.control?.takeUnless {
                    it == StationControl.Cancel || it == StationControl.Play && !playback.canRetryFromPlayer
                }
                val statusText = when {
                    playback.commandFailed -> stringResource(R.string.player_command_failed)
                    playback.failure != null -> stringResource(playback.failure.playbackMessage)
                    else -> listOfNotNull(stringResource(liveStatus.title), playback.liveTitle).joinToString(" · ")
                }
                MiniPlayer(liveStation, statusText, null, null, control, onPlayerToggle,
                    onPlayerStop.takeIf { playback.canStop },
                    stationLogo(stationArtwork, playback.faviconUrl, visible = true))
            }
        } else if (player != null && !inPlayer) {
            Box(Modifier.widthIn(max = Metrics.contentWidth)) {
                val status = stringResource(player.status.title)
                MiniPlayer(
                    PlaybackStation(player.station.id, player.station.name),
                    listOfNotNull(status, player.liveTitle?.takeIf(String::isNotBlank)).joinToString(" · "),
                    content.artwork[player.station.id],
                    { focus.clearFocus(); navigation.open(Detail.NowPlaying) },
                    if (player.status == PlayerStatus.Playing) StationControl.Pause else StationControl.Play,
                    onPlayerToggle.takeUnless { player.status == PlayerStatus.Disconnected },
                    onPlayerStop.takeUnless { player.status == PlayerStatus.Disconnected },
                )
            }
        }
        val selected = if (inDiscovery && !inPlayer) Primary.Discover else state.primary
        BottomNavigation(selected, Modifier.widthIn(max = Metrics.contentWidth)) {
            focus.clearFocus()
            navigation.primary(it)
        }
    }
}

private val Kind.playbackMessage: Int get() = when (this) {
    Kind.InvalidUrl, Kind.UnsupportedScheme, Kind.ProhibitedDestination, Kind.RedirectPolicy ->
        R.string.playback_address_rejected
    Kind.TlsTrust, Kind.TlsHostname -> R.string.playback_secure_connection_failed
    Kind.UnsupportedMedia, Kind.DecoderFailure -> R.string.playback_format_unavailable
    Kind.PreparationTimeout, Kind.ReadInactivity -> R.string.playback_stream_timeout
    Kind.RetryExhausted, Kind.StreamEnded -> R.string.playback_stream_interrupted
    else -> R.string.playback_failed
}

@Composable
private fun TopBar(modifier: Modifier = Modifier) {
    val brand = stringResource(R.string.app_name)
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = Metrics.gap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(buildAnnotatedString {
            append(brand.take(4))
            withStyle(SpanStyle(color = UiColors.accent)) { append(brand.drop(4)) }
        }, style = UiType.brand, color = UiColors.text, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.radio_label), style = UiType.technical, color = UiColors.secondary)
    }
}

@Composable
private fun BottomNavigation(selected: Primary, modifier: Modifier = Modifier, select: (Primary) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = UiColors.navigationDivider)
        Row(
            modifier.align(Alignment.CenterHorizontally).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).selectableGroup(),
        ) {
            for (destination in Primary.entries) {
                val glyph = when (destination) {
                    Primary.Discover -> Glyph.Discover
                    Primary.Favorites -> Glyph.Heart
                    Primary.Settings -> Glyph.Gear
                }
                val active = selected == destination
                val color = if (active) UiColors.accent else UiColors.inactiveNavigation
                var focused by remember { mutableStateOf(false) }
                Column(
                    Modifier.weight(1f).heightIn(min = Metrics.navigation)
                        .then(if (focused) Modifier.border(Metrics.focus, UiColors.accent, RoundedCornerShape(Metrics.smallRadius))
                            else Modifier)
                        .onFocusChanged { focused = it.isFocused }
                        .selectable(active, role = Role.Tab, onClick = { select(destination) }).padding(vertical = Metrics.gap),
                    verticalArrangement = Arrangement.spacedBy(Metrics.compact, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    UiIcon(glyph, color)
                    Text(stringResource(destination.title), color = color, style = UiType.technical)
                }
            }
        }
    }
}
