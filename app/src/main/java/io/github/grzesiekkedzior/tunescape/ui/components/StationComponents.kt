package io.github.grzesiekkedzior.tunescape.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerStatus
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import io.github.grzesiekkedzior.tunescape.ui.theme.ArtworkColors
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType

internal data class Artwork(val initials: String, val swatch: Int)

@Composable
internal fun StationArtwork(
    station: RadioStation,
    artwork: Artwork?,
    size: Dp,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    logo: Bitmap? = null,
) = StationArtwork(station.id, station.name, artwork, size, modifier, large, logo)

@Composable
internal fun StationArtwork(
    id: String,
    name: String,
    artwork: Artwork?,
    size: Dp,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    logo: Bitmap? = null,
) {
    val initials = artwork?.initials ?: name.splitToSequence(' ')
        .filter { it.isNotBlank() }.take(2)
        .joinToString("") { String(Character.toChars(it.codePointAt(0))) }.uppercase()
    val swatch = artwork?.swatch ?: (id.hashCode() and Int.MAX_VALUE) % ArtworkColors.size
    val shape = RoundedCornerShape(if (large) Metrics.largeRadius else Metrics.artworkRadius)
    Box(
        modifier.size(size).clearAndSetSemantics { }
            .then(if (large) Modifier.shadow(Metrics.artworkElevation, shape, clip = false) else Modifier)
            .clip(shape)
            .background(ArtworkColors[swatch]),
        contentAlignment = Alignment.Center,
    ) {
        if (logo == null) {
            Text(initials, style = if (large) UiType.largeInitials else UiType.initials,
                color = UiColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Image(logo.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit)
        }
    }
}

@Composable
internal fun stationTechnical(station: RadioStation, country: String? = null): String {
    val bitrate = station.bitrate?.let { stringResource(R.string.bitrate, it) }
    return listOfNotNull(station.codec?.takeIf(String::isNotBlank), bitrate, country).joinToString(" · ")
}

@Composable
internal fun StationListItem(
    station: RadioStation,
    selected: Boolean,
    playing: Boolean,
    favorite: Boolean,
    artwork: Artwork?,
    onFavorite: (() -> Unit)?,
    onPlayback: (() -> Unit)?,
    logo: Bitmap? = null,
    playbackStatus: PlayerStatus? = null,
    control: StationControl? = if (playing) StationControl.Pause else StationControl.Play,
) {
    val technical = stationTechnical(station)
    val statusText = playbackStatus?.let { stringResource(it.title) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Metrics.smallRadius))
            .background(if (selected) UiColors.activeStation else UiColors.background)
            .semantics {
                this.selected = selected
                if (statusText != null) stateDescription = statusText
            }
            .testTag("station-${station.id}"),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Metrics.row).padding(start = Metrics.compact),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StationArtwork(station, artwork, Metrics.artwork, logo = logo)
            Column(
                Modifier.weight(1f).padding(start = 11.dp, end = 2.dp, top = Metrics.compact, bottom = Metrics.compact),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(station.name, style = UiType.stationTitle,
                    color = if (selected) UiColors.accent else UiColors.text,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val detail = statusText?.takeUnless { playbackStatus == PlayerStatus.Playing }
                    ?: station.tags.take(2).joinToString(" · ")
                if (detail.isNotEmpty()) {
                    Text(detail, style = UiType.meta, color = UiColors.secondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (technical.isNotEmpty()) {
                    Text(technical, style = UiType.technical, color = UiColors.secondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            FavoriteAction(favorite, onFavorite)
            IconAction(control.glyph, stringResource(control.label),
                UiColors.accent, onPlayback.takeIf { control != null }, iconSize = Metrics.rowIcon)
        }
        if (!selected) HorizontalDivider(color = UiColors.divider)
    }
}

internal val StationControl?.glyph: Glyph get() = when (this) {
    StationControl.Pause -> Glyph.Pause
    StationControl.Cancel -> Glyph.Stop
    else -> Glyph.Play
}

internal val StationControl?.label: Int get() = when (this) {
    StationControl.Pause -> R.string.pause
    StationControl.Resume -> R.string.resume_playback
    StationControl.Cancel -> R.string.cancel_playback
    else -> R.string.play
}

@Composable
internal fun FavoriteAction(favorite: Boolean, action: (() -> Unit)?, large: Boolean = false) {
    IconAction(
        if (favorite) Glyph.HeartOn else Glyph.Heart,
        stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite),
        if (favorite || large) UiColors.accent else UiColors.secondary,
        action, iconSize = if (large) Metrics.icon else Metrics.rowIcon,
    )
}
