package io.github.grzesiekkedzior.tunescape.ui.theme

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import io.github.grzesiekkedzior.tunescape.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class ThemeId(val id: String, @StringRes val title: Int) {
    System("system", R.string.theme_system),
    Dark("dark", R.string.theme_dark),
    Classic("classic", R.string.theme_classic),
    Cyberpunk("cyberpunk", R.string.theme_cyberpunk),
    Nordic("nordic", R.string.theme_nordic),
    Graphite("graphite", R.string.theme_graphite),
    Ivory("ivory", R.string.theme_ivory),
    Obsidian("obsidian", R.string.theme_obsidian),
}

internal class ThemeSelectionViewModel : ViewModel() {
    private val current = MutableStateFlow(ThemeId.Dark)
    val selected = current.asStateFlow()

    fun select(theme: ThemeId) {
        current.value = theme
    }
}
