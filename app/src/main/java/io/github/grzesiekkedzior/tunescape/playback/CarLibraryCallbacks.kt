package io.github.grzesiekkedzior.tunescape.playback

import android.os.Bundle
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures.immediateFailedFuture
import com.google.common.util.concurrent.Futures.immediateFuture
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors.directExecutor
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** All state and admission decisions are confined to the session's application looper. */
@OptIn(markerClass = [UnstableApi::class])
internal class CarLibraryCallbacks(
    private val scope: CoroutineScope,
    private val catalog: CarStationLibrary,
    private val player: SessionPlayer,
    private val allowed: (MediaSession.ControllerInfo) -> Boolean,
    private val selectionErrorMessage: String,
) {
    private val gate = CarRequestGate(SystemClock::elapsedRealtime)
    private val work = mutableMapOf<MediaSession.ControllerInfo, MutableSet<SettableFuture<*>>>()
    private val searchResults = LinkedHashMap<MediaSession.ControllerInfo, Pair<String, List<MediaItem>>>()
    private val searches = mutableMapOf<MediaSession.ControllerInfo, ListenableFuture<*>>()
    private val favoriteSubscriptions = mutableSetOf<String>()
    private var selection: ListenableFuture<*>? = null
    private var selectionController: MediaSession.ControllerInfo? = null

    fun cancelSelection() {
        selection?.cancel(false)
        selection = null
        selectionController = null
        player.discardSelection()
    }

    fun disconnected(controller: MediaSession.ControllerInfo) {
        if (selectionController == controller) cancelSelection()
        searches.remove(controller)?.cancel(false)
        work.remove(controller)?.toList()?.forEach { it.cancel(false) }
        searchResults.remove(controller)
    }

    fun favoritesChanged(session: MediaLibrarySession, count: Int) {
        for (parent in favoriteSubscriptions.toList()) {
            val offset = CarLibraryPolicy.directoryOffset(parent, CarLibraryPolicy.FAVORITES) ?: continue
            val controllers = session.getSubscribedControllers(parent)
            if (controllers.isEmpty()) favoriteSubscriptions.remove(parent)
            val remaining = (count - offset).coerceAtLeast(0)
            val children = minOf(CarLibraryPolicy.PAGE_SIZE, remaining)
            controllers.filter(allowed).forEach { session.notifyChildrenChanged(it, parent, children, null) }
        }
    }

    fun root(controller: MediaSession.ControllerInfo): ListenableFuture<LibraryResult<MediaItem>> =
        immediateFuture(if (allowed(controller)) LibraryResult.ofItem(catalog.root(), LibraryParams.Builder()
            .setExtras(Bundle().apply { putBoolean("android.media.browse.SEARCH_SUPPORTED", true) }).build())
        else LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))

    fun subscribe(controller: MediaSession.ControllerInfo, id: String): ListenableFuture<LibraryResult<Void>> {
        if (!allowed(controller)) return immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
        if (id.length > 128 || catalog.folderItem(id) == null) return immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
        if (CarLibraryPolicy.directoryOffset(id, CarLibraryPolicy.FAVORITES) != null) favoriteSubscriptions.add(id)
        return immediateFuture(LibraryResult.ofVoid())
    }

    fun item(controller: MediaSession.ControllerInfo, id: String): ListenableFuture<LibraryResult<MediaItem>> =
        libraryRequest(controller) {
            if (id.length > 128) return@libraryRequest LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            catalog.item(id)?.let { LibraryResult.ofItem(it, null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }

    fun children(controller: MediaSession.ControllerInfo, id: String, page: Int, pageSize: Int):
        ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryRequest(controller) {
        if (page < 0 || pageSize <= 0 || id.length > 128) return@libraryRequest LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        val items = catalog.children(id)?.let { CarLibraryPolicy.page(it, page, pageSize) }
        items?.let { LibraryResult.ofItemList(it, null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
    }

    fun search(session: MediaLibrarySession, controller: MediaSession.ControllerInfo, raw: String):
        ListenableFuture<LibraryResult<Void>> {
        if (!allowed(controller)) return immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
        val query = CarLibraryPolicy.searchQuery(raw) ?: return immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
        searches.entries.removeAll { it.value.isDone }
        searches.remove(controller)?.cancel(false)
        searchResults.remove(controller)
        return libraryRequest<Void>(controller) {
            val items = catalog.search(query)
            searchResults[controller] = query to items
            while (searchResults.size > 8) searchResults.remove(searchResults.keys.first())
            session.notifySearchResultChanged(controller, raw, items.size, null)
            LibraryResult.ofVoid()
        }.also { if (!it.isDone) searches[controller] = it }
    }

    fun searchResult(controller: MediaSession.ControllerInfo, raw: String, page: Int, pageSize: Int):
        ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryRequest(controller) {
        val query = CarLibraryPolicy.searchQuery(raw) ?: return@libraryRequest LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        val items = searchResults[controller]?.takeIf { it.first == query }?.second
            ?: return@libraryRequest LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        CarLibraryPolicy.page(items, page, pageSize)?.let { LibraryResult.ofItemList(it, null) }
            ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
    }

    fun setItems(session: MediaSession, controller: MediaSession.ControllerInfo, items: List<MediaItem>,
                 startIndex: Int, startPositionMs: Long): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        if (!allowed(controller)) return immediateFailedFuture(SecurityException("Library access denied"))
        val item = items.singleOrNull()
        if (item == null || item.localConfiguration != null || item.requestMetadata.mediaUri != null ||
            startIndex !in listOf(0, C.INDEX_UNSET) || startPositionMs !in listOf(0L, C.TIME_UNSET)) {
            return rejectSelection(session, controller)
        }
        val query = item.requestMetadata.searchQuery
        if (query != null && item.mediaId != MediaItem.DEFAULT_MEDIA_ID ||
            query == null && !CarLibraryPolicy.isStationId(item.mediaId)) return rejectSelection(session, controller)
        cancelSelection()
        val result = request(controller, failed = { future ->
            if (allowed(controller)) session.sendError(controller, SessionError(SessionError.ERROR_BAD_VALUE, selectionErrorMessage))
            future.setException(IllegalArgumentException("Station selection unavailable"))
        }) {
            val station = if (query != null) CarLibraryPolicy.searchQuery(query)?.let { catalog.voiceSelection(it) }
                else catalog.resolve(item.mediaId)
            requireNotNull(station)
            val resolved = player.stageSelection(station)
            MediaSession.MediaItemsWithStartPosition(listOf(resolved), C.INDEX_UNSET, C.TIME_UNSET)
        }
        selection = result
        selectionController = controller
        return result
    }

    private fun rejectSelection(session: MediaSession, controller: MediaSession.ControllerInfo):
        ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        session.sendError(controller, SessionError(SessionError.ERROR_BAD_VALUE, selectionErrorMessage))
        return immediateFailedFuture(IllegalArgumentException("Invalid station selection"))
    }

    private fun <T : Any> libraryRequest(controller: MediaSession.ControllerInfo, block: suspend () -> LibraryResult<T>):
        ListenableFuture<LibraryResult<T>> {
        if (!allowed(controller)) return immediateFuture(LibraryResult.ofError<T>(SessionError.ERROR_PERMISSION_DENIED))
        return request(controller, failed = { it.set(LibraryResult.ofError<T>(SessionError.ERROR_IO)) }, block)
    }

    private fun <T> request(controller: MediaSession.ControllerInfo, failed: (SettableFuture<T>) -> Unit,
                            block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        if (!gate.acquire()) {
            failed(future)
            return future
        }
        work.getOrPut(controller) { mutableSetOf() }.add(future)
        val job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val value = withTimeout(20_000) { block() }
                if (allowed(controller)) future.set(value) else future.cancel(false)
            } catch (_: TimeoutCancellationException) {
                failed(future)
            } catch (cancellation: CancellationException) {
                future.cancel(false)
                throw cancellation
            } catch (_: Exception) {
                failed(future)
            } finally {
                gate.release()
                work[controller]?.let { pending ->
                    pending.remove(future)
                    if (pending.isEmpty()) work.remove(controller)
                }
            }
        }
        future.addListener({ if (future.isCancelled) job.cancel() }, directExecutor())
        return future
    }
}
