package io.github.grzesiekkedzior.tunescape.playback.stream

import com.google.common.net.InetAddresses
import java.net.InetAddress

/** Stage 1D.1 IANA special-purpose address inventory, reviewed 2026-12-06. */
internal object PublicAddressPolicy {
    private val deniedIpv4 = listOf(
        "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8",
        "169.254.0.0/16", "172.16.0.0/12", "192.0.0.0/24", "192.0.2.0/24",
        "192.31.196.0/24", "192.52.193.0/24", "192.88.99.0/24", "192.168.0.0/16",
        "192.175.48.0/24", "198.18.0.0/15", "198.51.100.0/24", "203.0.113.0/24",
        "224.0.0.0/4", "240.0.0.0/4",
        // Azure platform virtual address, outside the IANA special-purpose ranges.
        "168.63.129.16/32",
    ).map(::prefix)

    private val globalIpv6 = prefix("2000::/3")
    private val deniedIpv6 = listOf(
        "2001::/23", "2001:db8::/32", "2002::/16", "2620:4f:8000::/48", "3fff::/20",
    ).map(::prefix)

    fun allows(address: InetAddress): Boolean = allows(address.address)

    private fun allows(bytes: ByteArray): Boolean = when (bytes.size) {
        4 -> deniedIpv4.none { it.matches(bytes) }
        16 -> if (bytes[10] == (-1).toByte() && bytes[11] == (-1).toByte() &&
            (0..9).all { bytes[it] == 0.toByte() }
        ) {
            allows(bytes.copyOfRange(12, 16))
        } else {
            globalIpv6.matches(bytes) && deniedIpv6.none { it.matches(bytes) }
        }
        else -> false
    }

    private fun prefix(specification: String) = Prefix(
        InetAddresses.forString(specification.substringBefore('/')).address,
        specification.substringAfter('/').toInt(),
    )

    private class Prefix(private val address: ByteArray, private val length: Int) {
        fun matches(value: ByteArray): Boolean {
            val fullBytes = length / 8
            for (index in 0 until fullBytes) if (value[index] != address[index]) return false
            val remainder = length % 8
            if (remainder == 0) return true
            val mask = 0xff shl (8 - remainder)
            return (value[fullBytes].toInt() and mask) == (address[fullBytes].toInt() and mask)
        }
    }
}
