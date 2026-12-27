package io.github.grzesiekkedzior.tunescape.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AboutTest {
    @Test
    fun projectLinksUseAndroidOrigin() {
        assertEquals("https://github.com/grzesiekkedzior/TuneScape-Android", PROJECT_URL)
    }

    @Test
    fun includesAllFontNoticesAndEmbeddedLicenses() {
        val assets = File("src/main/assets")
        val licenses = assets.resolve("licenses").walkTopDown().filter { it.isFile }
            .map { it.relativeTo(assets).invariantSeparatorsPath }.toList()
        assertTrue(licenses.isNotEmpty())
        assertTrue(notices.containsAll(licenses))
        assertEquals(notices.distinct(), notices)
        assertTrue(notices.containsAll(listOf("public-suffix-MPL-2.0.txt", "kotlin-threetenbp_license.txt",
            "kotlin-boost_LICENSE.txt", "modules.txt", "androidx-LICENSE.txt")))
    }
}
