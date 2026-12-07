package io.github.grzesiekkedzior.tunescape

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnitRunner
import io.github.grzesiekkedzior.tunescape.playback.ExoPlayerPlaybackEngine
import io.github.grzesiekkedzior.tunescape.playback.runPlaybackLifecycleProbe

class PlaybackTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader, className: String, context: Context): Application =
        super.newApplication(cl, PlaybackTestApplication::class.java.name, context)

    override fun onStart() {
        val mode = InstrumentationRegistry.getArguments().getString("playbackLifecycleProbe")
        if (mode == null) {
            super.onStart()
            return
        }
        // The host runs opt-in lifecycle probes separately from the JUnit regression count.
        val result = Bundle()
        try {
            runPlaybackLifecycleProbe(this, mode)
            result.putString("playbackLifecycleProbe", "PASS")
            finish(Activity.RESULT_OK, result)
        } catch (failure: Exception) {
            result.putString("playbackLifecycleProbe", "FAIL: ${failure.javaClass.simpleName}: ${failure.message}")
            finish(Activity.RESULT_CANCELED, result)
        }
    }
}

internal class PlaybackTestApplication : TuneScapeApplication() {
    var engineForTest: (() -> ExoPlayerPlaybackEngine)? = null

    override fun createPlaybackEngine(): ExoPlayerPlaybackEngine =
        engineForTest?.invoke() ?: super.createPlaybackEngine()
}
