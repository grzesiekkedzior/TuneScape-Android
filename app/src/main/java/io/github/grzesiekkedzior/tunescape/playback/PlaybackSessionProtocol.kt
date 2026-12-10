package io.github.grzesiekkedzior.tunescape.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand
import io.github.grzesiekkedzior.tunescape.model.RadioStation

internal object PlaybackSessionProtocol {
    val selectStation = SessionCommand("io.github.grzesiekkedzior.tunescape.SELECT_STATION", Bundle.EMPTY)
    val stopSelection = SessionCommand("io.github.grzesiekkedzior.tunescape.STOP_SELECTION", Bundle.EMPTY)

    fun encodeSelection(station: RadioStation) = Bundle().apply {
        putString("id", station.id)
        putString("name", station.name)
        putString("stream", station.streamUrl)
    }

    fun decodeSelection(arguments: Bundle): RadioStation? {
        val id = arguments.getString("id")?.takeIf { it.isNotBlank() && it.length <= 256 } ?: return null
        val name = arguments.getString("name")?.takeIf { it.isNotBlank() && it.length <= 512 } ?: return null
        val url = arguments.getString("stream")?.takeIf { it.isNotBlank() && it.length <= 8192 } ?: return null
        return RadioStation(id = id, name = name, streamUrl = url)
    }

    // The full snapshot is sent only to a verified same-app controller.
    fun encodeState(state: PlaybackState) = Bundle().apply {
        putString("phase", state.phase.name)
        putString("id", state.station?.id)
        putString("name", state.station?.name)
        putBoolean("playRequested", state.playRequested)
        putString("suppression", state.suppression?.name)
        putString("transport", state.transport?.name)
        putString("title", state.metadata?.title)
        state.failure?.let { failure ->
            putString("failure", failure.kind.name)
            failure.httpStatus?.let { putInt("httpStatus", it) }
            failure.retryAfterMillis?.let { putLong("retryAfterMillis", it) }
            putString("lastFailure", failure.lastFailure?.name)
        }
    }

    fun decodeState(extras: Bundle): PlaybackState? {
        val phase = extras.enum<PlaybackPhase>("phase") ?: return null
        val id = extras.getString("id")
        val name = extras.getString("name")
        return PlaybackState(
            station = if (id != null && name != null) PlaybackStation(id, name) else null,
            phase = phase,
            playRequested = extras.getBoolean("playRequested"),
            suppression = extras.enum<PlaybackSuppression>("suppression"),
            transport = extras.enum<StreamTransport>("transport"),
            metadata = extras.getString("title")?.let(::PlaybackMetadata),
            failure = extras.enum<PlaybackFailure.Kind>("failure")?.let { kind ->
                PlaybackFailure(
                    kind = kind,
                    httpStatus = extras.getInt("httpStatus").takeIf { extras.containsKey("httpStatus") },
                    retryAfterMillis = extras.getLong("retryAfterMillis").takeIf { extras.containsKey("retryAfterMillis") },
                    lastFailure = extras.enum<PlaybackFailure.Kind>("lastFailure"),
                )
            },
        )
    }

    private inline fun <reified E : Enum<E>> Bundle.enum(key: String): E? =
        getString(key)?.let { name -> enumValues<E>().firstOrNull { it.name == name } }
}
