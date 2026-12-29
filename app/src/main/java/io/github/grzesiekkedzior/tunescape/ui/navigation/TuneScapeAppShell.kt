package io.github.grzesiekkedzior.tunescape.ui.navigation

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.grzesiekkedzior.tunescape.playback.SleepDeadline
import io.github.grzesiekkedzior.tunescape.ui.settings.SleepTimerDialog
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkVariant
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesAvailability
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsState
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationInteraction
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.playback.FavoriteSelection
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import io.github.grzesiekkedzior.tunescape.playback.playbackIdentity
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
import io.github.grzesiekkedzior.tunescape.ui.favorites.SavedStationsScreen
import io.github.grzesiekkedzior.tunescape.data.favorites.RecentlyPlayedRepository
import io.github.grzesiekkedzior.tunescape.ui.favorites.FavoritesViewModel
import io.github.grzesiekkedzior.tunescape.ui.nowplaying.MiniPlayer
import io.github.grzesiekkedzior.tunescape.ui.nowplaying.NowPlaying
import io.github.grzesiekkedzior.tunescape.ui.nowplaying.EmptyPlayerPane
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackPresentation
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import io.github.grzesiekkedzior.tunescape.ui.settings.SettingsScreen
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType
import io.github.grzesiekkedzior.tunescape.ui.theme.UiVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeDivider
import io.github.grzesiekkedzior.tunescape.ui.theme.surfaceDetails
import io.github.grzesiekkedzior.tunescape.ui.theme.displayLabel
import io.github.grzesiekkedzior.tunescape.ui.theme.labelSemantics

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
    onSearchSubmit: (SearchQuery) -> Unit = {},
    onSearchRetry: (SearchQuery) -> Unit = {},
    browse: BrowseSnapshot? = null,
    onBrowseRetry: (BrowseSnapshot) -> Unit = {},
    onStationPage: (StationListTarget, PageIntent) -> Unit = { _, _ -> },
    playback: PlaybackPresentation? = null,
    sleepDeadline: SleepDeadline? = null,
    onSleepTimer: (Int?) -> Unit = {},
    favorites: FavoritesViewModel? = null,
    onPlayFavorite: ((String) -> Unit)? = null,
    onSaveCurrentFavorite: ((FavoriteSelection) -> Unit)? = null,
    settings: SettingsState = SettingsState(),
    onSelectTheme: ((ThemeId) -> Unit)? = null,
    onSelectInteraction: ((StationInteraction) -> Unit)? = null,
    onSelectArtwork: ((Boolean) -> Unit)? = null,
    onTapStation: ((RadioStation) -> Unit)? = null,
    history: RecentlyPlayedRepository? = null,
    onHistoryPlayback: ((String, Boolean) -> Unit)? = null,
    onTapFavorite: ((String) -> Unit)? = null,
) {
    val state by navigation.state.collectAsStateWithLifecycle()
    var timerOpen by rememberSaveable { mutableStateOf(false) }
    val openTimer = { timerOpen = true }
    if (timerOpen) SleepTimerDialog(sleepDeadline, { timerOpen = false }, onSleepTimer)
    val focus = LocalFocusManager.current
    val favoriteState = favorites?.state?.collectAsStateWithLifecycle()?.value
    val favoritePending = favorites?.pending?.collectAsStateWithLifecycle()?.value.orEmpty()
    val favoriteError = favorites?.error?.collectAsStateWithLifecycle()?.value
    val favoriteIds = favoriteState?.collection?.ids
        ?: remember(content.favorites) { content.favorites.mapTo(HashSet(), RadioStation::id) }
    val favoritesAvailable = favoriteState?.availability == FavoritesAvailability.Ready
    fun canChangeFavorite(id: String) =
        favoriteState?.availability == FavoritesAvailability.Ready && id !in favoritePending && id !in favoriteState.pending
    val notices = remember { SnackbarHostState() }
    if (favoriteError != null) {
        val message = stringResource(favoriteError.message)
        LaunchedEffect(favoriteError, message) {
            notices.showSnackbar(message)
            favorites.dismiss(favoriteError)
        }
    }
    val reference = content.player.takeIf { playback == null }
    val player = playback ?: reference?.let {
        PlaybackPresentation(
            station = it.station.playbackIdentity(),
            status = it.status,
            control = if (it.status == PlayerStatus.Playing) StationControl.Pause else StationControl.Play,
            canStop = it.status != PlayerStatus.Disconnected,
            canRetryFromPlayer = it.status != PlayerStatus.Disconnected,
            liveTitle = it.liveTitle,
        )
    } ?: PlaybackPresentation()
    val liveStation = player.station
    val liveStatus = player.status
    LaunchedEffect(state.detail, liveStation == null) {
        if (playback != null && state.detail == Detail.NowPlaying && liveStation == null) {
            navigation.closeNowPlaying()
        }
    }
    val control = player.control?.takeUnless {
        it == StationControl.Cancel || it == StationControl.Play && !player.canRetryFromPlayer
    }
    val positions = rememberSaveableStateHolder()
    val openTag: (String) -> Unit = { navigation.open(Detail.TagStations(it)) }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(UiColors.background)
            .surfaceDetails(UiVisuals.components.screen, UiColors.divider)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .imePadding(),
    ) {
        val density = LocalDensity.current
        val keyboard = WindowInsets.ime.getBottom(density)
        val remainingBottom = with(density) {
            (WindowInsets.safeDrawing.getBottom(density) - keyboard).coerceAtLeast(0).toDp()
        }
        val paneWidth = maxWidth - UiVisuals.dividerWidth
        val usableHeight = maxHeight - remainingBottom
        val dualPane = AdaptiveLayoutPolicy.isDualPane(paneWidth.value, usableHeight.value, density.fontScale)
        val catalogWidth = if (dualPane) AdaptiveLayoutPolicy.catalogWidth(paneWidth.value).dp else null
        // Keep the search field in the same composition when the keyboard opens.
        val shortLandscape = AdaptiveLayoutPolicy.usesCompactLandscapeControls(maxWidth.value,
            usableHeight.value + with(density) { keyboard.toDp().value }, density.fontScale)
        val shortKeyboard = keyboard > 0 && AdaptiveLayoutPolicy.isShortKeyboardViewport(usableHeight.value, density.fontScale)
        val inPlayer = !dualPane && !shortKeyboard && state.detail == Detail.NowPlaying && liveStation != null && liveStatus != null
        val visibleDestination = if (inPlayer) state else state.catalogDestination
        BackHandler(enabled = visibleDestination.canGoBack, onBack = if (inPlayer) navigation::back else navigation::backFromCatalog)
        val statusText = if (liveStatus == null) null else when {
            player.commandFailed -> stringResource(R.string.player_command_failed)
            player.failure == Kind.RetryExhausted && player.lastFailure != null ->
                stringResource(R.string.playback_reconnect_exhausted_with_reason,
                    stringResource(player.lastFailure.playbackMessage))
            player.failure != null -> stringResource(player.failure.playbackMessage)
            (inPlayer || dualPane) && liveStatus == PlayerStatus.Playing -> stringResource(R.string.live_radio)
            else -> stringResource(liveStatus.title)
        }
        // Reveal the origin in the same frame the confirmed selection disappears.
        val inDiscovery = visibleDestination.primary == Primary.Discover ||
            reference != null && Detail.NowPlaying in visibleDestination.details
        val shellWidth = if (dualPane) Modifier.fillMaxWidth() else Modifier.widthIn(max = Metrics.contentWidth)
        Column(
            Modifier.fillMaxSize().testTag(if (dualPane) "dual-pane-layout" else "compact-layout")
                .semantics { testTagsAsResourceId = true },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // A short compact window needs the header's space for a usable catalog and transport once selected.
            if (!shortKeyboard && (!shortLandscape || AdaptiveLayoutPolicy.hasRoomForCompactHeader(
                    usableHeight.value, density.fontScale, liveStation != null))) {
                TopBar(shellWidth, compact = dualPane || shortLandscape)
            }
            Box(Modifier.weight(1f).then(shellWidth).fillMaxWidth()) {
                val row: @Composable (PlaybackStation, Bitmap?, (() -> Unit)?, (() -> Unit)?, (() -> Unit)?) -> Unit =
                    { station, logo, favoriteAction, playAction, tapAction ->
                        val selected = liveStation?.id == station.id
                        val status = playback?.status?.takeIf { selected }
                        val playing = selected && (status ?: player.status) == PlayerStatus.Playing
                        StationListItem(
                            station, selected, playing,
                            station.id in favoriteIds, content.artwork[station.id],
                            favoriteAction, playAction,
                            logo,
                            playbackStatus = status,
                            control = if (playback != null) playback.rowControl(station.id)
                            else if (playing) StationControl.Pause else StationControl.Play,
                            onRowTap = tapAction.takeIf {
                                settings.selectedInteraction == StationInteraction.EntireRow &&
                                    player.rowTapControl(station.id) != null
                            },
                        )
                }
                val catalogRow: @Composable (RadioStation, Bitmap?) -> Unit = { station, logo ->
                    val favoriteAction: (() -> Unit)? = when {
                        favorites == null -> onFavorite?.let { { it(station) } }
                        !canChangeFavorite(station.id) -> null
                        station.id in favoriteIds -> { { favorites.remove(station.id) } }
                        else -> { { favorites.add(station) } }
                    }
                    row(station.rowIdentity(), logo, favoriteAction, onStationPlayback?.let { { it(station) } },
                        onTapStation?.let { { it(station) } })
                }
                Row(Modifier.fillMaxSize()) {
                    if (!inPlayer) {
                        val catalogModifier = if (catalogWidth != null) Modifier.width(catalogWidth) else Modifier.weight(1f)
                        Box(catalogModifier.fillMaxHeight().testTag("catalog-pane")) {
                            positions.SaveableStateProvider(visibleDestination.primary.name) {
                                when {
                                    inDiscovery -> DiscoverScreen(
                                        visibleDestination, navigation, content, { catalogRow(it, null) }, popular, onPopularRetry,
                                        catalogRow = { station, visible ->
                                            catalogRow(station, stationLogo(stationArtwork, station.faviconUrl, visible))
                                        },
                                        search = search, onSearchSubmit = onSearchSubmit, onSearchRetry = onSearchRetry,
                                        browse = browse, onBrowseRetry = onBrowseRetry, onStationPage = onStationPage,
                                        compactHeight = shortLandscape,
                                        genreColumns = catalogWidth?.let {
                                            AdaptiveLayoutPolicy.genreColumns((it - Metrics.margin * 2).value, density.fontScale)
                                        } ?: 2,
                                    )
                                    state.primary == Primary.History -> {
                                        val recent = history?.state?.collectAsStateWithLifecycle()?.value
                                        LaunchedEffect(history) { history?.load() }
                                        SavedStationsScreen(
                                            recent?.stations.orEmpty(),
                                            recent?.availability ?: FavoritesAvailability.Ready,
                                            onRetry = { history?.load() },
                                            clearHistory = { history?.clear() },
                                        ) { station, visible ->
                                            val id = station.id
                                            val heart: (() -> Unit)? = when {
                                                favorites == null || !canChangeFavorite(id) -> null
                                                id in favoriteIds -> { { favorites.remove(id) } }
                                                else -> { { favorites.addRecent(id) } }
                                            }
                                            row(
                                                station, stationLogo(stationArtwork, station.faviconUrl, visible), heart,
                                                onHistoryPlayback?.let { play -> { play(id, false) } },
                                                onHistoryPlayback?.let { play -> { play(id, true) } },
                                            )
                                        }
                                    }
                                    state.primary == Primary.Favorites -> SavedStationsScreen(
                                        favoriteState?.collection?.stations ?: content.favorites.map(RadioStation::rowIdentity),
                                        favoriteState?.availability ?: FavoritesAvailability.Ready,
                                        onRetry = { favorites?.retry() },
                                    ) { station, visible ->
                                        if (favorites == null) {
                                            content.favorites.firstOrNull { it.id == station.id }?.let { catalogRow(it, null) }
                                        } else {
                                            row(
                                                station, stationLogo(stationArtwork, station.faviconUrl, visible),
                                                { favorites.remove(station.id) }.takeIf { canChangeFavorite(station.id) },
                                                onPlayFavorite?.let { play -> { play(station.id) } }
                                                    .takeIf { favoritesAvailable || player.rowControl(station.id) != StationControl.Play },
                                                onTapFavorite?.let { play -> { play(station.id) } }
                                                    .takeIf { favoritesAvailable || player.rowTapControl(station.id) != StationControl.Play },
                                            )
                                        }
                                    }
                                    else -> SettingsScreen(
                                        settings, onSelectTheme, onSelectInteraction, stationArtwork, onSelectArtwork,
                                        sleepDeadline, openTimer,
                                    )
                                }
                            }
                        }
                    }
                    if (dualPane) VerticalDivider(Modifier.fillMaxHeight(), UiVisuals.dividerWidth, UiColors.divider)
                    if (dualPane || inPlayer) {
                        Box(Modifier.weight(1f).fillMaxHeight().testTag("player-pane")) {
                            if (liveStation != null && statusText != null) NowPlaying(
                                station = liveStation,
                                statusText = statusText,
                                liveTitle = player.liveTitle,
                                streamInfo = player.streamInfo,
                                production = playback != null,
                                countryName = reference?.countryName,
                                artwork = content.artwork[liveStation.id],
                                logo = stationLogo(stationArtwork, liveStation.faviconUrl, true, ArtworkVariant.Large),
                                favorite = liveStation.id in favoriteIds,
                                onBack = if (dualPane) null else navigation::closeNowPlaying,
                                onTag = openTag.takeIf { reference != null },
                                onFavorite = when {
                                    favorites == null -> reference?.station?.let { station -> onFavorite?.let { { it(station) } } }
                                    !canChangeFavorite(liveStation.id) -> null
                                    liveStation.id in favoriteIds -> { { favorites.remove(liveStation.id) } }
                                    else -> player.favoriteSelection?.let { selection ->
                                        onSaveCurrentFavorite?.let { save -> { save(selection) } }
                                    }
                                },
                                control = control,
                                toggle = onPlayerToggle,
                                sleepDeadline = sleepDeadline,
                                openTimer = openTimer,
                                stop = onPlayerStop.takeIf { player.canStop },
                                animateWaveform = player.isActivelyPlaying,
                                allowExpandedFallback = settings.selectedArtwork,
                                persistentPane = dualPane,
                            )
                            else EmptyPlayerPane()
                        }
                    }
                }
                if (favorites != null) SnackbarHost(notices, Modifier.align(Alignment.BottomCenter))
            }
            if (!dualPane && !shortKeyboard && !inPlayer && liveStation != null && statusText != null) {
                Box(Modifier.widthIn(max = Metrics.contentWidth)) {
                    MiniPlayer(
                        liveStation,
                        statusText,
                        player.liveTitle,
                        content.artwork[liveStation.id],
                        { focus.clearFocus(); navigation.open(Detail.NowPlaying) },
                        control, onPlayerToggle,
                        onPlayerStop.takeIf { player.canStop },
                        stationLogo(stationArtwork, liveStation.faviconUrl, visible = true),
                        animateWaveform = player.isActivelyPlaying && player.failure == null && !player.commandFailed,
                    )
                }
            }
            val selected = if (inDiscovery && !inPlayer) Primary.Discover else state.primary
            if (!shortKeyboard) BottomNavigation(selected, shellWidth, horizontal = dualPane || shortLandscape) {
                focus.clearFocus()
                navigation.primary(it)
            }
        }
    }
}

private fun RadioStation.rowIdentity() = PlaybackStation(id, name, tags = tags, codec = codec, bitrate = bitrate)

private val FavoriteResult.message: Int get() = when (this) {
    FavoriteResult.InvalidStation -> R.string.favorites_invalid_station
    FavoriteResult.CountLimit, FavoriteResult.PayloadLimit -> R.string.favorites_limit
    FavoriteResult.Busy -> R.string.favorites_busy
    FavoriteResult.StaleSelection -> R.string.favorites_selection_changed
    FavoriteResult.Applied, FavoriteResult.Unavailable -> R.string.favorites_action_failed
}

private val Kind.playbackMessage: Int get() = when (this) {
    Kind.InvalidUrl, Kind.ProhibitedDestination, Kind.RedirectPolicy ->
        R.string.playback_address_rejected
    Kind.UnsupportedScheme, Kind.UnsupportedProtocol -> R.string.playback_protocol_unavailable
    Kind.InvalidPlaylist -> R.string.playback_playlist_invalid
    Kind.UnsupportedHlsFeature -> R.string.playback_hls_feature_unavailable
    Kind.EncryptedStream -> R.string.playback_encrypted_stream
    Kind.TlsTrust, Kind.TlsHostname -> R.string.playback_secure_connection_failed
    Kind.UnsupportedMedia, Kind.InvalidMedia -> R.string.playback_format_unavailable
    Kind.DecoderFailure -> R.string.playback_decoder_unavailable
    Kind.DnsFailure -> R.string.playback_dns_failed
    Kind.ConnectionFailure -> R.string.playback_connection_failed
    Kind.StationUnavailable -> R.string.playback_station_unavailable
    Kind.HttpFailure, Kind.RateLimited -> R.string.playback_http_failed
    Kind.ConnectionTimeout, Kind.PreparationTimeout, Kind.ReadInactivity -> R.string.playback_stream_timeout
    Kind.RetryExhausted -> R.string.playback_reconnect_exhausted
    Kind.StreamEnded -> R.string.playback_stream_interrupted
    Kind.Released -> R.string.playback_failed
}

@Composable
private fun TopBar(modifier: Modifier = Modifier, compact: Boolean = false) {
    val brand = stringResource(R.string.app_name)
    val displayed = UiVisuals.displayLabel(brand)
    val surface = UiVisuals.components.header
    Row(
        modifier.fillMaxWidth().heightIn(min = if (compact) 48.dp else 60.dp)
            .then(surface.fill?.let { Modifier.clip(surface.shape).background(it) } ?: Modifier)
            .surfaceDetails(surface, UiColors.divider)
            .padding(horizontal = 18.dp, vertical = Metrics.gap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val accent = UiColors.brandAccent
        Text(buildAnnotatedString {
            append(displayed.take(4))
            withStyle(SpanStyle(color = accent)) { append(displayed.drop(4)) }
        }, style = UiType.brand, color = UiColors.text,
            modifier = (if (surface.fill != null) Modifier.weight(1f, fill = false) else Modifier)
                .labelSemantics(brand, displayed, isHeading = true))
        UiIcon(Glyph.HeaderWave, UiColors.headerSignal, size = UiVisuals.icons.headerSignalSize)
    }
}

@Composable
private fun BottomNavigation(selected: Primary, modifier: Modifier = Modifier, horizontal: Boolean = false, select: (Primary) -> Unit) {
    val styles = UiVisuals.components
    val itemStyle = styles.navigationItem
    Column(Modifier.fillMaxWidth().background(UiColors.navigation).surfaceDetails(styles.navigation, UiColors.divider)) {
        ThemeDivider()
        Row(
            modifier.align(Alignment.CenterHorizontally).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).selectableGroup(),
        ) {
            for (destination in Primary.entries) {
                val glyph = when (destination) {
                    Primary.Discover -> Glyph.Discover
                    Primary.Favorites -> Glyph.Heart
                    Primary.History -> Glyph.History
                    Primary.Settings -> Glyph.Gear
                }
                val active = selected == destination
                val color = if (active) UiColors.selectedNavigationText else UiColors.miniSecondary
                var focused by remember { mutableStateOf(false) }
                val itemModifier = Modifier.weight(1f)
                        .heightIn(min = if (horizontal) Metrics.touch + itemStyle.frameInset * 2 else Metrics.navigation)
                        .padding(itemStyle.frameInset)
                        .then(if (active) Modifier.background(UiColors.selectedNavigationBackground, itemStyle.shape)
                            else itemStyle.fill?.let { Modifier.background(it, itemStyle.shape) } ?: Modifier)
                        .surfaceDetails(itemStyle, when {
                            focused -> UiColors.action
                            active -> UiColors.selectedNavigationBorder
                            else -> UiColors.divider
                        },
                            if (focused) UiVisuals.focusWidth else itemStyle.outlineWidth)
                        .onFocusChanged { focused = it.isFocused }
                        .selectable(active, role = Role.Tab, onClick = { select(destination) }).padding(vertical = Metrics.gap)
                val itemContent: @Composable () -> Unit = {
                    UiIcon(glyph, color)
                    val label = stringResource(destination.title)
                    val displayed = if (UiVisuals.uppercaseNavigationLabels) UiVisuals.displayLabel(label) else label
                    Text(displayed, Modifier.labelSemantics(label, displayed), color = color, style = UiType.navigation)
                }
                if (horizontal) {
                    Row(itemModifier, horizontalArrangement = Arrangement.spacedBy(Metrics.gap, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically) { itemContent() }
                } else {
                    Column(itemModifier, verticalArrangement = Arrangement.spacedBy(Metrics.compact, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally) { itemContent() }
                }
            }
        }
    }
}
