package io.github.grzesiekkedzior.tunescape.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore

@Composable
internal fun stationLogo(store: StationArtworkStore?, url: String?, visible: Boolean): Bitmap? {
    if (store == null || url == null) return null
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var bitmap by remember(store, url) { mutableStateOf<Bitmap?>(null) }
    if (visible && bitmap == null) {
        LaunchedEffect(lifecycle, store, url) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                bitmap = store.load(url)
            }
        }
    }
    return bitmap
}
