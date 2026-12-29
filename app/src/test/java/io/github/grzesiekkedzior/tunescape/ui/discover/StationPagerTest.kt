package io.github.grzesiekkedzior.tunescape.ui.discover

import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserDecodingException
import io.github.grzesiekkedzior.tunescape.data.remote.RadioBrowserNetworkException
import io.github.grzesiekkedzior.tunescape.data.repository.FixtureStationRepository
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationPage
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class StationPagerTest {
    @Test
    fun appendsRawOffsetsRetainsRowsOnFailureAndRetriesExactlyOnce() = exercise {
        val release = CompletableDeferred<Unit>()
        var firstAttempt = true
        respond = { _, offset ->
            when (offset) {
                0 -> page(0, 0..46)
                50 -> if (firstAttempt) {
                    firstAttempt = false
                    release.await()
                    throw RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.HTTP)
                } else page(50, 40..86)
                100 -> page(100, 87..90, raw = 4)
                else -> error("Unexpected offset")
            }
        }
        first()
        val initial = rows.stations
        val pending = automatic()
        send(pending)
        repeat(5) { send(pending) }
        assertEquals(PageTail.Loading, rows.tail)
        assertEquals(initial, rows.stations)
        release.complete(Unit)
        settled()
        val failed = rows.tail as PageTail.Failed
        assertEquals(50, failed.cursor.offset)
        assertEquals(initial, rows.stations)
        send(pending)
        send(PageIntent(failed.cursor, automatic = false))
        settled()
        assertEquals((0..86).map { "station-$it" }, rows.stations.map { it.id })
        assertEquals(100, automatic().cursor.offset)
        send(automatic())
        settled()
        assertEquals((0..90).map { "station-$it" }, rows.stations.map { it.id })
        assertEquals(PageTail.End, rows.tail)
        send(pending)
        assertEquals(listOf(0, 50, 50, 100), requests)
    }

    @Test
    fun budgetsEmptyAndDuplicateOnlyPagesAndRestartsBudgetAfterExplicitRetry() = exercise {
        var fail = true
        respond = { _, offset ->
            when (offset) {
                0 -> page(0, 0..49)
                50, 100, 250, 300 -> page(offset, IntRange.EMPTY)
                150 -> page(offset, 0..49)
                200 -> if (fail) {
                    fail = false
                    throw RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.TIMEOUT)
                } else page(offset, IntRange.EMPTY)
                350 -> page(offset, 50..55, raw = 6)
                else -> error("Unexpected offset")
            }
        }
        first()
        repeat(3) { send(automatic()); settled() }
        val paused = rows.tail as PageTail.Paused
        assertEquals(200, paused.cursor.offset)
        assertEquals(50, rows.stations.size)
        send(PageIntent(paused.cursor, automatic = true))
        assertEquals(listOf(0, 50, 100, 150), requests)
        send(PageIntent(paused.cursor, automatic = false))
        settled()
        send(PageIntent((rows.tail as PageTail.Failed).cursor, automatic = false))
        settled()
        repeat(2) { send(automatic()); settled() }
        val resumed = rows.tail as PageTail.Paused
        assertEquals(350, resumed.cursor.offset)
        send(PageIntent(resumed.cursor, automatic = false))
        settled()
        assertEquals(56, rows.stations.size)
        assertEquals(PageTail.End, rows.tail)
    }

    @Test
    fun windowBudgetKeepsExistingRowsUntilTheUserStartsANewWindow() = exercise {
        respond = { _, offset -> page(offset, offset until offset + 50) }
        first()
        repeat(STATION_WINDOW_LIMIT / 50 - 1) { send(automatic()); settled() }
        val limit = rows.tail as PageTail.WindowLimit
        assertEquals(STATION_WINDOW_LIMIT, rows.stations.size)
        send(PageIntent(limit.cursor, automatic = true))
        assertEquals(STATION_WINDOW_LIMIT - 50, requests.last())
        send(PageIntent(limit.cursor, automatic = false))
        assertEquals(STATION_WINDOW_LIMIT, rows.stations.size)
        assertEquals(PageTail.Loading, rows.tail)
        settled()
        assertEquals(STATION_WINDOW_LIMIT, rows.windowStart)
        assertEquals(50, rows.stations.size)
        assertEquals("station-${STATION_WINDOW_LIMIT}", rows.stations.first().id)
    }

    @Test
    fun repeatedWindowReplacementDropsOldIdsAndRetriesTheFailedBoundaryOffset() = exercise {
        val windowCount = 4
        val pagesPerWindow = STATION_WINDOW_LIMIT / STATION_PAGE_SIZE
        val failAt = STATION_WINDOW_LIMIT * 2
        var failOnce = true
        respond = { _, offset ->
            if (offset == failAt && failOnce) {
                failOnce = false
                throw RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.HTTP, statusCode = 503)
            }
            val index = offset % STATION_WINDOW_LIMIT
            // Repeat IDs after each boundary as a mutable remote directory may do.
            page(offset, index until index + STATION_PAGE_SIZE)
        }

        first()
        repeat(windowCount) { window ->
            val offset = window * STATION_WINDOW_LIMIT
            assertEquals(offset, rows.windowStart)
            assertEquals(STATION_PAGE_SIZE, rows.stations.size)
            repeat(pagesPerWindow - 1) {
                send(automatic())
                settled()
            }
            assertEquals(STATION_WINDOW_LIMIT, rows.stations.map { it.id }.distinct().size)
            val boundary = (rows.tail as PageTail.WindowLimit).cursor
            assertEquals(offset + STATION_WINDOW_LIMIT, boundary.offset)
            val originalRequests = requests.size
            send(PageIntent(boundary, automatic = true))
            assertEquals(originalRequests, requests.size)
            if (window == windowCount - 1) return@repeat

            val previous = rows
            send(PageIntent(boundary, automatic = false))
            settled()
            if (boundary.offset == failAt) {
                val failed = rows.tail as PageTail.Failed
                assertEquals(failAt, failed.cursor.offset)
                assertTrue(failed.newWindow)
                assertEquals(previous.stations, rows.stations)
                send(PageIntent(failed.cursor, automatic = false))
                settled()
            }
            send(PageIntent(boundary, automatic = true))
            assertEquals(offset + STATION_WINDOW_LIMIT, rows.windowStart)
            assertEquals("station-0", rows.stations.first().id)
        }
        val expected = (0 until STATION_WINDOW_LIMIT * windowCount step STATION_PAGE_SIZE).toMutableList()
        expected.add(expected.indexOf(failAt), failAt)
        assertEquals(expected, requests)
    }

    @Test
    fun repeatedAppendFailuresRetainTheVisiblePageAndKeepRetryOnTheSameOffset() = exercise {
        val failures = listOf(
            RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.DISCOVERY) to CatalogError.Directory,
            RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.CONNECTION) to CatalogError.Directory,
            RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.TIMEOUT) to CatalogError.Timeout,
            RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.TLS) to CatalogError.SecureConnection,
            RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.HTTP, statusCode = 502) to CatalogError.Server,
            RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.HTTP, statusCode = 503) to CatalogError.Server,
            RadioBrowserNetworkException(RadioBrowserNetworkException.Kind.INVALID_RESPONSE) to CatalogError.InvalidResponse,
            RadioBrowserDecodingException(RadioBrowserDecodingException.Kind.INVALID_JSON) to CatalogError.InvalidResponse,
            RadioBrowserDecodingException(RadioBrowserDecodingException.Kind.INVALID_UTF8) to CatalogError.InvalidResponse,
        )
        val responses = failures.iterator()
        respond = { _, offset ->
            when (offset) {
                0 -> page(0, 0..49)
                50 -> if (responses.hasNext()) throw responses.next().first else page(50, 50..55, raw = 6)
                else -> error("An append failure must not advance the offset")
            }
        }
        first()
        val retained = rows.stations
        var retry = automatic()
        for ((_, expectedError) in failures) {
            send(retry)
            settled()
            val failure = rows.tail as PageTail.Failed
            assertEquals(expectedError, failure.reason)
            assertEquals(50, failure.cursor.offset)
            assertEquals(retained, rows.stations)
            retry = PageIntent(failure.cursor, automatic = false)
        }
        send(retry)
        settled()
        assertEquals(56, rows.stations.size)
        assertEquals(PageTail.End, rows.tail)
        assertEquals(listOf(0) + List(failures.size + 1) { 50 }, requests)
    }

    @Test
    fun rejectsLateCompletionAndDoesNotAdvanceCancelledAppend() = exercise {
        val retired = CompletableDeferred<Continuation<StationPage>>()
        var blocked = true
        respond = { _, offset ->
            if (offset == 50 && blocked) {
                blocked = false
                suspendCoroutine { retired.complete(it) }
            } else page(offset, offset until offset + 50)
        }
        first()
        val initial = rows
        send(automatic())
        val late = retired.await()
        try {
            pager.cancelAppend()
            assertEquals(initial, rows)
            send(automatic())
            settled()
            assertEquals(100, rows.stations.size)
        } finally {
            late.resume(page(50, 900..949))
        }
        yield()
        assertEquals((0..99).map { "station-$it" }, rows.stations.map { it.id })
        assertEquals(listOf(0, 50, 50), requests)
    }

    @Test
    fun refusesRepositoryResponsesForADifferentRemoteWindow() = exercise {
        respond = { _, offset -> page(offset, IntRange.EMPTY).copy(requestedOffset = Int.MAX_VALUE) }
        try {
            first()
            fail("A page for a different offset must be rejected")
        } catch (_: IllegalStateException) {
            assertEquals(listOf(0), requests)
        }
    }

    private fun exercise(block: suspend Fixture.() -> Unit) = runBlocking {
        val fixture = Fixture(this)
        try {
            withTimeout(6_000) { fixture.block() }
        } finally {
            fixture.job.cancel()
        }
    }

    private class Fixture(caller: CoroutineScope) : FixtureStationRepository {
        val job = SupervisorJob(caller.coroutineContext[Job])
        val pager = StationPager(this, CoroutineScope(caller.coroutineContext + job))
        private val state = MutableStateFlow(StationRows(emptyList()))
        val rows get() = state.value
        val requests = mutableListOf<Int>()
        var respond: suspend (StationQuery, Int) -> StationPage = { _, _ -> error("No fixture") }

        suspend fun first() { state.value = pager.first(StationQuery.Popular) }
        fun automatic() = PageIntent((rows.tail as PageTail.Ready).cursor, automatic = true)
        fun send(intent: PageIntent) = pager.append(StationQuery.Popular, rows, intent) { state.value = it }
        suspend fun settled() = state.first { it.tail != PageTail.Loading }

        override suspend fun getStationPage(query: StationQuery, limit: Int, offset: Int): StationPage {
            assertEquals(STATION_PAGE_SIZE, limit)
            requests.add(offset)
            return respond(query, offset)
        }
        override suspend fun getCountries() = error("Unexpected directory")
        override suspend fun getTags() = error("Unexpected directory")
        override suspend fun getPopularStations(limit: Int, offset: Int) = error("Unexpected legacy query")
        override suspend fun searchStations(query: String, limit: Int, offset: Int) = error("Unexpected legacy query")
        override suspend fun getStationsByCountry(country: Country, limit: Int, offset: Int) = error("Unexpected legacy query")
        override suspend fun getStationsByTag(tag: String, limit: Int, offset: Int) = error("Unexpected legacy query")
    }

    private companion object {
        fun page(offset: Int, indices: IntRange, raw: Int = 50): StationPage {
            val rows = indices.map { RadioStation("station-$it", "Station $it", "https://fixture.invalid/live") }
            return StationPage(rows, offset, STATION_PAGE_SIZE, raw, raw - rows.size, 0)
        }
    }
}
