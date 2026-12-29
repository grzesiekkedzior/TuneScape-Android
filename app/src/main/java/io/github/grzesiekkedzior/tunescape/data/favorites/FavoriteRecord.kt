package io.github.grzesiekkedzior.tunescape.data.favorites

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import io.github.grzesiekkedzior.tunescape.data.artwork.artworkUrl
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.MAX_PLAYBACK_ARTWORK_URL
import io.github.grzesiekkedzior.tunescape.playback.MAX_PLAYBACK_TAG_LENGTH
import io.github.grzesiekkedzior.tunescape.playback.MAX_PLAYBACK_TAGS
import io.github.grzesiekkedzior.tunescape.playback.containsSourceAddress
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamException
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamUrlPolicy
import java.io.IOException
import java.io.StringReader
import java.io.StringWriter
import java.util.Locale
import okhttp3.HttpUrl

internal const val MAX_FAVORITE_COUNT = 5_000
internal const val MAX_FAVORITE_PAYLOAD = 16 * 1024 * 1024
internal const val MAX_FAVORITE_RECORD = 64 * 1024

internal data class FavoriteRecord(val station: RadioStation, val tagsJson: String, val payloadBytes: Int) {
    companion object {
        fun normalize(station: RadioStation): FavoriteRecord? {
            if (!isFavoriteId(station.id) || !station.name.isBoundedText(512) || !station.streamUrl.isBoundedText(8192)) {
                return null
            }
            val source = try {
                StreamUrlPolicy.parse(station.streamUrl)
            } catch (_: StreamException) {
                return null
            }
            if (source.hasCredentials()) return null
            val normalized = station.copy(
                streamUrl = station.streamUrl.substringBefore('#'),
                country = station.country?.takeIf { it.name.isBoundedText(128) }?.copy(stationCount = null),
                faviconUrl = station.faviconUrl?.takeIf {
                    it.isBoundedText(MAX_PLAYBACK_ARTWORK_URL) && !station.containsSourceAddress(it) &&
                        artworkUrl(it)?.hasCredentials() == false
                }?.substringBefore('#'),
                tags = station.tags.asSequence().filter { it.isBoundedText(MAX_PLAYBACK_TAG_LENGTH) }
                    .distinct().take(MAX_PLAYBACK_TAGS).toList(),
                codec = station.codec?.takeIf { it.isBoundedText(32) },
            )
            val tagsJson = StringWriter().apply {
                JsonWriter(this).use { writer ->
                    writer.beginArray()
                    normalized.tags.forEach { writer.value(it) }
                    writer.endArray()
                }
            }.toString()
            val payload = listOfNotNull(
                normalized.id, normalized.name, normalized.streamUrl, normalized.country?.code,
                normalized.country?.name, normalized.faviconUrl, tagsJson, normalized.codec,
            ).sumOf { it.toByteArray(Charsets.UTF_8).size } + Long.SIZE_BYTES + Int.SIZE_BYTES * 2
            return if (payload <= MAX_FAVORITE_RECORD) FavoriteRecord(normalized, tagsJson, payload) else null
        }

        fun decodeTags(value: String): List<String>? {
            // JSON may use six characters per UTF-16 unit, plus brackets, quotes and commas.
            if (value.length > 2 + MAX_PLAYBACK_TAGS * (MAX_PLAYBACK_TAG_LENGTH * 6 + 3)) return null
            return try {
                JsonReader(StringReader(value)).use { reader ->
                    reader.strictness = Strictness.STRICT
                    if (reader.peek() != JsonToken.BEGIN_ARRAY) return null
                    reader.beginArray()
                    val tags = mutableListOf<String>()
                    while (reader.hasNext()) {
                        if (tags.size == MAX_PLAYBACK_TAGS || reader.peek() != JsonToken.STRING) return null
                        val tag = reader.nextString()
                        if (!tag.isBoundedText(MAX_PLAYBACK_TAG_LENGTH) || tag in tags) return null
                        tags.add(tag)
                    }
                    reader.endArray()
                    tags.takeIf { reader.peek() == JsonToken.END_DOCUMENT }
                }
            } catch (_: IOException) {
                null
            }
        }
    }
}

internal fun isFavoriteId(id: String): Boolean = id.isBoundedText(256)

private fun String.isBoundedText(limit: Int): Boolean =
    length <= limit && isNotBlank() && none(Char::isISOControl) && Charsets.UTF_8.newEncoder().canEncode(this)

private val credentialParameters = setOf(
    "access_token", "auth", "auth_token", "authorization", "api_key", "apikey", "password",
    "token", "signature", "sig", "key-pair-id", "client_secret",
)

private fun HttpUrl.hasCredentials(): Boolean = queryParameterNames.any {
    val name = it.lowercase(Locale.ROOT)
    name in credentialParameters || name.startsWith("x-amz-") || name.startsWith("x-goog-")
}
