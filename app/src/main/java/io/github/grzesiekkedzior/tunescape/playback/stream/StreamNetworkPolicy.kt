package io.github.grzesiekkedzior.tunescape.playback.stream

internal data class StreamNetworkPolicy(
    val dnsMillis: Long = 3_000,
    val connectMillis: Long = 5_000,
    val headersMillis: Long = 6_000,
    val preparationMillis: Long = 12_000,
    val readMillis: Long = 10_000,
    val stableMillis: Long = 60_000,
    val transientFocusMillis: Long = 5_000,
)
