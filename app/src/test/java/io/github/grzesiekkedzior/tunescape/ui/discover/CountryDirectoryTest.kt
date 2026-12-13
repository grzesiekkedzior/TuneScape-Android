package io.github.grzesiekkedzior.tunescape.ui.discover

import io.github.grzesiekkedzior.tunescape.model.Country
import org.junit.Assert.assertEquals
import org.junit.Test

class CountryDirectoryTest {
    @Test
    fun targetsUseFirstRowsWithoutReorderingOrInventingMissingLetters() {
        val sections = countrySections(listOf(
            Country("AR", "Argentina"), Country("AU", "Australia"), Country("PL", "Poland"),
            Country("PT", "Portugal"), Country("SE", "Sweden"),
        ))
        assertEquals(listOf('A', 'P', 'S'), sections.keys.toList())
        assertEquals(mapOf('A' to 1, 'P' to 3, 'S' to 5), sections)
        assertEquals(emptyMap<Char, Int>(), countrySections(emptyList()))
    }
}
