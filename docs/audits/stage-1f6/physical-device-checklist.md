# Owner verification on physical Android devices

Use an owner-authorized device and a controlled radio source. Record device and Android build, app variant, charging state, connection type, accessories and timestamps. Do not retain audio recordings, credentials, complete stream URLs or queries in audit evidence.

1. Cold-launch the app on a supported device, check normal catalog and eligible artwork, and confirm the absence of a playback session until explicit Play. Try Search, a country and a long list continuation. Rotate the device and return from Home.
2. Play MP3 over HTTP and HTTPS, then AAC ADTS over HTTPS. Confirm audible output, station switching, Pause, Resume, Stop, media card and lock-screen controls. Verify presentation and notification cleanup after Stop.
3. Check speaker, wired headset and Bluetooth. Use accessory media keys and disconnect the enabled route. Verify the noisy-output and transient or permanent focus behavior with another audio app. Include ducking and Stop during suppression.
4. On battery with normal optimization settings, lock the screen and observe uninterrupted progress on a controlled live source. Record actual idle or suspend entry independently of screen state. Record any buffering, reconnect and expected shutdown. Repeat the relevant portion while switching from Wi-Fi to cellular and back where supported.
5. In an authorized lab session, terminate the app while connecting, playing and paused, then relaunch. Confirm fresh catalog loading and no automatically restored station, player or notification. Repeat on a minimum Android 24–27 runtime for the BitmapFactory image path, and on API 28 and 33 for the decoder and notification boundaries.

Capture observed results and open defects by device. Emulator results do not cover the physical router, accessory or vendor power policy.
