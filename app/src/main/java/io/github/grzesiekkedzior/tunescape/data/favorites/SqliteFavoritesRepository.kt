package io.github.grzesiekkedzior.tunescape.data.favorites

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteCantOpenDatabaseException
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import io.github.grzesiekkedzior.tunescape.model.Country
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.playbackIdentity
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val FAVORITES_DATABASE_NAME = "favorites.db"
private const val MAX_PENDING_MUTATIONS = 8
internal const val TABLE = "favorites"

internal class SqliteFavoritesRepository(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    databaseFile: () -> File = {
        val directory = context.noBackupFilesDir
        if (directory == null || !directory.isAbsolute || !directory.isDirectory) {
            throw SQLiteCantOpenDatabaseException("Favorites directory is unavailable")
        }
        File(directory, FAVORITES_DATABASE_NAME)
    },
) : FavoritesRepository {
    private val helper = lazy { FavoritesDatabase(context.applicationContext, databaseFile()) }
    private val operations = Mutex()
    private val initializing = AtomicBoolean()
    private val current = MutableStateFlow(FavoritesState())
    override val state = current.asStateFlow()

    override suspend fun load() {
        if (state.value.availability == FavoritesAvailability.Ready || !initializing.compareAndSet(false, true)) return
        scope.async {
            try {
                operations.withLock {
                    current.update { it.copy(availability = FavoritesAvailability.Loading) }
                    try {
                        val collection = readCollection(helper.value.open())
                        current.update { it.copy(collection = collection, availability = FavoritesAvailability.Ready) }
                    } catch (_: SQLiteException) {
                        unavailable()
                    }
                }
            } finally {
                initializing.set(false)
            }
        }.await()
    }

    override suspend fun add(station: RadioStation): FavoriteResult = mutate(station.id) { database ->
        var saved: FavoriteRecord? = null
        val result = database.transaction {
            if (contains(station.id)) return@transaction FavoriteResult.Applied
            val record = FavoriteRecord.normalize(station) ?: return@transaction FavoriteResult.InvalidStation
            val allowance = rawQuery("SELECT COUNT(*), COALESCE(SUM(payload_bytes), 0) FROM $TABLE", null).use {
                if (!it.moveToFirst()) throw SQLiteException("Could not read the favorite limits")
                when {
                    it.getLong(0) >= MAX_FAVORITE_COUNT -> FavoriteResult.CountLimit
                    it.getLong(1) + record.payloadBytes > MAX_FAVORITE_PAYLOAD -> FavoriteResult.PayloadLimit
                    else -> FavoriteResult.Applied
                }
            }
            if (allowance == FavoriteResult.Applied) {
                insertOrThrow(TABLE, null, record.values())
                saved = record
            }
            allowance
        }
        saved?.let { record ->
            publish(FavoriteCollection(listOf(record.station.playbackIdentity()) + current.value.collection.stations))
        }
        result
    }

    override suspend fun remove(stationId: String): FavoriteResult = mutate(stationId) { database ->
        val changed = database.transaction { delete(TABLE, "station_id = ?", arrayOf(stationId)) != 0 }
        if (changed) publish(FavoriteCollection(current.value.collection.stations.filterNot { it.id == stationId }))
        FavoriteResult.Applied
    }

    override suspend fun stationForPlayback(stationId: String): RadioStation? = withContext(Dispatchers.IO) {
        if (stationId !in state.value.collection.ids) return@withContext null
        operations.withLock {
            if (state.value.availability != FavoritesAvailability.Ready) return@withLock null
            try {
                helper.value.open().query(TABLE, COLUMNS, "station_id = ?", arrayOf(stationId), null, null, null).use {
                    if (it.moveToFirst()) it.record().station else null
                }
            } catch (_: SQLiteException) {
                unavailable()
                null
            }
        }
    }

    /** Test owners close the helper after all requests. The production helper lives with the process. */
    internal suspend fun close() = withContext(Dispatchers.IO) {
        operations.withLock { if (helper.isInitialized()) helper.value.close() }
    }

    private suspend fun mutate(
        stationId: String,
        action: (SQLiteDatabase) -> FavoriteResult,
    ): FavoriteResult {
        if (!isFavoriteId(stationId)) return FavoriteResult.InvalidStation
        while (true) {
            val before = current.value
            if (before.availability != FavoritesAvailability.Ready) return FavoriteResult.Unavailable
            if (stationId in before.pending || before.pending.size >= MAX_PENDING_MUTATIONS) return FavoriteResult.Busy
            if (current.compareAndSet(before, before.copy(pending = before.pending + stationId))) break
        }
        // The application owns admitted writes. Canceling a screen's observation does not cancel its commit.
        return scope.async {
            operations.withLock {
                try {
                    if (current.value.availability != FavoritesAvailability.Ready) FavoriteResult.Unavailable
                    else action(helper.value.open())
                } catch (_: SQLiteException) {
                    unavailable()
                    FavoriteResult.Unavailable
                } finally {
                    current.update { it.copy(pending = it.pending - stationId) }
                }
            }
        }.await()
    }

    private fun publish(collection: FavoriteCollection) {
        current.update { it.copy(collection = collection) }
    }

    private fun unavailable() {
        if (helper.isInitialized()) {
            try {
                helper.value.close()
            } catch (_: SQLiteException) {
                // Preserve both the database and its failure status if closing also fails.
            }
        }
        current.update { it.copy(availability = FavoritesAvailability.Unavailable) }
    }

    private fun readCollection(database: SQLiteDatabase): FavoriteCollection =
        database.query(TABLE, COLUMNS, null, null, null, null, "added_order DESC").use { cursor ->
            var bytes = 0L
            FavoriteCollection(buildList {
                while (cursor.moveToNext()) {
                    val record = cursor.record()
                    bytes += record.payloadBytes
                    if (size >= MAX_FAVORITE_COUNT || bytes > MAX_FAVORITE_PAYLOAD) invalidRecord()
                    add(record.station.playbackIdentity())
                }
            })
        }
}

internal val COLUMNS = arrayOf(
    "station_id", "name", "stream_url", "country_code", "country_name", "artwork_url",
    "tags_json", "catalog_codec", "catalog_bitrate_kbps", "payload_bytes",
)

internal fun Cursor.record(): FavoriteRecord {
    val id = getString(0)?.takeIf(String::isNotBlank) ?: invalidRecord()
    val name = getString(1)?.takeIf(String::isNotBlank) ?: invalidRecord()
    val source = getString(2)?.takeIf(String::isNotBlank) ?: invalidRecord()
    val code = getString(3)
    val countryName = getString(4)
    val country = when {
        code == null && countryName == null -> null
        code != null && code.length == 2 && code.all { it in 'A'..'Z' } && !countryName.isNullOrBlank() ->
            Country(code, countryName)
        else -> invalidRecord()
    }
    val tags = getString(6)?.let(FavoriteRecord::decodeTags) ?: invalidRecord()
    val bitrate = when (getType(8)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> getLong(8).takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt() ?: invalidRecord()
        else -> invalidRecord()
    }
    val station = RadioStation(id, name, source, country, getString(5), tags, getString(7), bitrate)
    val record = FavoriteRecord.normalize(station) ?: invalidRecord()
    if (record.station != station || getType(9) != Cursor.FIELD_TYPE_INTEGER ||
        record.payloadBytes.toLong() != getLong(9)
    ) invalidRecord()
    return record
}

private fun invalidRecord(): Nothing = throw SQLiteException("Invalid stored favorite")

internal fun FavoriteRecord.values() = ContentValues().apply {
    put("station_id", station.id)
    put("name", station.name)
    put("stream_url", station.streamUrl)
    put("country_code", station.country?.code)
    put("country_name", station.country?.name)
    put("artwork_url", station.faviconUrl)
    put("tags_json", tagsJson)
    put("catalog_codec", station.codec)
    put("catalog_bitrate_kbps", station.bitrate)
    put("payload_bytes", payloadBytes)
}

private fun SQLiteDatabase.contains(id: String): Boolean =
    rawQuery("SELECT 1 FROM $TABLE WHERE station_id = ?", arrayOf(id)).use(Cursor::moveToFirst)

internal inline fun <T> SQLiteDatabase.transaction(action: SQLiteDatabase.() -> T): T {
    beginTransaction()
    try {
        val result = action()
        setTransactionSuccessful()
        return result
    } finally {
        endTransaction()
    }
}

internal class FavoritesDatabase(
    context: Context,
    file: File,
    private val corrupt: AtomicBoolean = AtomicBoolean(),
) : SQLiteOpenHelper(context, file.absolutePath, null, 1, DatabaseErrorHandler { corrupt.set(true) }) {
    fun open(): SQLiteDatabase {
        if (corrupt.get()) throw SQLiteDatabaseCorruptException("Favorites database is corrupt")
        val database = writableDatabase
        if (corrupt.get()) {
            close()
            throw SQLiteDatabaseCorruptException("Favorites database is corrupt")
        }
        return database
    }

    override fun onCreate(database: SQLiteDatabase) {
        database.execSQL(
            """
            CREATE TABLE $TABLE (
                added_order INTEGER PRIMARY KEY AUTOINCREMENT,
                station_id TEXT NOT NULL UNIQUE,
                name TEXT NOT NULL,
                stream_url TEXT NOT NULL,
                country_code TEXT,
                country_name TEXT,
                artwork_url TEXT,
                tags_json TEXT NOT NULL,
                catalog_codec TEXT,
                catalog_bitrate_kbps INTEGER CHECK (catalog_bitrate_kbps BETWEEN 1 AND 2147483647),
                payload_bytes INTEGER NOT NULL CHECK (payload_bytes BETWEEN 1 AND $MAX_FAVORITE_RECORD),
                CHECK ((country_code IS NULL) = (country_name IS NULL))
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw SQLiteException("Unsupported favorites upgrade")
    }

    override fun onDowngrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw SQLiteException("Unsupported favorites downgrade")
    }
}
