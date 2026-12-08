package io.github.grzesiekkedzior.tunescape.model

import java.util.Locale

internal const val TAG_DIRECTORY_LIMIT = 500

/** A single catalog tag and its optional directory aggregate. */
data class StationTag(val name: String, val stationCount: Int? = null) {
    val key: String get() = name.lowercase(Locale.ROOT)

    init {
        require(validatedTagName(name) == name) { "A tag must be a single valid catalog name." }
        require(stationCount == null || stationCount >= 0) { "Station count must be nonnegative." }
    }
}

internal fun validatedTagName(raw: String?): String? {
    val name = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
    // Radio Browser represents station tag lists as comma-separated tokens.
    if (name.codePointCount(0, name.length) > 128 || name.any { it == ',' || it.isISOControl() }) return null
    return name
}
