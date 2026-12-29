# Android compatibility and physical test plan

| API | Installed runtime | Static API and manifest review | Runtime evidence |
| --- | --- | --- | --- |
| 24 | Absent | App min SDK 24. Default-network callback is available at API 24. API 28 trust API stays guarded. Legacy MediaSession keys need verification when the platform does not expose a caller identity. | NOT VERIFIED |
| 28 | Absent | Platform `MediaSessionManager` trust lookup is gated at API 28. Foreground service permission applies, and the session Activity uses an immutable PendingIntent. | NOT VERIFIED |
| 33 | Absent | The app uses the platform media-session exemption for notifications. The app manifest requests no notification runtime permission. | NOT VERIFIED |
| 34 | Absent | The service declares `mediaPlayback` and the corresponding foreground-service permission. | NOT VERIFIED |
| 35 | Absent | Audio focus and background foreground-start restrictions apply. The session has a start-denial callback and the engine relinquishes focus on stop and destruction. | NOT VERIFIED |
| 37 | Google APIs Play Store image, x86_64 | Only installed AVD. This image does not imply a Google Play Services requirement in the application graph. | PASS for the 69 connected JUnit cases, four process-death phases and the controlled screen-off workload. Physical suspend and headset routes remain unverified. [Cases](android-tests.tsv) · [Process results](process-death.tsv) · [Soak trace](probe-observations.txt) |

No additional image was installed. An AOSP image is preferable where it exists for the intended ABI. The SDK at validation time lacked the standalone `cmdline-tools/latest` package. With owner approval, enable **Android SDK Command-line Tools (latest)** in Android Studio under **Tools → SDK Manager → SDK Tools**. Then list SDK packages and install the exact package string returned by `sdkmanager`. The following Windows commands select the packages without hardcoding unavailable ABIs. This example starts a disposable validation AVD after selecting the package ID.

```powershell
& "$env:ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager.bat" --list |
    Select-String 'system-images;android-(24|28|33|34|35|37)(\.0)?;'
$image = Read-Host 'Approved system-images package ID from the list'
& "$env:ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager.bat" $image
& "$env:ANDROID_HOME/cmdline-tools/latest/bin/avdmanager.bat" create avd --name TuneScape-api-check --package $image
& "$env:ANDROID_HOME/emulator/emulator.exe" -avd TuneScape-api-check -read-only -no-snapshot
```

In a second terminal select the test emulator by its ADB serial and first verify `ro.build.version.sdk`. Run `.\gradlew.bat --no-build-cache connectedDebugAndroidTest`. Tests relying on the API 34 standard-error descriptor are internally gated. The independent process and soak script targets the verified API 37 AVD. [Android SDK manager](https://developer.android.com/tools/sdkmanager) · [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types#media) · [Notification exemption](https://developer.android.com/develop/ui/compose/notifications/notification-permission#exemptions) · [Audio focus](https://developer.android.com/media/optimize/audio-focus)

## Physical-device plan

1. Use a minimum-API device or emulator and one recent retail device. Use device-owned headphones and a controlled, owner-authorized MP3/AAC fixture. First observe connection, decoder output, notification, lock-screen metadata and Play/Pause/Stop. Include wired keys, Bluetooth AVRCP, disconnect and route replacement.
2. Record Android build, hardware, permission state and whether the system is charging. Run at least 30 minutes with the screen locked on Wi-Fi and follow with a cellular-to-Wi-Fi route change. Capture app audio counters, underruns, reconnects, `dumpsys power`, `dumpsys deviceidle`, app PID and before/after socket and memory observations. Record how much time the device actually spends idle or suspended.
3. Use a second app to request audio focus, including transient loss, ducking and permanent loss. Check the five-second cap, expected recovery, noisy-output behavior and controlled disconnect on permanent loss. Verify that focus recovery after an explicit Pause or Stop does not initiate a connection.
4. Repeat termination while Connecting, Buffering, Playing and Paused. Keep `SIGKILL`, service destruction, task removal, force-stop and reboot as separate trials. After relaunch check the absent service, inactive notification, fresh explicit playback and application-attributed network counters.
5. Keep `WAKE_MODE_NONE` as the test baseline. If suspend interrupts decoding or sockets, propose `WAKE_MODE_LOCAL` with `WAKE_LOCK` for owner review. Measure the incremental battery cost and verify that locks release on Pause, Stop and destroy. Consider network wake mode only for repeated Wi-Fi failures on affected devices. The app uses no battery-exemption request.
