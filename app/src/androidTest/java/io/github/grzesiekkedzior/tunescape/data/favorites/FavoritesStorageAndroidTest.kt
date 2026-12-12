package io.github.grzesiekkedzior.tunescape.data.favorites

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.Looper
import android.os.StrictMode
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class FavoritesStorageAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext

    @Test
    fun persistsOrderingAndStableIdentityAcrossOpenAndKeepsSidecarsUnderNoBackup() = withFixture { fixture ->
        val first = station("first")
        val second = station("second")
        val store = fixture.open()
        assertTrue(store.state.value.collection.stations.isEmpty())
        assertEquals(FavoriteResult.Applied, store.add(first))
        assertEquals(FavoriteResult.Applied, store.add(second))
        assertEquals(FavoriteResult.Applied, store.add(first.copy(name = "Changed name")))
        assertEquals(listOf(second.id, first.id), store.state.value.collection.stations.map { it.id })
        assertEquals(first, store.stationForPlayback(first.id))
        assertEquals(FavoriteResult.Applied, store.remove(first.id))
        assertEquals(FavoriteResult.Applied, store.remove(first.id))
        assertEquals(FavoriteResult.Applied, store.add(first))
        store.close()

        assertTrue(fixture.file.isFile)
        assertEquals(app.noBackupFilesDir.canonicalFile, fixture.file.canonicalFile.parentFile?.parentFile)
        fixture.database().use { database ->
            database.beginTransaction()
            try {
                database.execSQL("UPDATE favorites SET name = ? WHERE station_id = ?", arrayOf("Uncommitted", first.id))
                val sidecars = fixture.sidecars()
                assertTrue(sidecars.isNotEmpty())
                assertTrue(sidecars.all { it.canonicalFile.parentFile == fixture.file.canonicalFile.parentFile })
            } finally {
                database.endTransaction()
            }
        }
        val reopened = fixture.open()
        assertEquals(listOf(first.id, second.id), reopened.state.value.collection.stations.map { it.id })
        assertEquals(first, reopened.stationForPlayback(first.id))
        assertNull(reopened.stationForPlayback("missing"))
    }

    @Test
    fun concurrentInsertsAndAnIdempotentAddEnforceTheRealCountLimit() = withFixture { fixture ->
        fixture.open().close()
        val total = fixture.seed(MAX_FAVORITE_COUNT - 1) { id -> station(id) }
        assertTrue(total < MAX_FAVORITE_PAYLOAD)
        val firstStore = fixture.open()
        val secondStore = fixture.open()
        val outcomes = concurrently(firstStore, secondStore, station("new-one"), station("new-two"))
        assertEquals(setOf(FavoriteResult.Applied, FavoriteResult.CountLimit), outcomes.toSet())
        firstStore.close()
        secondStore.close()
        val store = fixture.open()
        assertEquals(MAX_FAVORITE_COUNT, store.state.value.collection.ids.size)
        assertEquals(FavoriteResult.Applied, store.add(station("seed-0000")))
        assertEquals(FavoriteResult.CountLimit, store.add(station("extra")))
        store.close()
        assertEquals(MAX_FAVORITE_COUNT, fixture.open().state.value.collection.stations.size)
    }

    @Test
    fun concurrentInsertsEnforceTheRealPayloadLimitAndRemovalFreesSpace() = withFixture { fixture ->
        fixture.open().close()
        val left = largeStation("next-0000")
        val right = largeStation("next-0001")
        val bytes = requireNotNull(FavoriteRecord.normalize(left)).payloadBytes
        val existing = (MAX_FAVORITE_PAYLOAD - bytes) / bytes
        val used = fixture.seed(existing, ::largeStation)
        assertTrue(MAX_FAVORITE_PAYLOAD - used in bytes until bytes * 2)
        val firstStore = fixture.open()
        val secondStore = fixture.open()
        val outcomes = concurrently(firstStore, secondStore, left, right)
        assertEquals(setOf(FavoriteResult.Applied, FavoriteResult.PayloadLimit), outcomes.toSet())
        firstStore.close()
        secondStore.close()
        val store = fixture.open()
        assertEquals(existing + 1, store.state.value.collection.ids.size)
        val rejected = if (left.id in store.state.value.collection.ids) right else left
        assertEquals(FavoriteResult.Applied, store.remove("seed-0000"))
        assertEquals(FavoriteResult.Applied, store.add(rejected))
        store.close()
        assertTrue(fixture.open().state.value.collection.ids.containsAll(listOf(left.id, right.id)))
    }

    @Test
    fun corruptDatabaseIsPreservedAcrossFailedOpenAndRetry() = withFixture { fixture ->
        val corrupt = ByteArray(4096) { 47 }
        withContext(Dispatchers.IO) { fixture.file.writeBytes(corrupt) }
        val store = fixture.open()
        assertEquals(FavoritesAvailability.Unavailable, store.state.value.availability)
        assertEquals(FavoriteResult.Unavailable, store.add(station("blocked")))
        store.load()
        assertEquals(FavoritesAvailability.Unavailable, store.state.value.availability)
        assertArrayEquals(corrupt, withContext(Dispatchers.IO) { fixture.file.readBytes() })
    }

    @Test
    fun unsupportedSchemaAndMalformedStoredRowsSurviveReopen() = withFixture { fixture ->
        fixture.open().also {
            assertEquals(FavoriteResult.Applied, it.add(station("retained")))
            it.close()
        }
        fixture.database().use { it.version = 2 }
        val newer = fixture.open()
        assertEquals(FavoritesAvailability.Unavailable, newer.state.value.availability)
        newer.close()
        fixture.database().use { database ->
            assertEquals(2, database.version)
            assertEquals(1, database.rawQuery("SELECT COUNT(*) FROM favorites", null).use {
                assertTrue(it.moveToFirst())
                it.getInt(0)
            })
            database.version = 1
            database.execSQL("UPDATE favorites SET tags_json = ?", arrayOf("[42]"))
        }
        assertEquals(FavoritesAvailability.Unavailable, fixture.open().state.value.availability)
        fixture.database().use { database ->
            database.rawQuery("SELECT tags_json FROM favorites", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("[42]", it.getString(0))
            }
        }
    }

    @Test
    fun openingReadingAndWritingFromMainHaveNoApplicationDiskViolations() = withFixture { fixture ->
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        val violations = CopyOnWriteArrayList<String>()
        lateinit var original: StrictMode.ThreadPolicy
        instrumentation.runOnMainSync {
            original = StrictMode.getThreadPolicy()
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
                .penaltyListener({ it.run() }) { failure ->
                    if (failure.stackTrace.any { it.className.startsWith("${app.packageName}.data.favorites.") }) {
                        violations.add(failure.javaClass.simpleName)
                    }
                }.build())
        }
        try {
            withContext(Dispatchers.Main) {
                val store = fixture.open()
                assertEquals(FavoriteResult.Applied, store.add(station("strict")))
                assertNotNull(store.stationForPlayback("strict"))
                assertEquals(FavoriteResult.Applied, store.remove("strict"))
            }
            instrumentation.waitForIdleSync()
            assertFalse(fixture.pathReadOnMain.get())
            assertEquals(emptyList<String>(), violations.toList())
        } finally {
            instrumentation.runOnMainSync { StrictMode.setThreadPolicy(original) }
        }
    }

    private fun withFixture(action: suspend (Fixture) -> Unit) = runBlocking {
        val directory = File(app.noBackupFilesDir, "favorites-test-${UUID.randomUUID()}").apply { check(mkdir()) }
        val fixture = Fixture(directory)
        try {
            action(fixture)
        } finally {
            fixture.close()
            check(directory.deleteRecursively())
        }
    }

    private inner class Fixture(private val directory: File) {
        val pathReadOnMain = AtomicBoolean()
        private val stores = mutableListOf<SqliteFavoritesRepository>()
        private val context = object : ContextWrapper(app) {
            override fun getNoBackupFilesDir(): File {
                if (Looper.myLooper() == Looper.getMainLooper()) pathReadOnMain.set(true)
                return directory
            }
        }
        val file = File(directory, FAVORITES_DATABASE_NAME)

        suspend fun open() = SqliteFavoritesRepository(context).also {
            stores += it
            it.load()
        }

        fun database() = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)

        fun sidecars() = directory.listFiles().orEmpty().filter {
            it.name in listOf("${file.name}-journal", "${file.name}-wal", "${file.name}-shm")
        }

        suspend fun seed(count: Int, station: (String) -> RadioStation): Int = withContext(Dispatchers.IO) {
            var bytes = 0
            database().use { database ->
                database.beginTransaction()
                try {
                    database.compileStatement(
                        "INSERT INTO favorites (station_id, name, stream_url, artwork_url, tags_json, payload_bytes)" +
                            " VALUES (?, ?, ?, ?, ?, ?)",
                    ).use { insert ->
                        repeat(count) { index ->
                            val record = requireNotNull(FavoriteRecord.normalize(station("seed-${index.toString().padStart(4, '0')}")))
                            insert.bindString(1, record.station.id)
                            insert.bindString(2, record.station.name)
                            insert.bindString(3, record.station.streamUrl)
                            val artwork = record.station.faviconUrl
                            if (artwork == null) insert.bindNull(4) else insert.bindString(4, artwork)
                            insert.bindString(5, record.tagsJson)
                            insert.bindLong(6, record.payloadBytes.toLong())
                            insert.executeInsert()
                            bytes += record.payloadBytes
                        }
                    }
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
            }
            bytes
        }

        suspend fun close() {
            stores.forEach { it.close() }
        }
    }

    private suspend fun concurrently(
        firstStore: FavoritesRepository,
        secondStore: FavoritesRepository,
        left: RadioStation,
        right: RadioStation,
    ) =
        coroutineScope {
            val first = async(Dispatchers.Default) { firstStore.add(left) }
            val second = async(Dispatchers.Default) { secondStore.add(right) }
            listOf(first.await(), second.await())
        }

    private fun station(id: String) = RadioStation(id, "Same display name", "https://radio.example.org/live")

    private fun largeStation(id: String) = station(id).copy(
        streamUrl = "https://radio.example.org/" + "a".repeat(7800),
        faviconUrl = "https://artwork.example.org/" + "x".repeat(7800),
    )
}
