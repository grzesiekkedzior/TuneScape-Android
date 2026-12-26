package io.github.grzesiekkedzior.tunescape.ui.nowplaying

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.github.grzesiekkedzior.tunescape.playback.SleepDeadline
import io.github.grzesiekkedzior.tunescape.ui.settings.SleepIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.ui.components.Artwork
import io.github.grzesiekkedzior.tunescape.ui.components.DetailHeader
import io.github.grzesiekkedzior.tunescape.ui.components.EmptyState
import io.github.grzesiekkedzior.tunescape.ui.components.FavoriteAction
import io.github.grzesiekkedzior.tunescape.ui.components.Glyph
import io.github.grzesiekkedzior.tunescape.ui.components.IconAction
import io.github.grzesiekkedzior.tunescape.ui.components.Pill
import io.github.grzesiekkedzior.tunescape.ui.components.StationArtwork
import io.github.grzesiekkedzior.tunescape.ui.components.UiIcon
import io.github.grzesiekkedzior.tunescape.ui.components.glyph
import io.github.grzesiekkedzior.tunescape.ui.components.label
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.playback.DecoderCodec
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStreamInfo
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType
import io.github.grzesiekkedzior.tunescape.ui.theme.UiVisuals
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeDivider
import io.github.grzesiekkedzior.tunescape.ui.theme.surfaceDetails
import io.github.grzesiekkedzior.tunescape.ui.theme.displayLabel
import io.github.grzesiekkedzior.tunescape.ui.theme.labelSemantics

@Composable
internal fun MiniPlayer(
    station: PlaybackStation,
    statusText: String,
    liveTitle: String?,
    artwork: Artwork?,
    open: (() -> Unit)?,
    control: StationControl?,
    toggle: (() -> Unit)?,
    stop: (() -> Unit)?,
    logo: Bitmap? = null,
    animateWaveform: Boolean = false,
) {
    val openLabel = stringResource(R.string.open_now_playing)
    val surface = UiVisuals.components.miniPlayer
    val statusStyle = UiType.miniStatus
    val metadataStyle = UiType.miniMetadata
    val caption = remember(statusText, liveTitle, statusStyle, metadataStyle) {
        buildAnnotatedString {
            append(statusText)
            liveTitle?.let {
                append(" · ")
                if (metadataStyle == statusStyle) append(it)
                else withStyle(metadataStyle.toSpanStyle()) { append(it) }
            }
        }
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = Metrics.compact, vertical = Metrics.compact).testTag("mini-player")) {
        Column(
            Modifier.fillMaxWidth().clip(surface.shape).background(UiColors.elevated)
                .surfaceDetails(surface, UiColors.divider).testTag("open-player")
                .semantics { stateDescription = statusText }
                .clickable(enabled = open != null, onClickLabel = openLabel, role = Role.Button,
                    onClick = { open?.invoke() })
                .padding(start = 12.dp, end = 12.dp, top = Metrics.compact, bottom = Metrics.gap),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val title = stringResource(R.string.now_playing)
                val displayed = UiVisuals.displayLabel(title)
                Text(displayed, Modifier.weight(1f).labelSemantics(title, displayed),
                    style = UiType.heading, color = UiColors.action)
                UiIcon(Glyph.ChevronUp, UiColors.action, Modifier.padding(end = 11.dp), size = Metrics.icon)
            }
            if (UiVisuals.components.miniPlayerHeaderDivider) ThemeDivider()
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                val stackedControls = maxWidth < 260.dp ||
                    LocalDensity.current.fontScale > 1.3f && maxWidth < 400.dp
                val transport: @Composable () -> Unit = {
                    IconAction(control.glyph, stringResource(control.label), UiColors.text, toggle.takeIf { control != null },
                        frame = UiVisuals.components.miniPlaybackButton)
                    IconAction(Glyph.Stop, stringResource(R.string.stop), UiColors.text, stop, iconSize = Metrics.smallIcon)
                }
                Column {
                    Row(Modifier.fillMaxWidth().heightIn(min = Metrics.touch),
                        verticalAlignment = Alignment.CenterVertically) {
                        StationArtwork(station.id, station.name, artwork, Metrics.miniArtwork, logo = logo)
                        Column(Modifier.weight(1f).padding(start = Metrics.gap, top = Metrics.compact, bottom = Metrics.compact)) {
                            Text(station.name, style = UiType.stationTitle, color = UiColors.text,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(caption, style = statusStyle, color = UiColors.secondary,
                                maxLines = if ('\n' in statusText) 4 else 2, overflow = TextOverflow.Ellipsis)
                        }
                        if (!stackedControls) transport()
                    }
                    if (stackedControls) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { transport() }
                    }
                }
            }
            MiniPlayerWaveform(animateWaveform, Modifier.padding(top = 2.dp).height(14.dp))
        }
    }
}

@Composable
internal fun NowPlaying(
    station: PlaybackStation,
    statusText: String,
    liveTitle: String?,
    streamInfo: PlaybackStreamInfo?,
    production: Boolean,
    countryName: String?,
    artwork: Artwork?,
    logo: Bitmap?,
    favorite: Boolean,
    onBack: (() -> Unit)?,
    onTag: ((String) -> Unit)?,
    onFavorite: (() -> Unit)?,
    control: StationControl?,
    toggle: (() -> Unit)?,
    stop: (() -> Unit)?,
    animateWaveform: Boolean = false,
    allowExpandedFallback: Boolean = true,
    sleepDeadline: SleepDeadline? = null,
    openTimer: () -> Unit = {},
    persistentPane: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxSize().surfaceDetails(UiVisuals.components.nowPlaying, UiColors.divider)
        .padding(horizontal = Metrics.margin).testTag("now-playing")) {
        val compact = maxHeight < 420.dp
        val artworkSize = minOf(maxWidth, UiVisuals.artwork.expandedSize,
            maxOf(Metrics.largeArtwork, maxHeight * .48f))
        Column(Modifier.fillMaxSize()) {
            DetailHeader(stringResource(R.string.now_playing), onBack, R.string.close_now_playing)
            if (sleepDeadline != null) SleepIndicator(sleepDeadline, openTimer)
            if (persistentPane) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    // The transport and waveform stay outside this independent details viewport.
                    val sideBySide = maxHeight < 300.dp && maxWidth >= 280.dp
                    val size = minOf(maxWidth, UiVisuals.artwork.expandedSize,
                        if (sideBySide) minOf(maxWidth * .31f, 144.dp,
                            maxOf(Metrics.touch, maxHeight - Metrics.compact * 2))
                        else maxOf(64.dp, maxHeight * .42f))
                    if (sideBySide) {
                        Row(Modifier.fillMaxSize().testTag("now-playing-content").verticalScroll(rememberScrollState())
                            .padding(vertical = Metrics.compact),
                            horizontalArrangement = Arrangement.spacedBy(Metrics.gap),
                            verticalAlignment = Alignment.Top) {
                            StationArtwork(station.id, station.name, artwork, size, large = true, logo = logo,
                                allowExpandedFallback = allowExpandedFallback)
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                StationDetails(station, statusText, liveTitle, countryName, streamInfo, production, onTag)
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().testTag("now-playing-content").verticalScroll(rememberScrollState())
                            .padding(vertical = Metrics.compact), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Metrics.gap)) {
                            StationArtwork(station.id, station.name, artwork, size, large = true, logo = logo,
                                allowExpandedFallback = allowExpandedFallback)
                            StationDetails(station, statusText, liveTitle, countryName, streamInfo, production, onTag)
                        }
                    }
                }
                if (production) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PlaybackWaveform(animateWaveform, Modifier.height(24.dp))
                }
            } else if (compact) {
                Row(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = Metrics.compact),
                    horizontalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BoxWithConstraints(Modifier.weight(0.35f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        StationArtwork(station.id, station.name, artwork, minOf(maxWidth, maxHeight, 144.dp),
                            large = true, logo = logo, allowExpandedFallback = allowExpandedFallback)
                    }
                    Column(
                        Modifier.weight(0.65f).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        StationDetails(station, statusText, liveTitle, countryName, streamInfo, production, onTag)
                    }
                }
            } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val viewportHeight = constraints.maxHeight
                    var detailsHeight by remember { mutableIntStateOf(0) }
                    val density = LocalDensity.current
                    val waveformSpace = with(density) {
                        if (production && detailsHeight > 0) {
                            (viewportHeight - detailsHeight).toDp().takeIf { it >= 28.dp }?.coerceAtMost(40.dp) ?: 0.dp
                        } else 0.dp
                    }
                    val reservedHeight = with(density) { waveformSpace.roundToPx() }
                    Column(
                        Modifier.fillMaxWidth().testTag("now-playing-content").verticalScroll(rememberScrollState())
                            .layout { measurable, contentConstraints ->
                                // The scroll child measures its full content, while the parent supplies the viewport.
                                val content = measurable.measure(contentConstraints)
                                val top = (viewportHeight - content.height - reservedHeight).coerceIn(0, 36.dp.roundToPx())
                                layout(content.width, content.height + top) {
                                    content.placeRelative(0, top)
                                }
                            }.onSizeChanged { detailsHeight = it.height }.padding(bottom = Metrics.gap),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        StationArtwork(station.id, station.name, artwork, artworkSize, large = true, logo = logo,
                            allowExpandedFallback = allowExpandedFallback)
                        StationDetails(station, statusText, liveTitle, countryName, streamInfo, production, onTag,
                            modifier = Modifier.padding(top = 25.dp))
                    }
                    if (waveformSpace > 0.dp) {
                        PlaybackWaveform(animateWaveform, Modifier.align(Alignment.BottomCenter).height(waveformSpace))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = if (persistentPane && compact) Metrics.compact else 12.dp,
                    top = Metrics.compact),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (persistentPane) 12.dp else 22.dp, Alignment.CenterHorizontally),
            ) {
                FavoriteAction(favorite, onFavorite, large = true)
                IconAction(control.glyph, stringResource(control.label), UiColors.onAccent,
                    toggle.takeIf { control != null }, target = if (persistentPane && compact)
                        UiVisuals.components.primaryPlaybackSize.coerceAtMost(Metrics.largePlay) else UiVisuals.components.primaryPlaybackSize,
                    iconSize = UiVisuals.icons.primaryPlaybackIconSize,
                    background = UiColors.playButton)
                IconAction(Glyph.Stop, stringResource(R.string.stop), UiColors.text, stop, iconSize = Metrics.icon)
            }
        }
    }
}

@Composable
internal fun EmptyPlayerPane() {
    Column(Modifier.fillMaxSize().surfaceDetails(UiVisuals.components.nowPlaying, UiColors.divider)
        .padding(horizontal = Metrics.margin).testTag("empty-player-pane")) {
        DetailHeader(stringResource(R.string.now_playing), null)
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
            EmptyState(stringResource(R.string.select_station_to_play))
        }
    }
}

@Composable
private fun StationDetails(
    station: PlaybackStation,
    statusText: String,
    liveTitle: String?,
    countryName: String?,
    streamInfo: PlaybackStreamInfo?,
    production: Boolean,
    onTag: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Text(station.name, modifier, style = UiType.playerTitle, color = UiColors.text,
        textAlign = TextAlign.Center)
    val statusFrame = UiVisuals.components.playerStatus
    if (statusFrame == null) {
        Text(statusText, Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = UiType.playerStatus, color = UiColors.secondary, textAlign = TextAlign.Center)
    } else {
        val displayed = UiVisuals.displayLabel(statusText)
        Text(displayed, Modifier.padding(top = 4.dp)
            .surfaceDetails(statusFrame, UiColors.action).padding(horizontal = 10.dp, vertical = 3.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }.labelSemantics(statusText, displayed),
            style = UiType.playerStatus, color = UiColors.action, textAlign = TextAlign.Center)
    }
    liveTitle?.let {
        Text(it, Modifier.padding(top = Metrics.gap), color = UiColors.text, style = UiType.playerMetadata,
            textAlign = TextAlign.Center)
    }
    StreamDetails(station, countryName ?: station.country?.name, streamInfo, production)
    if (station.tags.isNotEmpty()) {
        FlowRow(Modifier.padding(top = Metrics.gap),
            horizontalArrangement = Arrangement.spacedBy(Metrics.compact, Alignment.CenterHorizontally)) {
            for (tag in station.tags) Pill(tag, null, onTag?.let { { it(tag) } }, maxLines = Int.MAX_VALUE)
        }
    }
}

@Composable
private fun StreamDetails(station: PlaybackStation, country: String?, info: PlaybackStreamInfo?, production: Boolean) {
    val catalog = listOfNotNull(station.codec, station.bitrate?.let { stringResource(R.string.bitrate, it) })
        .joinToString(" · ")
    val catalogLabel = if (production && catalog.isNotEmpty()) stringResource(R.string.catalog_format, catalog) else catalog
    val description = listOfNotNull(catalogLabel.takeIf(String::isNotEmpty), country).joinToString(" · ")
    if (description.isNotEmpty()) Text(description, Modifier.padding(top = Metrics.sectionGap),
        style = UiType.streamTechnical, color = UiColors.secondary, textAlign = TextAlign.Center)
    if (info == null) return
    val decoder = when (info.decoderCodec) {
        DecoderCodec.Mp3 -> stringResource(R.string.codec_mp3)
        DecoderCodec.Aac -> stringResource(R.string.codec_aac)
        DecoderCodec.Vorbis -> stringResource(R.string.codec_vorbis)
        DecoderCodec.Opus -> stringResource(R.string.codec_opus)
        DecoderCodec.Flac -> stringResource(R.string.codec_flac)
        null -> null
    }
    val format = listOfNotNull(decoder, info.decoderBitrateKbps?.let { stringResource(R.string.bitrate, it) })
        .joinToString(" · ")
    if (format.isNotEmpty()) InfoLine(stringResource(R.string.decoder_format, format))
    val headers = listOfNotNull(
        info.icyName?.takeUnless { it.equals(station.name, ignoreCase = true) },
        info.icyGenre?.takeUnless { genre -> station.tags.any { it.equals(genre, ignoreCase = true) } },
        info.icyBitrateKbps?.let { stringResource(R.string.bitrate, it) },
    ).joinToString(" · ")
    if (headers.isNotEmpty()) InfoLine(stringResource(R.string.icy_stream_info, headers))
}

@Composable
private fun InfoLine(text: String) {
    Text(text, Modifier.padding(top = 4.dp), style = UiType.streamTechnical, color = UiColors.secondary,
        textAlign = TextAlign.Center)
}
