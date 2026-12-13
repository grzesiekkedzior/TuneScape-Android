package io.github.grzesiekkedzior.tunescape.data.artwork

import android.os.Build
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructStat
import androidx.annotation.RequiresApi
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.DirectoryIteratorException
import java.nio.file.Files

internal const val ARTWORK_DISK_BUDGET = 32L * 1_024 * 1_024
internal const val ARTWORK_MAX_AGE = 7L * 24 * 60 * 60 * 1_000
internal const val ARTWORK_CACHE_DIRECTORY = "station-artwork-v1"
private const val ENTRY_LIMIT = 512
private const val SCAN_LIMIT = ENTRY_LIMIT + 1
private const val HEADER_BYTES = 12L
private const val CACHE_SIGNATURE = 0x54534131

internal data class ArtworkDiskEntry(val bytes: ByteArray, val createdAt: Long)
internal data class ArtworkDiskUsage(val bytes: Long, val entries: Int)
internal data class ArtworkDiskClear(val complete: Boolean, val usage: ArtworkDiskUsage?)

internal class ArtworkDiskCache(
    private val directory: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val budget: Long = ARTWORK_DISK_BUDGET,
    private val replace: (File, File) -> Unit = { from, to -> Os.rename(from.path, to.path) },
) {
    private val keyPattern = Regex("[0-9a-f]{64}")
    private var initialized = false

    @Synchronized
    fun read(key: String, eligible: () -> Boolean = { true }): ArtworkDiskEntry? {
        val file = fileFor(key)
        if (!eligible() || !initialize() || !isEntry(file)) return null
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
        if (!eligible()) return null
        if (entry == null) file.delete() else file.setLastModified(now)
        return entry
    }

    @Synchronized
    fun write(key: String, entry: ArtworkDiskEntry, eligible: () -> Boolean = { true }) {
        val destination = fileFor(key)
        val now = clock()
        val size = entry.bytes.size + HEADER_BYTES
        if (entry.bytes.isEmpty() || entry.bytes.size > MAX_DISK_IMAGE ||
            size > budget || !freshArtwork(entry.createdAt, now) || !eligible() || !initialize()
        ) return
        val temporary = File(directory, "$key.tmp")
        if (inspect { stat(temporary)?.let { OsConstants.S_ISREG(it.st_mode) } ?: true } != true) return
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
            if (eligible() && prune(budget - size, ENTRY_LIMIT - 1, exclude = destination) && eligible()) {
                replace(temporary, destination)
                // Readers and clearing share this monitor. A rename overtaken by invalidation is never visible to them.
                if (eligible()) destination.setLastModified(now) else destination.delete()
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
    fun remove(key: String, eligible: () -> Boolean = { true }) {
        if (eligible() && isDirectory() && isEntry(fileFor(key))) fileFor(key).delete()
    }

    @Synchronized
    fun bytesUsed(): Long = measure()?.bytes ?: 0L

    @Synchronized
    fun measure(): ArtworkDiskUsage? = inspect {
        val owned = ownedFiles() ?: return@inspect null
        var bytes = 0L
        var entries = 0
        for (file in owned) {
            val status = stat(file) ?: continue
            if (!OsConstants.S_ISREG(status.st_mode)) return@inspect null
            bytes += status.st_size
            if (file.extension == "png") entries++
        }
        ArtworkDiskUsage(bytes, entries)
    }

    @Synchronized
    fun clear(): ArtworkDiskClear {
        val complete = inspect {
            val owned = ownedFiles() ?: return@inspect false
            var deleted = true
            for (file in owned) {
                if (stat(file) == null) continue
                if (!isRegular(file) || !file.delete()) deleted = false
            }
            deleted
        } ?: false
        val usage = measure()
        return ArtworkDiskClear(complete && usage?.bytes == 0L && usage.entries == 0, usage)
    }

    private fun initialize(): Boolean {
        if (!isDirectory() && (directory.exists() || !directory.mkdirs() || !isDirectory())) return false
        if (!initialized) {
            val owned = inspect { ownedFiles() } ?: return false
            owned.filter { it.extension == "tmp" && isRegular(it) }.forEach { it.delete() }
            if (!prune(budget, ENTRY_LIMIT, validateAt = clock())) return false
            initialized = true
        }
        return true
    }

    private fun fileFor(key: String): File {
        require(keyPattern.matches(key))
        return File(directory, "$key.png")
    }

    private fun isEntry(file: File): Boolean =
        file.extension == "png" && keyPattern.matches(file.nameWithoutExtension) && isRegular(file)

    private fun isRegular(file: File) = inspect { stat(file)?.let { OsConstants.S_ISREG(it.st_mode) } } == true

    private fun isDirectory() = inspect { stat(directory)?.let { OsConstants.S_ISDIR(it.st_mode) } } == true

    private fun stat(file: File): StructStat? = try {
        Os.lstat(file.path)
    } catch (failure: ErrnoException) {
        if (failure.errno == OsConstants.ENOENT) null else throw failure
    }

    private inline fun <T> inspect(block: () -> T): T? = try {
        block()
    } catch (_: IOException) {
        null
    } catch (_: ErrnoException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun ownedFiles(): List<File>? {
        val status = stat(directory) ?: return emptyList()
        if (!OsConstants.S_ISDIR(status.st_mode)) return null
        val files = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            listBounded()
        } else {
            // API 24–25 have no DirectoryStream. The private cache limits its own file count.
            directory.listFiles()?.take(SCAN_LIMIT + 1) ?: return null
        }
        if (files.size > SCAN_LIMIT) return null
        return files.filter { it.extension in setOf("png", "tmp") && keyPattern.matches(it.nameWithoutExtension) }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun listBounded(): List<File> = try {
        Files.newDirectoryStream(directory.toPath()).use { entries ->
            entries.asSequence().take(SCAN_LIMIT + 1).map { it.toFile() }.toList()
        }
    } catch (failure: DirectoryIteratorException) {
        throw failure.cause ?: IOException("Artwork cache directory could not be enumerated")
    }

    private fun prune(target: Long, maxEntries: Int, exclude: File? = null, validateAt: Long? = null): Boolean {
        val files = inspect { ownedFiles() }?.filter { it != exclude && isEntry(it) } ?: return false
        val ordered = files
            .sortedWith(compareBy(File::lastModified, File::getName))
        var remaining = files.sumOf(File::length)
        var entries = files.size
        for (file in ordered) {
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
