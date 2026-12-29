package io.github.grzesiekkedzior.tunescape.data.mapper

import java.net.IDN
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

private val numericHostLabel = Regex("(?:[0-9]+|0[xX][0-9a-fA-F]+)")
private val decimalOctet = Regex("(?:0|[1-9][0-9]{0,2})")

/** Checks catalog URL syntax without I/O. Return the original text to preserve signed URLs. */
internal fun validatedCatalogUrl(value: String?): String? {
    if (value.isNullOrEmpty() || value.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null

    return try {
        val uri = URI(value)
        if (!uri.scheme.equals("http", ignoreCase = true) && !uri.scheme.equals("https", ignoreCase = true)) return null
        val authority = uri.rawAuthority ?: return null
        if ('@' in authority || '%' in authority || authority.endsWith(':')) return null

        val server = if (authority.startsWith('[')) {
            uri.parseServerAuthority()
        } else {
            // URI exposes the raw authority of Unicode DNS names, but its server parser expects ASCII.
            val rawHost = authority.substringBefore(':')
            val host = asciiCatalogHost(rawHost) ?: return null
            URI("http://" + host + authority.substring(rawHost.length)).parseServerAuthority()
        }
        val host = server.host ?: return null
        if (host.isEmpty() || server.port != -1 && server.port !in 1..65535) return null
        if (host.startsWith('[') && '.' in host && !isCanonicalIpv4(host.substringAfterLast(':').removeSuffix("]"))) {
            return null
        }
        value
    } catch (_: URISyntaxException) {
        null
    } catch (_: IllegalArgumentException) {
        // IDN reports invalid DNS labels this way.
        null
    }
}

private fun asciiCatalogHost(rawHost: String): String? {
    if (rawHost.isEmpty()) return null
    val asciiHost = IDN.toASCII(rawHost, IDN.USE_STD3_ASCII_RULES)
    if (asciiHost.removeSuffix(".").length > 253) return null
    if (rawHost.any { it > '\u007f' } &&
        IDN.toUnicode(asciiHost, IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT) != rawHost.lowercase(Locale.ROOT)
    ) return null

    // Other network parsers can reinterpret shortened, octal or hex addresses as IPv4.
    if (numericHostLabel.matches(asciiHost.removeSuffix(".").substringAfterLast('.')) && !isCanonicalIpv4(asciiHost)) {
        return null
    }
    return asciiHost
}

private fun isCanonicalIpv4(host: String): Boolean {
    val octets = host.split('.')
    return octets.size == 4 && octets.all { decimalOctet.matches(it) && it.toInt() <= 255 }
}
