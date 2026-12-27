package io.github.grzesiekkedzior.tunescape.data.updates

import android.content.Context
import androidx.annotation.WorkerThread
import java.io.File
import java.io.IOException

/** One process owner. Each value has an independent atomic replacement on the same filesystem. */
internal class UpdateStorage(private val context: Context, private val directory: String = "updates") {
    private val root by lazy { File(context.noBackupFilesDir, directory) }

    @WorkerThread
    fun read(key: String): Any? {
        val file = File(root, key)
        if (!file.exists()) return null
        val value = file.readText()
        return if (key == AUTOMATIC) value.toBooleanStrictOrNull() else value
    }

    @WorkerThread
    fun commit(key: String, value: Any): Boolean {
        if (!root.isDirectory && !root.mkdirs()) return false
        val temporary = File(root, "$key.tmp")
        return try {
            temporary.outputStream().use {
                it.write(value.toString().toByteArray())
                it.fd.sync()
            }
            temporary.renameTo(File(root, key))
        } catch (_: IOException) {
            false
        } finally {
            temporary.delete()
        }
    }
}
