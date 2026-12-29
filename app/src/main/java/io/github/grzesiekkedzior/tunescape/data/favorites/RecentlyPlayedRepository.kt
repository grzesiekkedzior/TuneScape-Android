package io.github.grzesiekkedzior.tunescape.data.favorites

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.PlaybackStation
import io.github.grzesiekkedzior.tunescape.playback.playbackIdentity
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val HISTORY_LIMIT = 50

internal data class HistoryState(
    val stations: List<PlaybackStation> = emptyList(),
    val availability: FavoritesAvailability = FavoritesAvailability.Loading,
)

internal class RecentlyPlayedRepository(
    context: Context,
    file: () -> File = { File(context.noBackupFilesDir, "recently-played.db") },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val helper = lazy { FavoritesDatabase(context.applicationContext, file()) }
    private val operations = Mutex()
    private val current = MutableStateFlow(HistoryState())
    val state = current.asStateFlow()

    fun load() = update {}

    fun clear() = update { delete(TABLE, null, null) }

    fun record(station: RadioStation) = update {
        val record = FavoriteRecord.normalize(station) ?: return@update
        delete(TABLE, "station_id = ?", arrayOf(station.id))
        insertOrThrow(TABLE, null, record.values())
        execSQL("DELETE FROM $TABLE WHERE added_order NOT IN " +
            "(SELECT added_order FROM $TABLE ORDER BY added_order DESC LIMIT $HISTORY_LIMIT)")
    }

    // Enter the FIFO mutex before dispatch so clear cannot overtake an admitted start.
    private fun update(change: SQLiteDatabase.() -> Unit) = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        operations.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val database = helper.value.open()
                    val stations = database.transaction {
                        change()
                        query(TABLE, COLUMNS, null, null, null, null, "added_order DESC", HISTORY_LIMIT.toString()).use {
                            buildList {
                                while (it.moveToNext()) add(it.record().station.playbackIdentity())
                            }
                        }
                    }
                    current.value = HistoryState(stations, FavoritesAvailability.Ready)
                } catch (_: SQLiteException) {
                    current.value = HistoryState(availability = FavoritesAvailability.Unavailable)
                }
            }
        }
    }

    suspend fun stationForPlayback(id: String): RadioStation? = withContext(Dispatchers.IO) {
        operations.withLock {
            if (state.value.stations.none { it.id == id }) return@withLock null
            try {
                helper.value.open().query(TABLE, COLUMNS, "station_id = ?", arrayOf(id), null, null, null).use {
                    if (it.moveToFirst()) it.record().station else null
                }
            } catch (_: SQLiteException) {
                current.value = HistoryState(availability = FavoritesAvailability.Unavailable)
                null
            }
        }
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        operations.withLock { if (helper.isInitialized()) helper.value.close() }
    }
}
