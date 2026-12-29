package io.github.grzesiekkedzior.tunescape.data.updates

import io.github.grzesiekkedzior.tunescape.data.remote.CatalogSocketFixture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import org.junit.Assert.*
import org.junit.Test
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap

class UpdatesTest {
    private fun json(tag: String = "v1.1.0", body: String = "Notes") = """
        {"tag_name":"$tag","name":"Release","body":"$body","draft":false,"prerelease":false,
        "html_url":"$PROJECT_URL/releases/tag/$tag"}
    """.trimIndent()

    @Test
    fun stableNumericOrder() {
        for ((installed, remote, newer) in listOf(
            Triple("1.0.0", "v1.0.0", false),
            Triple("1.0.0", "v1.0.1", true),
            Triple("1.0.0", "1.1.0", true),
            Triple("1.0.0", "v2.0.0", true),
            Triple("1.0.9", "v1.0.10", true),
            Triple("1.1.0", "v1.0.9", false),
        )) {
            assertEquals(newer, requireNotNull(version(remote)) > requireNotNull(version(installed)))
        }
        for (invalid in listOf("1.0", "v01.0.0", "1.0.0 ", "v2.0.0-beta", "1.0.0/..", "99999999999.0.0")) {
            assertNull(version(invalid))
        }
    }

    @Test
    fun httpsContractAndPlainNotes() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server("api.github.com")
            val source = GitHubReleases(fixture.client)
            suspend fun fetch(body: String): Release? {
                server.enqueue(MockResponse.Builder().body(body).build())
                return source.latest()
            }
            val release = requireNotNull(fetch(json(body = "<script>text</script>")))
            assertEquals("<script>text</script>", release.notes)
            assertEquals("Release", release.name)
            assertEquals("$PROJECT_URL/releases/tag/v1.1.0", release.page)
            val request = server.takeRequest()
            assertEquals("https://api.github.com/repos/grzesiekkedzior/TuneScape-Android/releases/latest", request.url.toString())
            assertEquals("application/vnd.github+json", request.headers["Accept"])
            assertNull(request.headers["Authorization"])
            assertNull(request.headers["Cookie"])
            assertEquals("", fetch(json().replace("\"body\":\"Notes\",", ""))?.notes)
            assertEquals("", fetch(json().replace("\"Notes\"", "null"))?.notes)
            assertTrue(requireNotNull(fetch(json(body = "a".repeat(9000)))).notes.endsWith("…"))
            for (tag in listOf("v1.0.0", "v1.0.1", "v1.1.0", "2.0.0", "v0.9.9", "1.0.10")) {
                assertEquals(tag, fetch(json(tag))?.tag)
            }
        }
    }

    @Test
    fun rejectsInvalidOrUntrustedResponses() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val server = fixture.server("api.github.com")
            val source = GitHubReleases(fixture.client)
            for (body in listOf(
                "{", "{}", json() + "{}", json("v2.0.0-beta"), json("latest"), json("../download"),
                json().replace("false", "true"), json().replace("\"draft\":false", "\"draft\":true"),
                json().replace("\"prerelease\":false", "\"prerelease\":true"),
                json().replace("\"draft\":false,", ""), json().replace("github.com", "github.com.evil.example"),
                json().replace("https:", "http:"), json().replace("\"body\"", "\"name\""),
                json(body = "a".repeat(524288)),
            )) {
                server.enqueue(MockResponse.Builder().body(body).build())
                assertNull(source.latest())
            }
            for (status in listOf(302, 403, 404, 429, 500)) {
                val count = server.requestCount
                server.enqueue(MockResponse.Builder().code(status).addHeader("Location", "https://example.org/").body(json()).build())
                assertNull(source.latest())
                assertEquals(count + 1, server.requestCount)
            }
        }
    }

    @Test
    fun timeoutAndDnsFailure() = runBlocking {
        CatalogSocketFixture().use { fixture ->
            val timeout = fixture.client.newBuilder().addInterceptor { throw SocketTimeoutException() }.build()
            assertNull(GitHubReleases(timeout).latest())
            assertNull(GitHubReleases(fixture.client).latest())
        }
    }

    @Test
    fun foregroundLossAndOptOutCancelAnActiveAutomaticCall() = runBlocking {
        for (disable in listOf(false, true)) {
            val entered = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Unit>()
            val updates = coordinator {
                try {
                    entered.complete(Unit)
                    kotlinx.coroutines.awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            }
            updates.ready()
            updates.setForeground(true)
            updates.setAutomatic(true)
            withTimeout(3000) { entered.await() }
            if (disable) updates.setAutomatic(false) else updates.setForeground(false)
            withTimeout(3000) { cancelled.await() }
            assertNull(updates.state.value.result)
            time += 86_400_000
        }
    }

    @Test
    fun failedOptOutSuppressesUntilRetryAndRestartReadsOnlyConfirmedChoice() = runBlocking {
        values["automatic_v1"] = true
        var writable = false
        val owner = UpdateCoordinator(this, values::get, { key, value ->
            if (key == "automatic_v1" && !writable) false else {
                values[key] = value
                true
            }
        }, { calls++; response }, { time }, 1)
        assertTrue(owner.ready().automatic)
        owner.setForeground(true)
        owner.setAutomatic(false)
        assertFalse(owner.state.value.automatic)
        assertEquals(false, owner.ready().unsavedAutomatic)
        assertTrue(owner.state.value.confirmedAutomatic)
        owner.setForeground(false)
        owner.setForeground(true)
        owner.manualCheck()
        owner.available()
        owner.skip()
        withTimeout(3000) { while ("1.1.0" !in values.values) delay(1) }
        assertEquals(1, calls)
        assertTrue(coordinator().ready().automatic)
        assertEquals(false, owner.state.value.unsavedAutomatic)
        writable = true
        owner.setAutomatic(false)
        assertNull(owner.ready().unsavedAutomatic)
        assertFalse(coordinator().ready().automatic)
    }

    @Test
    fun failedOptInStaysOffAcrossOtherWritesAndRestartUntilRetry() = runBlocking {
        val owner = UpdateCoordinator(this, values::get, { key, value ->
            if (key == "automatic_v1" && values.isEmpty()) throw java.io.IOException()
            values[key] = value
            true
        }, { calls++; response }, { time }, 1)
        owner.ready()
        owner.setForeground(true)
        owner.setAutomatic(true)
        assertEquals(true, owner.ready().unsavedAutomatic)
        assertFalse(owner.state.value.automatic)
        owner.manualCheck()
        owner.available()
        owner.skip()
        withTimeout(3000) { while ("1.1.0" !in values.values) delay(1) }
        assertFalse(coordinator().ready().automatic)
        assertEquals(1, calls)
        owner.setAutomatic(true)
        assertTrue(owner.ready().confirmedAutomatic)
        withTimeout(3000) { while (calls < 2) delay(1) }
        assertTrue(coordinator().ready().automatic)
        assertNull(owner.state.value.unsavedAutomatic)
    }

    @Test
    fun futureAttemptReservesOneQuietDayAcrossRestartAndStillAllowsManual() = runBlocking {
        values["automatic_v1"] = true
        values["attempt_v1"] = Long.MAX_VALUE
        val owner = coordinator()
        owner.ready()
        owner.setForeground(true)
        withTimeout(3000) { while (values["attempt_v1"] != time) delay(1) }
        assertEquals(0, calls)
        owner.manualCheck()
        owner.available()
        owner.dismiss()
        assertEquals(1, calls)
        time += 86_399_999
        val restart = coordinator(startupDelay = 0)
        restart.ready()
        restart.setForeground(true)
        yield()
        assertEquals(1, calls)
        time++
        restart.setForeground(true)
        restart.available()
        assertEquals(2, calls)
    }

    @Test
    fun repeatedWallClockChangesUseElapsedIntervalAcrossProcessRestart() = runBlocking {
        var uptime = 10L
        var boot = 5
        fun create() = UpdateCoordinator(this, values::get, { key, value ->
            values[key] = value
            true
        }, { calls++; response }, { time }, 0, { uptime }, { boot })
        val owner = create()
        owner.ready()
        owner.setForeground(true)
        owner.setAutomatic(true)
        owner.available()
        owner.dismiss()
        owner.setForeground(false)
        val restored = create()
        restored.ready()
        for (wall in listOf(1L, Long.MAX_VALUE, 2L, 500_000_000L)) {
            time = wall
            restored.setForeground(true)
            yield()
            restored.setForeground(false)
            assertEquals(1, calls)
        }
        uptime += 86_400_000
        time = 3
        restored.setForeground(true)
        restored.available()
        assertEquals(2, calls)
        boot++
        time = 1
        val reboot = create()
        reboot.ready()
        reboot.setForeground(true)
        withTimeout(3000) { while (values["attempt_v1"] != "1:$uptime:$boot") delay(1) }
        assertEquals(2, calls)
        reboot.setAutomatic(false)
        reboot.ready()
        uptime += 86_400_000
        reboot.setForeground(true)
        yield()
        assertEquals(2, calls)
    }

    @Test
    fun failedDisableCancelsInFlightAndSuppressesLateResponseEvenAfterForegroundReturn() = runBlocking {
        values["automatic_v1"] = true
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        val owner = UpdateCoordinator(this, values::get, { key, value ->
            if (key == "automatic_v1") false else {
                values[key] = value
                true
            }
        }, {
            calls++
            entered.complete(Unit)
            withContext(NonCancellable) { release.await() }
            finished.complete(Unit)
            response
        }, { time }, 0)
        owner.ready()
        owner.setForeground(true)
        withTimeout(3000) { entered.await() }
        owner.setAutomatic(false)
        assertFalse(owner.state.value.automatic)
        release.complete(Unit)
        withTimeout(3000) { finished.await() }
        assertEquals(false, owner.ready().unsavedAutomatic)
        time += 86_400_000
        owner.setForeground(false)
        owner.setForeground(true)
        yield()
        assertNull(owner.state.value.result)
        assertEquals(1, calls)
    }

    private val values = ConcurrentHashMap<String, Any>()
    private var time = 100_000_000L
    private var calls = 0
    private var response: Release? = Release("v1.1.0", null, "")

    private fun CoroutineScope.coordinator(startupDelay: Long = 1, source: ReleaseSource = ReleaseSource {
        calls++
        response
    }) = UpdateCoordinator(this, values::get, { key, value ->
        values[key] = value
        true
    }, source, { time }, startupDelay)

    private suspend fun UpdateCoordinator.ready() = withTimeout(3000) { state.first { !it.saving } }
    private suspend fun UpdateCoordinator.available() = withTimeout(3000) { state.first { it.result is CheckResult.Available } }

    @Test
    fun optInIntervalSkipAndManualOverride() = runBlocking {
        val updates = coordinator()
        updates.setForeground(true)
        assertFalse(updates.ready().automatic)
        delay(20)
        assertEquals(0, calls)
        updates.setAutomatic(true)
        updates.available()
        updates.skip()
        withTimeout(3000) { while ("1.1.0" !in values.values) delay(1) }
        val restored = coordinator()
        restored.setForeground(true)
        assertTrue(restored.ready().automatic)
        delay(20)
        assertEquals(1, calls)
        restored.manualCheck()
        restored.available()
        restored.dismiss()
        assertEquals(2, calls)
        time += 86_400_000
        restored.setForeground(true)
        withTimeout(3000) { while (calls < 3) delay(1) }
        assertNull(restored.state.value.result)
        response = Release("1.1.1", null, "")
        time += 86_400_000
        restored.setForeground(true)
        restored.available()
        assertEquals(4, calls)
    }

    @Test
    fun disableCancelsDelayedAttemptAndManualChecksAreSingleFlight() = runBlocking {
        val waiting = CompletableDeferred<Release?>()
        val updates = coordinator(100) { calls++; waiting.await() }
        updates.ready()
        updates.setForeground(true)
        updates.setAutomatic(true)
        updates.ready()
        updates.setAutomatic(false)
        updates.ready()
        delay(150)
        assertEquals(0, calls)
        updates.manualCheck()
        updates.manualCheck()
        assertEquals(CheckResult.Checking, updates.state.value.result)
        waiting.complete(null)
        withTimeout(3000) { updates.state.first { it.result == CheckResult.Failed } }
        assertEquals(1, calls)
    }

    @Test
    fun failedAutomaticAttemptIsSilentAndThrottled() = runBlocking {
        response = null
        val updates = coordinator()
        updates.ready()
        updates.setAutomatic(true)
        updates.setForeground(true)
        withTimeout(3000) { while (calls == 0) delay(1) }
        assertNull(updates.state.value.result)
        updates.setForeground(false)
        updates.setForeground(true)
        delay(20)
        assertEquals(1, calls)
        response = Release("v1.0.0", null, "")
        updates.manualCheck()
        withTimeout(3000) { updates.state.first { it.result == CheckResult.Current } }
        assertEquals(2, calls)
    }
}
