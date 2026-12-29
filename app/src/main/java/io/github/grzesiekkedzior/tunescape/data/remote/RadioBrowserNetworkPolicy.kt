package io.github.grzesiekkedzior.tunescape.data.remote

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds

internal data class RadioBrowserNetworkPolicy(
    val cacheLifetime: Duration = 10.minutes,
    val discoveryTimeout: Duration = 3.seconds,
    val connectTimeout: Duration = 3.seconds,
    val readTimeout: Duration = 4.seconds,
    val mirrorTimeout: Duration = 6.seconds,
    val operationTimeout: Duration = 15.seconds,
    val maxAttempts: Int = 3,
) {
    init {
        require(maxAttempts in 1..3)
        require(listOf(cacheLifetime, discoveryTimeout, connectTimeout, readTimeout, mirrorTimeout, operationTimeout)
            .all { it.isFinite() && it.inWholeMilliseconds > 0 })
    }
}

internal fun Duration.remainingSince(startNanos: Long, nowNanos: Long): Duration =
    this - (nowNanos - startNanos).nanoseconds
