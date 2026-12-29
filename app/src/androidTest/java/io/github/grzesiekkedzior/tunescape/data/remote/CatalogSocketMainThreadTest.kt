package io.github.grzesiekkedzior.tunescape.data.remote

import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class CatalogSocketMainThreadTest {
    @Test
    fun productionRepositoryCanCallLoopbackHttpsFromAndroidMain() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server(MIRROR_A)
            server.enqueue(gzipJson("""[{"name":"PL","stationcount":7}]"""))
            val repository = fixture.repository(fixture.api(MIRROR_A))
            val countries = withContext(Dispatchers.Main) {
                assertSame(Looper.getMainLooper().thread, Thread.currentThread())
                repository.getCountries()
            }
            assertEquals("Poland", countries.single().name)
            assertEquals(COUNTRIES, server.recorded().url.encodedPath)
        }
    }
}
