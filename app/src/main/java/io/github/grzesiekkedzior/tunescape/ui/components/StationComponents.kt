package io.github.grzesiekkedzior.tunescape.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerStatus
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import io.github.grzesiekkedzior.tunescape.ui.theme.ArtworkSwatches
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.contrastingInk
import io.github.grzesiekkedzior.tunescape.ui.theme.mix
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType

internal data class Artwork(val initials: String, val swatch: Int)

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
    val swatch = artwork?.swatch ?: (id.hashCode() and Int.MAX_VALUE) % ArtworkSwatches.size
    val backing = if (logo == null) mix(UiColors.elevated, ArtworkSwatches[swatch], .65f) else UiColors.elevated
    val shape = RoundedCornerShape(if (large) Metrics.largeRadius else Metrics.artworkRadius)
    Box(
        modifier.size(size).clearAndSetSemantics { }
            .then(if (large) Modifier.shadow(Metrics.artworkElevation, shape, clip = false) else Modifier)
            .clip(shape)
            .background(backing),
        contentAlignment = Alignment.Center,
    ) {
        if (logo == null) {
            Text(initials, style = if (large) UiType.largeInitials else UiType.initials,
                color = contrastingInk(backing), maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Image(logo.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun stationTechnical(station: PlaybackStation): String {
    val bitrate = station.bitrate?.let { stringResource(R.string.bitrate, it) }
    return listOfNotNull(station.codec?.takeIf(String::isNotBlank), bitrate).joinToString(" · ")
}

@Composable
internal fun StationListItem(
    station: PlaybackStation,
    selected: Boolean,
    playing: Boolean,
    favorite: Boolean,
    artwork: Artwork?,
    onFavorite: (() -> Unit)?,
    onPlayback: (() -> Unit)?,
    logo: Bitmap? = null,
    playbackStatus: PlayerStatus? = null,
    control: StationControl? = if (playing) StationControl.Pause else StationControl.Play,
    onRowTap: (() -> Unit)? = null,
) {
    val technical = stationTechnical(station)
    val statusText = playbackStatus?.let { stringResource(it.title) }
    val metadataColor = if (selected) UiColors.activeMeta else UiColors.secondary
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
            val rowAction = if (onRowTap == null) Modifier else Modifier
                .then(StationTapSlop)
                .clickable(
                    onClickLabel = stringResource(if (control == StationControl.Resume) R.string.resume_playback else R.string.station_row_play),
                    role = Role.Button,
                    onClick = onRowTap,
                )
            Row(
                Modifier.weight(1f).heightIn(min = Metrics.row).then(rowAction).testTag("station-content-${station.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StationArtwork(station.id, station.name, artwork, Metrics.artwork, logo = logo)
                Column(
                    Modifier.weight(1f).padding(start = 11.dp, end = 2.dp, top = Metrics.compact, bottom = Metrics.compact),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(station.name, style = UiType.stationTitle, color = UiColors.text,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val detail = statusText?.takeUnless { playbackStatus == PlayerStatus.Playing }
                        ?: station.tags.take(2).joinToString(" · ")
                    if (detail.isNotEmpty()) {
                        Text(detail, style = UiType.meta, color = metadataColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (technical.isNotEmpty()) {
                        Text(technical, style = UiType.technical, color = metadataColor,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            FavoriteAction(favorite, onFavorite, unselected = metadataColor)
            IconAction(control.glyph, stringResource(control.label),
                UiColors.action, onPlayback.takeIf { control != null }, iconSize = Metrics.rowIcon)
        }
        if (!selected) HorizontalDivider(color = UiColors.divider)
    }
}

private data object StationTapSlop : ModifierNodeElement<StationTapSlopNode>() {
    override fun create() = StationTapSlopNode()
    override fun update(node: StationTapSlopNode) = Unit
    override fun InspectorInfo.inspectableProperties() {
        name = "stationTapSlop"
    }
}

/** Leave movement and fling to the list, including gestures that change direction after touch slop. */
private class StationTapSlopNode : Modifier.Node(), PointerInputModifierNode, CompositionLocalConsumerModifierNode {
    private var pointer: PointerId? = null
    private var origin = Offset.Zero
    private var slopSquared = 0f
    private var beyondSlop = false
    private var scrollClaimed = false

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass == PointerEventPass.Main) return
        val tracked = pointer
        if (tracked == null) {
            if (pass != PointerEventPass.Initial) return
            val down = pointerEvent.changes.firstOrNull { it.pressed && !it.previousPressed } ?: return
            pointer = down.id
            origin = down.position
            val slop = currentValueOf(LocalViewConfiguration).touchSlop
            slopSquared = slop * slop
            return
        }
        val change = pointerEvent.changes.firstOrNull { it.id == tracked } ?: return
        if (pass == PointerEventPass.Final) {
            if (!scrollClaimed && change.pressed && change.isConsumed && change.position != change.previousPosition) {
                scrollClaimed = true
            }
            return
        }
        if (!scrollClaimed && !beyondSlop) {
            beyondSlop = (change.position - origin).getDistanceSquared() > slopSquared
        }
        if (!change.pressed) {
            // A non-scrolling row still rejects release after a swipe. A scrolling list owns its release.
            if (beyondSlop && !scrollClaimed) change.consume()
            onCancelPointerInput()
        }
    }

    override fun onCancelPointerInput() {
        pointer = null
        beyondSlop = false
        scrollClaimed = false
    }

    override fun onReset() = onCancelPointerInput()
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
internal fun FavoriteAction(
    favorite: Boolean,
    action: (() -> Unit)?,
    large: Boolean = false,
    unselected: Color = UiColors.secondary,
) {
    IconAction(
        if (favorite) Glyph.HeartOn else Glyph.Heart,
        stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite),
        if (favorite || large) UiColors.action else unselected,
        action, iconSize = if (large) Metrics.icon else Metrics.rowIcon,
    )
}
