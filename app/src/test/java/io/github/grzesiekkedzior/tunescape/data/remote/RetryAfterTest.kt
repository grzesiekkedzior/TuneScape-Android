package io.github.grzesiekkedzior.tunescape.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class RetryAfterTest {
    @Test
    fun `delay seconds accept leading zeroes and overflow cannot trigger immediate retry`() {
        assertEquals(12.seconds, parseRetryAfter(" 00012 ", 0))
        assertEquals(Duration.ZERO, parseRetryAfter("0", 0))
        assertEquals(1.seconds, parseRetryAfter("0".repeat(40) + "1", 0))
        assertEquals(Duration.INFINITE, parseRetryAfter("9".repeat(40), 0))
    }

    @Test
    fun `the three HTTP date forms yield the same remaining delay`() {
        val now = 784_111_777_000L - 3000L
        val forms = listOf(
            "Sun, 06 Nov 1994 08:49:37 GMT",
            "Sunday, 06-Nov-94 08:49:37 GMT",
            "Sun Nov  6 08:49:37 1994",
        )
        forms.forEach { assertEquals(it, 3.seconds, parseRetryAfter(it, now)) }
        assertEquals(Duration.ZERO, parseRetryAfter(forms.first(), now + 4000L))
    }

    @Test
    fun `malformed hints are discarded`() {
        val invalid = listOf(null, "", "-1", "+1", "3.5", "10 later", "Sun, 31 Feb 1994 08:49:37 GMT")
        invalid.forEach { assertNull(it, parseRetryAfter(it, 0)) }
    }
}
