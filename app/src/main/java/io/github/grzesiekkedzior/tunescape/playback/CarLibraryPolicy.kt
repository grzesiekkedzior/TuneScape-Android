package io.github.grzesiekkedzior.tunescape.playback

import java.security.MessageDigest

internal object CarLibraryPolicy {
    const val ROOT = "radio:root"
    const val FAVORITES = "radio:favorites"
    const val POPULAR = "radio:popular"
    const val COUNTRIES = "radio:countries"
    const val GENRES = "radio:genres"
    const val PAGE_SIZE = 50
    const val DIRECTORY_WINDOW = PAGE_SIZE - 1
    const val MAX_RESULTS = 50
    const val MAX_STORED_STATIONS = 256
    const val MAX_DIRECTORY_OFFSET = 5_000
    const val REFERENCE_LIFETIME_MS = 15 * 60_000L

    fun stationId(id: String): String = "station:" + MessageDigest.getInstance("SHA-256")
        .digest(id.toByteArray(Charsets.UTF_8)).toHexString()

    fun isStationId(id: String) = id.length == 72 && id.startsWith("station:") &&
        id.substring(8).all { it in '0'..'9' || it in 'a'..'f' }

    fun searchQuery(raw: String): String? = raw.takeIf {
        it.length <= 128 && it.none(Char::isISOControl) && !it.contains("://")
    }?.trim()?.takeIf { it.length >= 2 }

    /** The host may not implement pagination. More nodes keep every directory entry reachable. */
    fun directoryOffset(id: String, root: String): Int? {
        if (id == root) return 0
        val suffix = id.takeIf { it.startsWith("$root:") }?.substringAfterLast(':') ?: return null
        return suffix.takeIf { it.length in 1..4 && it.all(Char::isDigit) }?.toIntOrNull()?.takeIf {
            it in DIRECTORY_WINDOW..MAX_DIRECTORY_OFFSET && it % DIRECTORY_WINDOW == 0 && id == "$root:$it"
        }
    }

    fun <T> page(items: List<T>, page: Int, pageSize: Int): List<T>? {
        if (page < 0 || pageSize <= 0) return null
        val offset = page.toLong() * pageSize
        if (offset >= items.size) return emptyList()
        return items.subList(offset.toInt(), minOf(items.size.toLong(), offset + minOf(pageSize, PAGE_SIZE)).toInt())
    }
}

/** Main-looper admission for bounded asynchronous library work, shared across controllers. */
internal class CarRequestGate(private val now: () -> Long) {
    private val starts = ArrayDeque<Long>()
    private var running = 0

    fun acquire(): Boolean {
        val time = now()
        while (starts.isNotEmpty() && time - starts.first() >= 10_000) starts.removeFirst()
        if (running >= 4 || starts.size >= 32) return false
        starts.addLast(time)
        running++
        return true
    }

    fun release() {
        check(running > 0)
        running--
    }
}
