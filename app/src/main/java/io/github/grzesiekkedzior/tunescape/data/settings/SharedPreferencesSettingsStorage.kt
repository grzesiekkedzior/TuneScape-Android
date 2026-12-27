package io.github.grzesiekkedzior.tunescape.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.WorkerThread

internal const val SETTINGS_FILE = "tunescape_settings"
internal const val THEME_KEY = "theme_id_v1"
internal const val STATION_INTERACTION_KEY = "station_interaction_v1"
internal const val ARTWORK_ENABLED_KEY = "artwork_enabled_v1"

internal class SharedPreferencesSettingsStorage(
    context: Context,
    name: String = SETTINGS_FILE,
) : SettingsStorage {
    private val preferences by lazy { context.getSharedPreferences(name, Context.MODE_PRIVATE) }
    private val unconfirmed = mutableMapOf<String, Any?>()

    @WorkerThread
    override fun readThemeValue(): Any? = preferences.all[THEME_KEY]

    @WorkerThread
    override fun commitTheme(id: String): Boolean = commitValue(THEME_KEY, id)

    @WorkerThread
    override fun readInteractionValue(): Any? = preferences.all[STATION_INTERACTION_KEY]

    @WorkerThread
    override fun commitInteraction(id: String): Boolean = commitValue(STATION_INTERACTION_KEY, id)

    @WorkerThread
    override fun readArtworkValue(): Any? = preferences.all[ARTWORK_ENABLED_KEY]

    @WorkerThread
    override fun commitArtwork(enabled: Boolean): Boolean = commitValue(ARTWORK_ENABLED_KEY, enabled)

    @WorkerThread
    fun readValue(key: String): Any? = preferences.all[key]

    @WorkerThread
    @Synchronized
    fun commitValue(key: String, value: Any): Boolean {
        val editor = preferences.edit()
        // SharedPreferences can retain a failed edit in memory and include it in a later disk write.
        for ((dirtyKey, confirmedValue) in unconfirmed) {
            if (dirtyKey != key) editor.restore(dirtyKey, confirmedValue)
        }
        if (key !in unconfirmed) unconfirmed[key] = preferences.all[key]
        editor.restore(key, value)
        val saved = editor.commit()
        if (saved) unconfirmed.clear()
        return saved
    }

    private fun SharedPreferences.Editor.restore(key: String, value: Any?) {
        when (value) {
            null -> remove(key)
            is String -> putString(key, value)
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }
}
