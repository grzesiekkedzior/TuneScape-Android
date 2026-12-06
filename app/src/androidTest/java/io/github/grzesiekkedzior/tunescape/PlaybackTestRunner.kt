package io.github.grzesiekkedzior.tunescape

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import io.github.grzesiekkedzior.tunescape.playback.ExoPlayerPlaybackEngine

class PlaybackTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader, className: String, context: Context): Application =
        super.newApplication(cl, PlaybackTestApplication::class.java.name, context)
}

internal class PlaybackTestApplication : TuneScapeApplication() {
    var engineForTest: (() -> ExoPlayerPlaybackEngine)? = null

    override fun createPlaybackEngine(): ExoPlayerPlaybackEngine =
        engineForTest?.invoke() ?: super.createPlaybackEngine()
}
