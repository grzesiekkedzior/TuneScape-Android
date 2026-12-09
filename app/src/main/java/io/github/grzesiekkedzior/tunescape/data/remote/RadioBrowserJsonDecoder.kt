package io.github.grzesiekkedzior.tunescape.data.remote

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient.Companion.COUNTRY_RESPONSE_LIMIT
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient.Companion.STATION_RESPONSE_LIMIT
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserApiClient.Companion.TAG_RESPONSE_LIMIT
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException.Kind
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserCountryDto
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserStationDto
import io.github.grzesiekkedzior.tunescape.data.remote.dto.RadioBrowserTagDto
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.Reader
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Validates bounded UTF-8 catalog arrays on a CPU dispatcher. */
internal class RadioBrowserJsonDecoder(
    private val openReader: (ByteArray) -> Reader = ::strictUtf8Reader,
) {
    suspend fun decodeStations(input: ByteArray): DecodedBatch<RadioBrowserStationDto> =
        decode(input, STATION_RESPONSE_LIMIT, RecordReader::readStation)

    suspend fun decodeStationPage(input: ByteArray, limit: Int): DecodedBatch<RadioBrowserStationDto> =
        decode(input, STATION_RESPONSE_LIMIT, RecordReader::readStation, limit, retainRejectedWindow = true)

    suspend fun decodeCountries(input: ByteArray): DecodedBatch<RadioBrowserCountryDto> =
        decode(input, COUNTRY_RESPONSE_LIMIT, RecordReader::readCountry)

    suspend fun decodeTags(input: ByteArray, maxRecords: Int): DecodedBatch<RadioBrowserTagDto> =
        decode(input, TAG_RESPONSE_LIMIT, RecordReader::readTag, maxRecords)

    private suspend fun <T : Any> decode(
        input: ByteArray,
        byteLimit: Int,
        readRecord: (RecordReader) -> T?,
        maxRecords: Int = Int.MAX_VALUE,
        retainRejectedWindow: Boolean = false,
    ): DecodedBatch<T> = withContext(Dispatchers.Default) {
        coroutineContext.ensureActive()
        if (input.size !in 1..byteLimit) throw RadioBrowserDecodingException(Kind.INVALID_SIZE)

        val batch = try {
            JsonReader(openReader(input)).use { reader ->
                reader.setStrictness(Strictness.STRICT)
                reader.setNestingLimit(32)
                readBatch(reader, coroutineContext, readRecord, maxRecords)
            }
        } catch (failure: RadioBrowserDecodingException) {
            throw RadioBrowserDecodingException(failure.kind)
        } catch (_: CharacterCodingException) {
            throw RadioBrowserDecodingException(Kind.INVALID_UTF8)
        } catch (_: IOException) {
            // Parser messages and paths may include untrusted property names or values.
            throw RadioBrowserDecodingException(Kind.INVALID_JSON)
        }

        coroutineContext.ensureActive()
        if (!retainRejectedWindow && batch.originalCount > 0 && batch.records.isEmpty()) {
            throw RadioBrowserDecodingException(Kind.INVALID_RECORDS)
        }
        batch
    }
}

private fun strictUtf8Reader(input: ByteArray): Reader = InputStreamReader(
    ByteArrayInputStream(input),
    Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT),
)

private fun <T : Any> readBatch(
    reader: JsonReader,
    context: CoroutineContext,
    readRecord: (RecordReader) -> T?,
    maxRecords: Int,
): DecodedBatch<T> {
    context.ensureActive()
    if (reader.peek() != JsonToken.BEGIN_ARRAY) {
        reader.discardValue(context)
        reader.requireEndOfDocument()
        throw RadioBrowserDecodingException(Kind.INVALID_ROOT)
    }

    var originalCount = 0
    var structuralRejections = 0
    var duplicateRejections = 0
    val records = buildList {
        reader.beginArray()
        while (reader.hasNext()) {
            context.ensureActive()
            if (originalCount == maxRecords) throw RadioBrowserDecodingException(Kind.INVALID_SIZE)
            originalCount++
            if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                val record = readRecord(RecordReader(reader, context))
                if (record == null) duplicateRejections++ else add(record)
            } else {
                reader.discardValue(context)
                structuralRejections++
            }
        }
        reader.endArray()
    }

    reader.requireEndOfDocument()
    return DecodedBatch(records, originalCount, structuralRejections, duplicateRejections)
}

private fun JsonReader.requireEndOfDocument() {
    if (peek() != JsonToken.END_DOCUMENT) throw RadioBrowserDecodingException(Kind.INVALID_JSON)
}

private class RecordReader(private val reader: JsonReader, private val context: CoroutineContext) {
    private enum class Field {
        UUID, NAME, URL, RESOLVED_URL, FAVICON, COUNTRY, COUNTRY_CODE, TAGS, CODEC, BITRATE, COUNT,
    }

    private var seen = 0
    private var hasDuplicate = false

    fun readStation(): RadioBrowserStationDto? {
        var uuid: String? = null
        var name: String? = null
        var url: String? = null
        var resolvedUrl: String? = null
        var favicon: String? = null
        var country: String? = null
        var countryCode: String? = null
        var tags: String? = null
        var codec: String? = null
        var bitrate: Int? = null
        readObject { property ->
            when (property) {
                "stationuuid" -> uuid = readString(Field.UUID)
                "name" -> name = readString(Field.NAME)
                "url" -> url = readString(Field.URL)
                "url_resolved" -> resolvedUrl = readString(Field.RESOLVED_URL)
                "favicon" -> favicon = readString(Field.FAVICON)
                "country" -> country = readString(Field.COUNTRY)
                "countrycode" -> countryCode = readString(Field.COUNTRY_CODE)
                "tags" -> tags = readString(Field.TAGS)
                "codec" -> codec = readString(Field.CODEC)
                "bitrate" -> bitrate = readInt(Field.BITRATE)
                else -> reader.discardValue(context)
            }
        }
        if (hasDuplicate) return null
        return RadioBrowserStationDto(uuid, name, url, resolvedUrl, favicon, country, countryCode, tags, codec, bitrate)
    }

    fun readCountry(): RadioBrowserCountryDto? {
        val (name, count) = readDirectoryEntry() ?: return null
        return RadioBrowserCountryDto(name, count)
    }

    fun readTag(): RadioBrowserTagDto? {
        val (name, count) = readDirectoryEntry() ?: return null
        return RadioBrowserTagDto(name, count)
    }

    private fun readDirectoryEntry(): Pair<String?, Int?>? {
        var name: String? = null
        var count: Int? = null
        readObject { property ->
            when (property) {
                "name" -> name = readString(Field.NAME)
                "stationcount" -> count = readInt(Field.COUNT)
                else -> reader.discardValue(context)
            }
        }
        if (hasDuplicate) return null
        return name to count
    }

    private inline fun readObject(readProperty: (String) -> Unit) {
        reader.beginObject()
        while (reader.hasNext()) {
            context.ensureActive()
            readProperty(reader.nextName())
        }
        reader.endObject()
    }

    private fun readString(field: Field): String? =
        readField(field, JsonToken.STRING) { reader.nextString() }

    private fun readInt(field: Field): Int? =
        readField(field, JsonToken.NUMBER) { reader.nextString().toIntOrNull() }

    private inline fun <T> readField(field: Field, token: JsonToken, extract: () -> T?): T? {
        val bit = 1 shl field.ordinal
        hasDuplicate = hasDuplicate || (seen and bit != 0)
        seen = seen or bit
        if (!hasDuplicate && reader.peek() == token) return extract()
        reader.discardValue(context)
        return null
    }
}

/**
 * Visit discarded tokens with their typed operations. Gson 2.15.0's skipValue() bypasses
 * strict quoted-content checks. The reader's nesting limit bounds this traversal's recursion.
 */
private fun JsonReader.discardValue(context: CoroutineContext) {
    context.ensureActive()
    when (peek()) {
        JsonToken.BEGIN_OBJECT -> {
            beginObject()
            while (hasNext()) {
                context.ensureActive()
                nextName()
                discardValue(context)
            }
            endObject()
        }
        JsonToken.BEGIN_ARRAY -> {
            beginArray()
            while (hasNext()) discardValue(context)
            endArray()
        }
        JsonToken.STRING, JsonToken.NUMBER -> nextString()
        JsonToken.BOOLEAN -> nextBoolean()
        JsonToken.NULL -> nextNull()
        else -> throw RadioBrowserDecodingException(Kind.INVALID_JSON)
    }
}
