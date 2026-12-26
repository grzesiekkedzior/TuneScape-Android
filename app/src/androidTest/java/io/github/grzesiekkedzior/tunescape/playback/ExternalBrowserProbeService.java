package io.github.grzesiekkedzior.tunescape.playback;

import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Process;
import android.os.ResultReceiver;
import android.view.KeyEvent;

/** Test-only platform client, deliberately without the target app UID or any media privilege. */
public final class ExternalBrowserProbeService extends Service {
    private MediaBrowser browser;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) { stopSelf(startId); return START_NOT_STICKY; }
        ResultReceiver result = intent.getParcelableExtra("result");
        MediaSession.Token token = intent.getParcelableExtra("token");
        if (result == null || token == null) { stopSelf(startId); return START_NOT_STICKY; }
        ComponentName target = new ComponentName("io.github.grzesiekkedzior.tunescape",
                "io.github.grzesiekkedzior.tunescape.playback.PlaybackSessionService");
        Bundle evidence = new Bundle();
        evidence.putInt("uid", Process.myUid());
        evidence.putString("package", getPackageName());
        try {
            Intent forged = new Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(target)
                    .setData(Uri.parse("androidx://media3.session/"))
                    .putExtra(Intent.EXTRA_KEY_EVENT, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE));
            evidence.putBoolean("forgedStartDelivered", startService(forged) != null);
        } catch (RuntimeException denied) {
            evidence.putBoolean("forgedStartDelivered", false);
        }
        try {
            MediaController transport = new MediaController(this, token);
            transport.getTransportControls().pause();
            transport.getTransportControls().playFromUri(Uri.parse("https://unauthorized.invalid/stream"), null);
            transport.getTransportControls().sendCustomAction("io.github.grzesiekkedzior.tunescape.STOP_SELECTION", Bundle.EMPTY);
            evidence.putBoolean("transportAttempted", true);
        } catch (RuntimeException denied) {
            evidence.putBoolean("transportAttempted", false);
        }
        browser = new MediaBrowser(this, target, new MediaBrowser.ConnectionCallback() {
            @Override public void onConnected() { finish(false); }
            @Override public void onConnectionFailed() { finish(true); }
            @Override public void onConnectionSuspended() { finish(false); }

            private void finish(boolean rejected) {
                evidence.putBoolean("browserRejected", rejected);
                result.send(0, evidence);
                stopSelf(startId);
            }
        }, null);
        browser.connect();
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        if (browser != null) browser.disconnect();
        super.onDestroy();
    }
}
