package io.github.grzesiekkedzior.tunescape.data.remote

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Parse delay-seconds or HTTP-date. Wall time is used only to translate an absolute date. */
internal fun parseRetryAfter(value: String?, nowMillis: Long): Duration? {
    val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (text.all { it in '0'..'9' }) {
        return (text.trimStart('0').ifEmpty { "0" }.toLongOrNull() ?: return Duration.INFINITE).seconds
    }
    val gmt = TimeZone.getTimeZone("GMT")
    val centuryStart = Calendar.getInstance(gmt, Locale.US).apply {
        timeInMillis = nowMillis
        add(Calendar.YEAR, -50)
        add(Calendar.MILLISECOND, 1)
    }.time
    for (pattern in httpDatePatterns) {
        val format = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = gmt
            isLenient = false
            set2DigitYearStart(centuryStart)
        }
        val position = ParsePosition(0)
        val date = format.parse(text, position)
        if (date != null && position.index == text.length) {
            return (date.time - nowMillis).coerceAtLeast(0L).milliseconds
        }
    }
    return null
}

private val httpDatePatterns = listOf(
    "EEE, dd MMM yyyy HH:mm:ss 'GMT'",
    "EEEE, dd-MMM-yy HH:mm:ss 'GMT'",
    "EEE MMM d HH:mm:ss yyyy",
)
