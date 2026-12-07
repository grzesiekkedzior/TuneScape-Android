# Stage 1E — Playback lifecycle and regression audit

## Baseline and verdict

The working tree was clean on `feature/architecture-foundation`. The starting commit was `94c672912bfb79a531a94be7164e84aa65f5b7f9`, which contains Stage 1D.3. The starting suites were rerun in a separate checkout and reported 170 JVM and 60 Android API 37 cases with zero failures, errors or skips. Stage 1D.3's conditional acceptance and its evidence remain historical records. [Test counts](../audits/stage-1e/test-counts.tsv) · [Task results](../audits/stage-1e/build.tsv)

Stage 1E is **PARTIAL PASS**. The audited implementation is suitable for owner review before Stage 1F. Runtime acceptance across the supported Android range and physical hardware remains open. This assessment applies to the recorded executable paths and environments. It confers no broader security certification.

## Architecture, findings and corrections

The app and system routes share one operation queue and one service-owned ExoPlayer. The operation generation owns the active stream, watchdog, focus timer and reconnect work. MediaSession exposes restricted transport to trusted callers and confines private station selection and snapshots to the verified application identity. Destination checking operates at URL resolution, DNS and socket connect, and on every redirect. [Architecture and findings](../audits/stage-1e/findings.md) · [State transitions](../audits/stage-1e/state-transitions.md) · [Regression coverage](../audits/stage-1e/coverage.md)

| Severity | Production correction | Reason and regression |
| --- | --- | --- |
| Medium | `PlaybackOperations.suppressed` owns one timeout for continuous suppression. | A reason change previously restarted the five-second timeout. The new virtual-time test failed against the Stage 1D.3 code and passes with the correction. [Baseline failure](../audits/stage-1e/red-focus.tsv) |
| Medium | `PlaybackSessionService.updateLifetime`, `ExoPlayerPlaybackEngine.expirePause` and `PlaybackOperations.expirePause` expire only the retained user-pause snapshot on the serialized queue. | A stop queued by the old service timer could run after Resume or after a new Pause. Queue-order tests cover expiration first, Resume first and a distinct later pause of the same station. |
| Medium | `SessionPlaybackController` retains its last service observation across disconnection or close, and `PlaybackSessionProtocol.decodeState` rejects missing or unknown phases. | A disconnected controller could publish fabricated Idle while the service was playing. Android coverage distinguishes the historical observation from connection validity and checks that another live controller can Stop. |

There were no critical or high-severity production findings in the reviewed paths. Legacy platform media-key attribution on API 24–27 is an open low-severity compatibility item. An interrupted platform DNS lookup can finish on a bounded worker after cancellation, and the canceled generation cannot open a route. The separate pre-existing build-time risk from the Guava-derived code embedded in Kotlin Compiler Embeddable 2.4.21 remains open. [Stage 1D.2B](STAGE-1D.2B.md#embedded-kotlin-compiler-copy)

## Lifecycle, authorization and transport

The Android suite exercises the real Activity, MediaController and private service with a controlled stream fixture. The review distinguishes a bound service from the foreground flag, started lifetime and notification availability. The foreground-start denial callback requests Stop in source. Denial on a real restricted start and the behavior of legacy callers on unavailable versions remain open. The Android runtime checks use shell-dispatched media keys. Physical controls, real ducking, becoming-noisy intent delivery and lock-screen behavior require separate observations.

On API 37 the service promoted during Connecting and Buffering, continued in the background after Activity and task removal and demoted on Pause while its media notification remained available. The paused notification expiration case ran for 62.104 seconds including setup and teardown. At expiration the second controller remained bound to Idle, its ordinary Resume made no second request, and the notification was removed. System Stop during Connecting and Buffering closed the pending call and removed the foreground flag and notification. Activity recreation during Buffering kept the same owner and request. The system Play/Pause toggle with the Activity controller closed paused and resumed with a fresh stream. The boundary ordering at expiration was exercised deterministically on the engine queue. [Android cases](../audits/stage-1e/android-tests.tsv) · [Transition matrix](../audits/stage-1e/state-transitions.md)

The shell UID independently verifies that the unexported service rejects direct access. Same-app negative tests cover malformed, absent, mistyped and oversized station fields and assert zero controlled network calls. The transport suite checks range validation, rebinding, redirect restrictions, TLS failures, bounded headers, DNS cancellation, a controlled pending TCP connect, decoder failures and reconnect exhaustion. The app snapshot and platform metadata omit the source URI. A separate external controller APK and a real black-holed TCP connection remain unverified. [Test coverage](../audits/stage-1e/coverage.md)

The API 37 renderer decoded both MP3 and AAC-LC over HTTP and HTTPS on nonstandard ports. The tests observed a new call after Resume, stream closure after Pause and Stop, a playable HTTP-to-HTTPS upgrade and a 904 ms preparation-watchdog measurement in the shortened test policy. The production reconnect schedule remains 1, 2 and 4 seconds with three attempts and a reset after 60 seconds of stable playing. [Renderer evidence](../audits/stage-1e/renderer.txt)

## Stress and service resource observations

The deterministic suite executed 100 playback cycles, 100 replacements and 100 repeated Play commands against an existing attempt. The checks verify that there is at most one active output and one generation-owned watchdog and that late callbacks and canceled scheduled tasks cannot reopen retired streams. The real API 37 service test completed 50 bind/unbind and 50 pending-bind cancellation iterations. One engine owned the workload, and the test observed zero owners and zero calls after release. Across the binding samples, file descriptors were 156, 156 and 154, while thread counts were 53, 53 and 52. PSS increased from 140,714 to 142,317 kB and native allocated memory from 18,479,168 to 18,544,448 bytes. Cumulative process CPU advanced by 316 ms. These are instrumented-process samples. Allocator retention, delayed GC and caches can affect the measurements. The samples alone cannot establish leak absence. [Binding measurements](../audits/stage-1e/bindings.tsv)

Pool eviction and resolver closure remain explicit on attempt retirement. The service unregisters session listeners and network observation on destruction, and cancels its job scope. The tests observe stream completion and engine release at the app boundary. They do not use platform-wide socket counts as a measure of active playback ownership.

## Active process termination and recovery

Four separately armed API 37 probes observed `Connecting`, `Buffering`, `Playing` and `Paused` in the real service before the external host sent `SIGKILL` to the verified TuneScape PID via same-UID `run-as`. In all four cases the process and service were absent before relaunch, and an explicit Activity launch produced a new PID. The playback service stayed absent and app UID receive/transmit counters had zero delta over the 10-second relaunch observation in each case. The expected instrumentation termination message came from killing the process. Each later probe started streaming only after a new controlled app command. `START_NOT_STICKY` and no playback restoration are preserved. [Process evidence](../audits/stage-1e/process-death.tsv)

Force-stop resets the disposable fixture before an independent case. Separate Android tests exercise task removal and service destruction. System-initiated low-memory kill selection, device reboot and more prolonged relaunch traffic were outside this measurement.

To repeat the probes, start a fresh read-only API 37 emulator and build the main and test APKs with `assembleDebug` and `assembleDebugAndroidTest`. Run the following from the repository root with `ANDROID_HOME` set. Supply the actual emulator serial and use a new output directory. With `--process-only` the host skips the continuous playback test.

```powershell
python docs/audits/stage-1e/run-device-probes.py emulator-5576 .gradle/stage-1e/repeat `
  --apk app/build/outputs/apk/debug/app-debug.apk `
  --test-apk app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

## Wake management and platform coverage

The engine explicitly uses `WAKE_MODE_NONE`. Media3 1.11.1's `ExoPlayer.Builder` defaults to this mode. `ExoPlayerImpl.setWakeMode` enables the CPU lock for `WAKE_MODE_LOCAL` and both the CPU lock and a Wi-Fi lock for `WAKE_MODE_NETWORK`. `updateWakeAndWifiLock` holds eligible locks during play-requested buffering and ready states and clears them for idle and ended states. The CPU policy also checks renderer sleeping. An explicit mode sets the builder's `wakeModeSet` flag. The production merged manifest continues to omit `WAKE_LOCK`.

Foreground promotion and screen-off operation exercise a different platform behavior from CPU suspend and device idle. A foreground-service check alone cannot justify a wake-lock change. The installed API 37 AVD uses a Google Play system image. API 24, 28, 33, 34 and 35 and retail hardware were unavailable. The matrix gives static checks, commands to acquire approved AOSP images and controlled hardware trials. Owner approval is required for any proposed wake-mode or permission change. [Android matrix and device plan](../audits/stage-1e/android-matrix.md) · [Media3 wake mode](https://developer.android.com/reference/androidx/media3/exoplayer/ExoPlayer.Builder#setWakeMode(int)) · [Android Doze](https://developer.android.com/training/monitoring-device-state/doze-standby)

### Controlled screen-off soak

The host verified `playbackLifecycleProbe=PASS` after 1,800.012 seconds with the screen off on API 37. The Activity remained stopped with one observer bound. The controlled HTTP MP3 fixture used one request and one active call. The engine reported no non-Playing transition, and minute samples reported zero underruns. The audio decoder counted 68,953 rendered output buffers. After the explicit Stop the probe received the completion event, confirmed a single server request and observed `Released` after closing the controller. [Probe trace](../audits/stage-1e/probe-observations.txt)

| Sample | Engine owners | FDs | Threads | PSS kB | Native allocated bytes | Process CPU ms, cumulative |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Before Play | 1 | 138 | 28 | 145,782 | 16,886,928 | 3,258 |
| 60 seconds | 1 | 168 | 43 | 151,792 | 17,550,032 | 6,207 |
| 900 seconds | 1 | 168 | 44 | 150,016 | 17,573,008 | 28,833 |
| 1,800 seconds | 1 | 168 | 43 | 152,878 | 17,571,456 | 51,192 |
| After Stop | 1 | 146 | 46 | 153,095 | 17,475,232 | 51,274 |
| After controller close and release | 0 | 136 | 39 | 153,123 | 17,422,432 | 51,299 |

The raw `calls=1` fields after Stop and release count a completion already dequeued by the probe. The successful instrumentation result requires that completion and a single request. The test harness now matches the dequeued completion to the sole started call before logging zero. This change affects the audit recorder and leaves the preserved trace and playback code intact. The resource samples include instrumentation and test-server overhead. The 47,934 ms CPU increment from the first to the 1,800-second sample is approximately 2.7% of one CPU during the interval. Post-release samples still include caches, the test server and delayed runtime cleanup.

Power samples show `Asleep` and `ACTIVE` deep idle. An independent sampler also recorded external power (`Powered=true`) and `ACTIVE` light idle. This run covers emulated screen-off playback with `WAKE_MODE_NONE`. Doze entry, unplugged hardware suspend and Wi-Fi behavior during real suspend remain unverified. [Host power samples](../audits/stage-1e/power.tsv) · [Powered and light idle samples](../audits/stage-1e/power-state.tsv)

## Build, package and licensing results

Clean, debug assemble, JVM tests, debug Lint, release assemble and release bundle succeeded with `--no-build-cache` online and on an independent clean offline checkout. `connectedDebugAndroidTest` passed on API 37. The final suites contain 183 JVM and 69 Android cases, totaling 252 distinct cases with zero failures, errors or skips. A comparison by class and test name confirmed that all baseline cases remain present. The 183 offline JVM executions repeat the same JVM suite. Lint reports are at zero errors with 21 online and 14 offline warnings, consistent with Stage 1D.3. These include dependency update advisories, Gson read-result checks, unused resources, a redundant label and the known cleartext base configuration used with guarded stream connections. R8 9.5.29 reports min API 24 and both release outputs were generated. [Task results](../audits/stage-1e/build.tsv) · [Test counts](../audits/stage-1e/test-counts.tsv) · [Android cases](../audits/stage-1e/android-tests.tsv) · [Lint diagnostics](../audits/stage-1e/lint.tsv) · [R8 mapping](../audits/stage-1e/r8.tsv)

| Artifact | Stage 1D.3 online | Stage 1E online | Stage 1E offline |
| --- | ---: | ---: | ---: |
| Unsigned release APK | 3,427,434 B | 3,427,434 B | 3,427,434 B |
| Release AAB | 5,619,292 B | 5,619,643 B | 5,619,574 B |

The production compile/runtime graphs and merged manifests were compared to the accepted stage. No production dependencies, permissions, SDK values or toolchain versions changed. The archives preserve the native shared-library inventory and exclude the test harness and MockWebServer. GPL-3.0-only licensing and third-party notices carry forward without a notice change. [Graphs](../audits/stage-1e/dependency-graphs.tsv) · [Manifests](../audits/stage-1e/manifest.tsv) · [Package sizes and hashes](../audits/stage-1e/packages.tsv) · [Package contents](../audits/stage-1e/package-contents.tsv)

The debug APK is byte-identical across the two Stage 1E builds. The release archive entries have matching CRCs across online and offline except for the AGP-generated version-control metadata. The R8 mappings are byte-identical.

## Privacy

The final debug build displayed the existing greeting on a cold launch. For the 30.002-second API 37 sample, app UID and tag counters each recorded 0 bytes received and sent. Device Wi-Fi capture contained OS packets, with zero Radio Browser DNS/SNI matches and zero font TLS candidates. App-to-Play-Services Binder calls were unobserved, and no font-provider query appeared. The application still configures `setUsePlatformDiagnostics(false)`. Android may still create a MediaMetrics session identifier. These results cover the measured app traffic and the reviewed application flag. [Startup sample](../audits/stage-1e/startup.tsv)

## Acceptance boundary and next stage

The recorded build and regression suites pass. Tests verify generation ownership, Pause/Stop cleanup, fresh Resume, protected destinations, an independently denied caller and active process-death behavior. The audited dependency and manifest configuration is unchanged. The application-level contract is ready for owner review.

The remaining acceptance gaps include Android API 24/28/33/34/35 runtime behavior, true hardware suspend, physical media controls, an independent third-party controller APK, restricted foreground start, real platform ducking/noisy-output behavior, and reboot. The measured stress samples and the source audit provide bounded resource evidence. They cannot exclude slow leaks across device vendors. [Coverage matrix](../audits/stage-1e/coverage.md) · [Physical-device test plan](../audits/stage-1e/android-matrix.md)

Stage 1F can use the current controller contract after the owner accepts the partial result. Production UI should use connection status when displaying the last observed playback state. Physical lifecycle and minimum-API verification remain a separate release requirement.

## Changed files and rollback

- Production Kotlin in `app/src/main/java/io/github/grzesiekkedzior/tunescape/playback/` includes `ExoPlayerPlaybackEngine.kt`, `PlaybackOperations.kt`, `PlaybackSessionProtocol.kt`, `PlaybackSessionService.kt` and `SessionPlaybackController.kt`.
- Existing JVM suites `PlaybackOperationsTest.kt` and `StreamBoundaryTest.kt` add scheduling, stress and checked transport cases. Existing Android files `PlaybackTestRunner.kt` and `PlaybackSessionAndroidTest.kt` add opt-in probe dispatch and real service regressions. `PlaybackLifecycleProbe.kt` is the new Android test source.
- `docs/ARCHITECTURE.md` records the corrected ownership and snapshot behavior. `docs/stages/STAGE-1E.md` records the stage outcome. The audit directory contains `findings.md`, `state-transitions.md`, `coverage.md`, `android-matrix.md` and `run-device-probes.py`.
- Evidence in the same directory includes `android-tests.tsv`, `bindings.tsv`, `build.tsv`, `dependency-graphs.tsv`, `lint.tsv`, `manifest.tsv`, `package-contents.tsv`, `packages.tsv`, `power.tsv`, `power-state.tsv`, `probe-observations.txt`, `process-death.tsv`, `r8.tsv`, `red-focus.tsv`, `renderer.txt`, `startup.tsv` and `test-counts.tsv`.

Before reversing changes, save the current Stage 1E diff including the new files, then check for any later edits. Restore only the tracked paths listed above from `94c672912bfb79a531a94be7164e84aa65f5b7f9` and remove only the new Stage 1E files. If later changes overlap, apply the Stage 1E diff in reverse selectively after review. Keep earlier stages and evidence. Rerun debug assemble, JVM tests, Lint and the available Android suite against the restored sources.
