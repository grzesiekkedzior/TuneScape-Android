package io.github.grzesiekkedzior.tunescape.ui.nowplaying

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.grzesiekkedzior.tunescape.R
import io.github.grzesiekkedzior.tunescape.ui.components.Artwork
import io.github.grzesiekkedzior.tunescape.ui.components.DetailHeader
import io.github.grzesiekkedzior.tunescape.ui.components.FavoriteAction
import io.github.grzesiekkedzior.tunescape.ui.components.Glyph
import io.github.grzesiekkedzior.tunescape.ui.components.IconAction
import io.github.grzesiekkedzior.tunescape.ui.components.Pill
import io.github.grzesiekkedzior.tunescape.ui.components.StationArtwork
import io.github.grzesiekkedzior.tunescape.ui.components.stationTechnical
import io.github.grzesiekkedzior.tunescape.ui.components.glyph
import io.github.grzesiekkedzior.tunescape.ui.components.label
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerStatus
import io.github.grzesiekkedzior.tunescape.ui.navigation.PlayerUi
import io.github.grzesiekkedzior.tunescape.ui.theme.Metrics
import io.github.grzesiekkedzior.tunescape.ui.theme.UiColors
import io.github.grzesiekkedzior.tunescape.ui.theme.UiType

@Composable
internal fun MiniPlayer(
    station: PlaybackStation,
    statusText: String,
    artwork: Artwork?,
    open: (() -> Unit)?,
    control: StationControl?,
    toggle: (() -> Unit)?,
    stop: (() -> Unit)?,
    logo: Bitmap? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 7.dp).heightIn(min = Metrics.mini)
            .clip(RoundedCornerShape(Metrics.cardRadius)).background(UiColors.miniPlayer)
            .padding(horizontal = Metrics.gap).testTag("mini-player"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = Metrics.mini).testTag("open-player")
                .clickable(enabled = open != null, role = Role.Button, onClick = { open?.invoke() }),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            StationArtwork(station.id, station.name, artwork, Metrics.miniArtwork, logo = logo)
            Column(Modifier.weight(1f).padding(vertical = Metrics.gap)) {
                Text(station.name, style = UiType.stationTitle, color = UiColors.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(statusText,
                    style = UiType.meta, color = UiColors.miniSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconAction(control.glyph, stringResource(control.label), UiColors.text, toggle.takeIf { control != null })
        IconAction(Glyph.Stop, stringResource(R.string.stop), UiColors.text, stop, iconSize = Metrics.smallIcon)
    }
}

@Composable
internal fun NowPlaying(
    player: PlayerUi,
    artwork: Artwork?,
    favorite: Boolean,
    onBack: () -> Unit,
    onTag: (String) -> Unit,
    onFavorite: (() -> Unit)?,
    toggle: (() -> Unit)?,
    stop: (() -> Unit)?,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Metrics.margin).testTag("now-playing")) {
        DetailHeader(stringResource(R.string.now_playing), onBack)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 40.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                StationArtwork(player.station, artwork, minOf(maxWidth, Metrics.largeArtwork), large = true)
            }
            Text(player.station.name, Modifier.padding(top = 25.dp), style = UiType.playerTitle, color = UiColors.text,
                textAlign = TextAlign.Center)
            val playing = player.status == PlayerStatus.Playing
            Text(stringResource(if (playing) R.string.live_radio else player.status.title),
                Modifier.padding(top = 4.dp), style = UiType.body, color = UiColors.miniSecondary)
            player.liveTitle?.takeIf(String::isNotBlank)?.let {
                Text(it, Modifier.padding(top = Metrics.gap), color = UiColors.text, style = UiType.body,
                    textAlign = TextAlign.Center)
            }
            val technical = stationTechnical(player.station, player.countryName ?: player.station.country?.name)
            if (technical.isNotEmpty()) Text(technical, Modifier.padding(top = Metrics.sectionGap),
                style = UiType.meta, color = UiColors.secondary, textAlign = TextAlign.Center)
            if (player.station.tags.isNotEmpty()) {
                FlowRow(Modifier.padding(top = Metrics.gap),
                    horizontalArrangement = Arrangement.spacedBy(Metrics.compact, Alignment.CenterHorizontally)) {
                    for (tag in player.station.tags) Pill(tag, null, { onTag(tag) })
                }
            }
            Row(
                Modifier.padding(top = Metrics.sectionGap), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                FavoriteAction(favorite, onFavorite, large = true)
                IconAction(if (playing) Glyph.Pause else Glyph.Play,
                    stringResource(if (playing) R.string.pause else R.string.play), UiColors.onAccent,
                    toggle.takeUnless { player.status == PlayerStatus.Disconnected },
                    target = Metrics.largePlay, iconSize = 31.dp, background = UiColors.accent)
                IconAction(Glyph.Stop, stringResource(R.string.stop), UiColors.text,
                    stop.takeUnless { player.status == PlayerStatus.Disconnected }, iconSize = Metrics.icon)
            }
        }
    }
}
