package io.github.grzesiekkedzior.tunescape.ui.discover

import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal const val STATION_PAGE_SIZE = 50
internal const val STATION_PREFETCH_ROWS = 8
internal const val STATION_WINDOW_LIMIT = 600
private const val SPARSE_PAGE_BUDGET = 3

internal data class StationRows(
    val stations: List<RadioStation>,
    val tail: PageTail = PageTail.End,
    val windowStart: Int = 0,
    val sparsePages: Int = 0,
)

internal data class PageCursor(val offset: Int, val token: Long)

internal sealed interface PageTail {
    data object End : PageTail
    data object Loading : PageTail
    data object OffsetLimit : PageTail
    data class Ready(val cursor: PageCursor) : PageTail
    data class Paused(val cursor: PageCursor) : PageTail
    data class WindowLimit(val cursor: PageCursor) : PageTail
    data class Failed(val cursor: PageCursor, val reason: CatalogError, val newWindow: Boolean) : PageTail
}

internal data class PageIntent(val cursor: PageCursor, val automatic: Boolean)

internal sealed interface StationListTarget {
    data object Popular : StationListTarget
    data class Search(val query: SearchQuery) : StationListTarget
    data class Browse(val route: BrowseRoute, val generation: Long) : StationListTarget
}

/** One main-confined append owner. The enclosing ViewModel owns the route and published rows. */
internal class StationPager(private val repository: StationRepository, private val scope: CoroutineScope) {
    private var sequence = 0L
    private var request: Job? = null
    private var restore: (() -> Unit)? = null

    suspend fun first(query: StationQuery): StationRows = fetch(query, 0, StationRows(emptyList()))

    fun cancelAppend() {
        val operation = request ?: return
        val restoreRows = restore
        request = null
        restore = null
        operation.cancel()
        restoreRows?.invoke()
    }

    fun append(query: StationQuery, previous: StationRows, intent: PageIntent, publish: (StationRows) -> Unit) {
        if (request != null || !scope.isActive) return
        val cursor = intent.cursor
        val newWindow = when (val tail = previous.tail) {
            is PageTail.Ready -> if (intent.automatic && cursor == tail.cursor) false else return
            is PageTail.Paused -> if (!intent.automatic && cursor == tail.cursor) false else return
            is PageTail.WindowLimit -> if (!intent.automatic && cursor == tail.cursor) true else return
            is PageTail.Failed -> if (!intent.automatic && cursor == tail.cursor) tail.newWindow else return
            else -> return
        }
        val base = when {
            newWindow -> StationRows(emptyList(), windowStart = cursor.offset)
            previous.tail is PageTail.Paused -> previous.copy(sparsePages = 0)
            else -> previous
        }
        val operation = scope.launch(start = CoroutineStart.LAZY) {
            val ownJob = currentCoroutineContext()[Job]
            try {
                val next = fetch(query, cursor.offset, base)
                if (request === ownJob) publish(next)
            } catch (cancelled: CancellationException) {
                if (request === ownJob) publish(previous)
                throw cancelled
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                if (request === ownJob) {
                    publish(previous.copy(
                        tail = PageTail.Failed(newCursor(cursor.offset), failure.toCatalogError(), newWindow),
                        sparsePages = base.sparsePages,
                    ))
                }
            } finally {
                if (request === ownJob) {
                    request = null
                    restore = null
                }
            }
        }
        request = operation
        restore = { publish(previous) }
        publish(previous.copy(tail = PageTail.Loading))
        operation.start()
    }

    private suspend fun fetch(query: StationQuery, offset: Int, base: StationRows): StationRows {
        val page = repository.getStationPage(query, STATION_PAGE_SIZE, offset)
        currentCoroutineContext().ensureActive()
        check(page.requestedLimit == STATION_PAGE_SIZE && page.requestedOffset == offset) {
            "The repository returned a different station window."
        }
        val seen = base.stations.mapTo(HashSet(), RadioStation::id)
        val appended = page.stations.filter { seen.add(it.id) }
        val stations = base.stations + appended
        check(stations.size <= STATION_WINDOW_LIMIT) { "Station window exceeds the retention limit." }
        val next = page.nextOffset
        val sparse = if (next != null && appended.size <= STATION_PREFETCH_ROWS) base.sparsePages + 1 else 0
        val tail = when {
            page.endReached -> PageTail.End
            next == null -> PageTail.OffsetLimit
            stations.size > STATION_WINDOW_LIMIT - STATION_PAGE_SIZE -> PageTail.WindowLimit(newCursor(next))
            sparse >= SPARSE_PAGE_BUDGET -> PageTail.Paused(newCursor(next))
            else -> PageTail.Ready(newCursor(next))
        }
        return StationRows(stations, tail, base.windowStart, sparse)
    }

    private fun newCursor(offset: Int) = PageCursor(offset, ++sequence)
}
