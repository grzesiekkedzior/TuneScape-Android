package io.github.grzesiekkedzior.tunescape.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.grzesiekkedzior.tunescape.data.artwork.ArtworkVariant
import io.github.grzesiekkedzior.tunescape.data.artwork.StationArtworkStore

@Composable
internal fun stationLogo(
    store: StationArtworkStore?,
    url: String?,
    visible: Boolean,
    variant: ArtworkVariant = ArtworkVariant.Thumbnail,
): Bitmap? {
    if (store == null || url == null) return null
    val access by store.state.collectAsStateWithLifecycle()
    if (!access.enabled) return null
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val bitmap = remember(store, url, variant, access.generation) { mutableStateOf<Bitmap?>(null) }
    val currentTarget by rememberUpdatedState(access.generation to bitmap)
    if (visible) {
        // Clearing drops the bitmap without restarting an already visible consumer.
        LaunchedEffect(lifecycle, store, url, variant, access.demandRevision) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val (generation, target) = currentTarget
                if (target.value == null) target.value = store.load(url, variant, generation)
            }
        }
    }
    return bitmap.value.takeUnless { access.clearing }
}
