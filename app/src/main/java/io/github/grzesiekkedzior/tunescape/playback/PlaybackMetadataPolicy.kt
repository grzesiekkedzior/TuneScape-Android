package io.github.grzesiekkedzior.tunescape.playback

internal fun sanitizeIcyTitle(raw: String): String? {
    // ICY transmits up to 255 blocks of 16 bytes. Also bound work for other callers.
    val rawEnd = minOf(raw.length, 4_080)
    val result = StringBuilder()
    var offset = 0
    var count = 0
    while (offset < rawEnd && count < 256) {
        val codePoint = raw.codePointAt(offset)
        offset += Character.charCount(codePoint)
        if (codePoint == '\n'.code || codePoint == '\r'.code || codePoint == '\t'.code ||
            codePoint == 0x0085 || codePoint == 0x2028 || codePoint == 0x2029
        ) {
            if (result.isNotEmpty() && result.last() != ' ') {
                result.append(' ')
                count++
            }
            continue
        }
        if (Character.isISOControl(codePoint) || codePoint in 0xD800..0xDFFF ||
            codePoint in 0x202A..0x202E || codePoint in 0x2066..0x2069 ||
            codePoint in 0x200E..0x200F || codePoint == 0x061C
        ) continue
        result.appendCodePoint(codePoint)
        count++
    }
    return result.toString().trim().takeIf(String::isNotEmpty)
}
