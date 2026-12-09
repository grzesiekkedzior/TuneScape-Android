package io.github.grzesiekkedzior.tunescape.data.mapper

import io.github.grzesiekkedzior.tunescape.data.remote.DecodedBatch
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserStationDto
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.ensureActive

internal object RadioBrowserStationMapper {
    private val uuidShape = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    private const val NIL_UUID = "00000000-0000-0000-0000-000000000000"

    suspend fun map(
        batch: DecodedBatch<RadioBrowserStationDto>,
        retainRejectedWindow: Boolean = false,
    ): MappedBatch<RadioStation> = mapCatalogBatch(batch, ::mapStation, RadioStation::id, retainRejectedWindow)

    private fun mapStation(dto: RadioBrowserStationDto, context: CoroutineContext): RadioStation? {
        val id = dto.stationUuid?.trim()?.takeIf { uuidShape.matches(it) && it != NIL_UUID }
            ?.lowercase(Locale.ROOT) ?: return null
        val name = catalogText(dto.name) ?: return null
        val streamUrl = validatedCatalogUrl(dto.urlResolved) ?: validatedCatalogUrl(dto.url) ?: return null

        return RadioStation(
            id = id,
            name = name,
            streamUrl = streamUrl,
            country = RadioBrowserCountryMapper.resolve(dto.countryCode),
            faviconUrl = validatedCatalogUrl(dto.favicon),
            tags = normalizeStationTags(dto.tags, context::ensureActive),
            codec = catalogText(dto.codec)?.uppercase(Locale.ROOT),
            bitrate = dto.bitrate?.takeIf { it > 0 },
        )
    }

    private fun catalogText(value: String?): String? =
        value?.takeUnless { it.any(Char::isISOControl) }?.trim()?.takeIf(String::isNotEmpty)
}

private const val TAG_CANCELLATION_INTERVAL = 4096

/** Commas delimit tags. A scan avoids a split list and checks cancellation within a large tag. */
internal fun normalizeStationTags(source: String?, checkCancellation: () -> Unit): List<String> {
    if (source.isNullOrEmpty()) return emptyList()
    val tags = LinkedHashSet<String>()
    var start = 0
    var hasControl = false
    for (index in 0..source.length) {
        if (index % TAG_CANCELLATION_INTERVAL == 0) checkCancellation()
        if (index == source.length || source[index] == ',') {
            if (!hasControl) {
                val tag = source.substring(start, index).trim()
                if (tag.isNotEmpty()) tags.add(tag.lowercase(Locale.ROOT))
            }
            start = index + 1
            hasControl = false
        } else if (source[index].isISOControl()) {
            hasControl = true
        }
    }
    checkCancellation()
    return buildList { addAll(tags) }
}
