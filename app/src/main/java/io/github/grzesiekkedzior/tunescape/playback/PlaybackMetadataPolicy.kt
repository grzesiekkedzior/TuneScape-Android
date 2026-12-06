package io.github.grzesiekkedzior.tunescape.playback

internal fun sanitizeIcyTitle(raw: String): String? {
    val result = StringBuilder()
    var offset = 0
    var count = 0
    while (offset < raw.length && count < 256) {
        val codePoint = raw.codePointAt(offset)
        offset += Character.charCount(codePoint)
        if (Character.isISOControl(codePoint) || codePoint in 0xD800..0xDFFF ||
            codePoint in 0x202A..0x202E || codePoint in 0x2066..0x2069 ||
            codePoint in 0x200E..0x200F || codePoint == 0x061C
        ) continue
        result.appendCodePoint(codePoint)
        count++
    }
    return result.toString().trim().takeIf(String::isNotEmpty)
}
