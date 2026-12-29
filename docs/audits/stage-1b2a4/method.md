# Stage 1B.2A.4 measurement method

The builds used an isolated clone at `6c66326e7a8fdbddb0e17c2ce4c8c49a20fec751` and the verified Stage 1B.2A.2 Temurin and Gradle installation. All Gradle task-output caching was disabled. The diagnostic manifests exist only in the clone. The debug APKs for A and C matched the historical Stage 1B.2A.3 control and candidate digests. The runtime classpaths and build-tool classpaths were compared against the Stage 1B.2A.3 resolutions. [Configuration hashes](configurations.txt) · [Graph comparison](graph-verification.tsv)

## What changed between APKs

- **A:** original project configuration.
- **B:** A with one `uses-permission` entry for `android.permission.INTERNET`.
- **C:** pinned catalog aliases and `implementation` declarations for OkHttp 5.5.1, Kotlin Serialization JSON 1.13.0 and Coroutines Android 1.9.0. The dependency supplies the permission and its Startup initializer.
- **D:** C with `tools:node="remove"` on the EmojiCompat initializer's metadata. The provider inherits the original authority and remains nonexported.
- **E:** C with the same merger directive on OkHttp's initializer metadata.
- **F:** the C APK with the Play Services package disabled in the disposable emulator session.
- **I:** idle emulator control. TuneScape was not launched.
- **D-visibility:** the D manifest with an explicit Gradle declaration for the already resolved `androidx.startup:startup-runtime:1.2.0` component. The compile classpath gains access to the manifest provider class. The merged manifests and selected runtime components match D.

The diagnostic merger block for D was placed under `application`. E substitutes `okhttp3.internal.platform.PlatformInitializer` for the metadata name. The merged debug and release XML were parsed to verify the permissions, provider and all initializer names.

```xml
<provider
    android:name="androidx.startup.InitializationProvider"
    android:authorities="${applicationId}.androidx-startup"
    android:exported="false"
    tools:node="merge">
    <meta-data
        android:name="androidx.emoji2.text.EmojiCompatInitializer"
        tools:node="remove" />
</provider>
```

## How runs were measured

1. Boot the existing API 37 Play Store emulator into a read-only session with snapshots disabled. Wait for Android's boot-complete state and a 25-second settling interval. Verify that route lookup selects the active Wi-Fi interface. Reinstall TuneScape in the disposable overlay for the primary matrix. C4 and F4 reused the app UID through a replacement install. C5 and D6 used separate read-only boots of a newly defined AVD with the same installed image and no copied userdata. The AVD base userdata remained unchanged between those boots. System services can populate font caches during boot or the settling interval.
2. Record the debug APK digest, app UID, network permission and the pre-launch UID counters. Use `adb shell dumpsys netstats --poll`, followed by `adb shell dumpsys netstats detail`. Read the cumulative UID row from the detailed `mAppUidStatsMap` table and compare it with UID history `tag=0x0` and the separate `UID tag stats` rows for `0x4006001`. Record a zero when the counter section is present and the UID or tag row is absent. Total and tagged counters overlap.
3. Use `adb shell am force-stop io.github.grzesiekkedzior.tunescape` and start `.MainActivity` with `am start -W`. Confirm a cold launch, inspect the existing greeting in the UI hierarchy and check the crash buffer. Observe a 30-second window from invocation of the launch command. The idle control uses the same window and omits the launch.
4. Record the post-window UID counters, process list, provider dumps, socket snapshots and relevant log events. In instrumented runs, use Perfetto with Binder and Android trace markers to align the app's `FontProvider.query` and the Binder destination process. Run the existing connected test after the startup window to keep that test's activity out of the measured interval.
5. Capture Wi-Fi frames through Netsim's `--pcap` and keep an Ethernet capture as a control for coverage. Align each radio capture to its emulator by AVD name, capture creation and first-frame time and the boot window. Concurrent sessions can share the same Netsim artifact directory. Read Wi-Fi packets from the raw captures or archive entries, then filter the session's IPv4 address and 30-second window. Parse IP length, TCP/UDP metadata, DNS and observable TLS ClientHello SNI. Snapshot remote address, remote port and local port for potential TCP socket UID matches. Compare flow volumes with app and Play Services counters separately. For selected comparisons, normalize the `FontLog` epoch timestamps to observation start and resolve the log PID to its Android process.
6. Shut down the test emulator and discard its session state. The original source checkout and primary emulator configuration are outside the diagnostic edits. Raw trace, logs, captures and APKs were kept outside Git. Only sanitized aggregates, paths to publisher sources and public metadata are included in this audit.

The existing emulator image is Android's production `user` variant. The shell's Perfetto producer list lacked `android.network_packets`. Perfetto still exposed app trace markers and Binder events. The Wi-Fi capture covers the interface the emulator uses. It contains device traffic as well as anything delegated by TuneScape. UID accounting alone cannot establish socket ownership or destinations. [Android emulator networking](https://developer.android.com/studio/run/emulator-networking-advanced) · [Android TrafficStats](https://developer.android.com/reference/android/net/TrafficStats) · [Perfetto tracing](https://perfetto.dev/docs/learning-more/android)

For F, use `pm disable-user --user 0 com.google.android.gms` and force-stop Play Services. Verify disabled package status before and after observation and inspect the process list at the end. Play Services restarted during some attempts. F7 and F8 also stopped and disabled the Play Store package in the disposable overlay before disabling Play Services to reduce update interference. An active Play Services process at the end invalidates the control. The app package and APK are identical to C.
