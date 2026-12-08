package io.github.grzesiekkedzior.tunescape.data.artwork

import android.system.ErrnoException
import android.system.Os
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

internal const val ARTWORK_DISK_BUDGET = 32L * 1_024 * 1_024
internal const val ARTWORK_MAX_AGE = 7L * 24 * 60 * 60 * 1_000
internal const val ARTWORK_CACHE_DIRECTORY = "station-artwork-v1"
private const val ENTRY_LIMIT = 512
private const val HEADER_BYTES = 12L
private const val CACHE_SIGNATURE = 0x54534131

internal data class ArtworkDiskEntry(val bytes: ByteArray, val createdAt: Long)

internal class ArtworkDiskCache(
    private val directory: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val budget: Long = ARTWORK_DISK_BUDGET,
    private val replace: (File, File) -> Unit = { from, to -> Os.rename(from.path, to.path) },
) {
    private val keyPattern = Regex("[0-9a-f]{64}")
    private var initialized = false

    @Synchronized
    fun read(key: String): ArtworkDiskEntry? {
        val file = fileFor(key)
        if (!initialize() || !file.isFile) return null
        val now = clock()
        val entry = try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val created = readHeader(input, file, now)
                if (created == null) null else {
                    val bytes = ByteArray((file.length() - HEADER_BYTES).toInt())
                    input.readFully(bytes)
                    if (input.read() == -1) ArtworkDiskEntry(bytes, created) else null
                }
            }
        } catch (_: IOException) {
            null
        }
        if (entry == null) file.delete() else file.setLastModified(now)
        return entry
    }

    @Synchronized
    fun write(key: String, entry: ArtworkDiskEntry) {
        val destination = fileFor(key)
        val now = clock()
        val size = entry.bytes.size + HEADER_BYTES
        if (entry.bytes.isEmpty() || entry.bytes.size > MAX_DISK_IMAGE ||
            size > budget || !freshArtwork(entry.createdAt, now) || !initialize()
        ) return
        val temporary = File(directory, "$key.tmp")
        try {
            FileOutputStream(temporary).use { stream ->
                val output = DataOutputStream(stream.buffered())
                output.writeInt(CACHE_SIGNATURE)
                output.writeLong(entry.createdAt)
                output.write(entry.bytes)
                output.flush()
                stream.fd.sync()
            }
            // Reserve capacity before publishing the replacement. One bounded temp may coexist.
            if (prune(budget - size, ENTRY_LIMIT - 1, exclude = destination)) {
                replace(temporary, destination)
                destination.setLastModified(now)
            }
        } catch (_: IOException) {
            // Disk cache is optional.
        } catch (_: ErrnoException) {
            // The previous entry, if any, remains usable.
        } finally {
            temporary.delete()
        }
    }

    @Synchronized
    fun remove(key: String) {
        fileFor(key).delete()
    }

    @Synchronized
    fun bytesUsed(): Long = directory.listFiles().orEmpty().filter(::isEntry).sumOf(File::length)

    private fun initialize(): Boolean {
        if (!directory.isDirectory && !directory.mkdirs()) return false
        if (!initialized) {
            directory.listFiles().orEmpty()
                .filter { it.name.endsWith(".tmp") && keyPattern.matches(it.nameWithoutExtension) }
                .forEach { it.delete() }
            prune(budget, ENTRY_LIMIT, validateAt = clock())
            initialized = true
        }
        return true
    }

    private fun fileFor(key: String): File {
        require(keyPattern.matches(key))
        return File(directory, "$key.png")
    }

    private fun isEntry(file: File): Boolean =
        file.isFile && file.extension == "png" && keyPattern.matches(file.nameWithoutExtension)

    private fun prune(target: Long, maxEntries: Int, exclude: File? = null, validateAt: Long? = null): Boolean {
        val files = directory.listFiles().orEmpty().filter { it != exclude && isEntry(it) }
            .sortedWith(compareBy(File::lastModified, File::getName))
        var remaining = files.sumOf(File::length)
        var entries = files.size
        for (file in files) {
            val size = file.length()
            val valid = validateAt == null || validEntry(file, validateAt)
            if ((!valid || remaining > target || entries > maxEntries) && file.delete()) {
                remaining -= size
                entries--
            }
        }
        return remaining <= target && entries <= maxEntries
    }

    private fun validEntry(file: File, now: Long): Boolean = try {
        DataInputStream(file.inputStream().buffered()).use { readHeader(it, file, now) != null }
    } catch (_: IOException) {
        false
    }

    private fun readHeader(input: DataInputStream, file: File, now: Long): Long? {
        if (file.length() !in (HEADER_BYTES + 1)..(HEADER_BYTES + MAX_DISK_IMAGE)) return null
        if (input.readInt() != CACHE_SIGNATURE) return null
        return input.readLong().takeIf { freshArtwork(it, now) }
    }
}

internal fun freshArtwork(createdAt: Long, now: Long): Boolean =
    createdAt in 1..now && now - createdAt < ARTWORK_MAX_AGE
