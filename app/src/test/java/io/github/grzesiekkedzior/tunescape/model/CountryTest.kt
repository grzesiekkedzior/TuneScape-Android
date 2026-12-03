package io.github.grzesiekkedzior.tunescape.model

import org.junit.Assert.assertThrows
import org.junit.Test

class CountryTest {
    @Test
    fun `country rejects codes outside the uppercase alpha-2 format`() {
        listOf("", "P", "POL", "pl", "P1", "PŁ", "PL ").forEach { invalidCode ->
            assertThrows("Invalid code: '$invalidCode'", IllegalArgumentException::class.java) {
                Country(code = invalidCode, name = "Poland")
            }
        }
    }

    @Test
    fun `country rejects a blank display name`() {
        assertThrows(IllegalArgumentException::class.java) {
            Country(code = "PL", name = " \t")
        }
    }
}
