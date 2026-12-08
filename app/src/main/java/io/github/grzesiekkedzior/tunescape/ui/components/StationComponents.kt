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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.model.RadioStation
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
) {
    val initials = artwork?.initials ?: station.name.splitToSequence(' ')
        .filter { it.isNotBlank() }.take(2)
        .joinToString("") { String(Character.toChars(it.codePointAt(0))) }.uppercase()
    val swatch = artwork?.swatch ?: (station.id.hashCode() and Int.MAX_VALUE) % ArtworkColors.size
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
) {
    val technical = stationTechnical(station)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Metrics.smallRadius))
            .background(if (selected) UiColors.activeStation else UiColors.background)
            .semantics { this.selected = selected }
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
                if (station.tags.isNotEmpty()) {
                    Text(station.tags.take(2).joinToString(" · "), style = UiType.meta, color = UiColors.secondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (technical.isNotEmpty()) {
                    Text(technical, style = UiType.technical, color = UiColors.secondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            FavoriteAction(favorite, onFavorite)
            IconAction(if (playing) Glyph.Pause else Glyph.Play,
                stringResource(if (playing) R.string.pause else R.string.play),
                UiColors.accent, onPlayback, iconSize = Metrics.rowIcon)
        }
        if (!selected) HorizontalDivider(color = UiColors.divider)
    }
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
