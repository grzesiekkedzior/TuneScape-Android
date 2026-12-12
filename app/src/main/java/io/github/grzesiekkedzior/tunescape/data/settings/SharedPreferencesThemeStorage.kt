package io.github.grzesiekkedzior.tunescape.data.settings

import android.content.Context
import androidx.annotation.WorkerThread

internal const val SETTINGS_FILE = "tunescape_settings"
internal const val THEME_KEY = "theme_id_v1"

internal class SharedPreferencesThemeStorage(
    context: Context,
    name: String = SETTINGS_FILE,
) : ThemeSettingsStorage {
    private val preferences by lazy { context.getSharedPreferences(name, Context.MODE_PRIVATE) }

    @WorkerThread
    override fun readThemeValue(): Any? = preferences.all[THEME_KEY]

    @WorkerThread
    override fun commitTheme(id: String): Boolean = preferences.edit().putString(THEME_KEY, id).commit()
}
