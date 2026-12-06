# Stage 1D.3 — Media session and background playback

**PARTIAL PASS.** The dependency audit, production implementation and all available API 37 and JVM regressions passed. Physical Bluetooth, lock-screen presentation, older legacy media-key behavior and hardware suspend remain unverified.

## Baseline and dependency decision

Work began on clean `feature/architecture-foundation` at `ec441f8a9824dcab3e34557772cdf0aee38767cd`. Stage 1D.2B had been committed. The accepted toolchain is Gradle 9.9.3, Temurin 25.0.5.1+2, AGP 9.5.3, Kotlin and Compose compiler 2.4.21, JVM target 11 and Android min/compile/target SDK 24/37/37. The project still uses Media3 ExoPlayer and the Media3 OkHttp data source 1.11.1 with OkHttp 5.5.1.

The isolated dependency candidate resolved `media3-session:1.11.1`, `lifecycle-service:2.10.0` and `androidx.media:media:1.7.0`. Media3 requests Concurrent Futures 1.2.0 and the selected runtime version moves from 1.1.0 to 1.2.0. Media3 requests Lifecycle Service 2.8.0 and Gradle selects the existing aligned Lifecycle family version 2.10.0. The compile, runtime and test graphs show only these deltas. The four binaries match Google Maven SHA-256 values, source archives and publication metadata. OSV returned no matches for those coordinates on 2026-12-06. The selected artifacts declare Apache-2.0 and the isolated release APK and bundle passed R8. [Artifact evidence](../audits/stage-1d3/artifact-integrity.tsv) · [Resolved delta](../audits/stage-1d3/graph-delta.tsv) · [OSV results](../audits/stage-1d3/osv.tsv) · [Licenses](../licenses/stage-1d3/README.md)

The changed artifacts use Java 8 class files, with no native libraries or ServiceLoader registrations. Media3 Session declares min SDK 23 and compile SDK 36. It contributes `BluetoothValidationActivity` for API 36 and 37 AVRCP validation. This exported, no-display activity is guarded by `android.permission.BLUETOOTH_PRIVILEGED`, immediately finishes if launched and accepts no playback inputs. The app does not request that Bluetooth permission. The added AARs contribute no permissions, services, receivers, initialization providers or Startup entries. The exact unresolved embedded Kotlin Guava issue from Stage 1D.2B remains open. [Publisher manifests](../audits/stage-1d3/publisher-manifest.tsv) · [Archive inspection](../audits/stage-1d3/bytecode.tsv) · [Media3 release notes](https://developer.android.com/jetpack/androidx/releases/media3#1.11.1) · [Kotlin finding](STAGE-1D.2B.md#embedded-kotlin-compiler-copy)

## Ownership and Binder boundary

`PlaybackSessionService` owns the `MediaSession`, the `SessionPlayer` adapter and one `ExoPlayerPlaybackEngine`. `TuneScapeApplication` provides an on-demand factory. The engine is the sole owner of its ExoPlayer, stream transport, operation generations, retry timers, and connectivity observer. A service-wide main-dispatcher scope publishes immutable engine snapshots. Service destruction cancels this scope and releases the session, adapter, engine and network resources on the application looper.

`SimpleBasePlayer` was chosen because it can project the engine snapshot without wrapping the real ExoPlayer. A forwarding player would require auditing the entire underlying command surface, exposing its original media item or overriding its state. This implementation publishes one synthetic, URI-free, display-only item for the selected station. The adapter implements only Play/Pause and Stop, with read access to the current item and metadata. No playlist mutation, seek, prepare, browsing or general item submission is available. The notification reads the display title, station and sanitized live title without artwork. [Media3 player and session integration](https://developer.android.com/media/media3/session/control-playback) · [SimpleBasePlayer API](https://developer.android.com/reference/androidx/media3/common/SimpleBasePlayer)

The service is unexported. The platform media session is published through the system notification using the framework session token. Own-app station selection requires the app's UID, package name and Media3's package-name verification. The in-process notification controller and Android system or platform-trusted controllers can use only the limited transport and metadata surface. The same-app check is also applied when a command arrives. A selected station comes from the same-app command with bounded fields, then enters the existing stream-policy and network path. The lifecycle and retry rules still belong to the engine. Unrecognized or malformed commands have no network effect. The media-button callback separately authorizes the caller because Media3's legacy hardware-key path can bypass connection setup. It requires the app, Android system or verified platform media-control trust. On API 28 and later it can consult the Android `MediaSessionManager` for a verified UID/package pair. Legacy callers without trusted attribution are denied. The adapter never copies the source URI into the media item or state snapshot. [External service refusal](../audits/stage-1d3/external-service.txt)

`SessionPlaybackController` binds asynchronously only when explicitly constructed with a UI lifecycle. It holds the application context, releases pending connection work and connected controllers on lifecycle destruction, and exposes connection status separately. The service supplies the initial snapshot and ordered updates through private per-controller extras. The client uses these snapshots as playback observations and does not compute playback transitions. A recreated Activity can rebind and receive the current snapshot. The greeting creates no controller.

## Playback and Android service lifecycle

Play requires explicit in-app station selection or resumes a paused selection. Pause and Stop both reach the existing engine so they close the network stream and cancel applicable timers. Pause retains station identity, clears ICY metadata and drops foreground execution. Resume creates a fresh validated attempt. Stop clears the selection and metadata, publishes Idle and removes the foreground notification. Audio focus, noisy-output handling, DNS and socket guards, TLS, redirects and bounded reconnects stay in the existing engine.

The service declares `foregroundServiceType="mediaPlayback"`, `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`. Media3 handles standard foreground promotion and notification publication. A platform foreground start denial stops the owned operation. `POST_NOTIFICATIONS` is unnecessary for the media-session exemption. Active playback continues after UI disconnect or task removal. For paused playback, the current notification remains available for up to 60 seconds with no foreground engagement timeout. Idle and error states request service stop and have no media notification. A bound controller can keep the service available until it releases its binding. The service returns `START_NOT_STICKY`, persists no selection and registers no boot or playback-resumption receiver. [Android media playback FGS requirements](https://developer.android.com/develop/background-work/services/fgs/service-types#media) · [Media session notification exemption](https://developer.android.com/develop/ui/compose/notifications/notification-permission#exemptions)

The existing ExoPlayer `WAKE_MODE_NONE` and manifest removal of `WAKE_LOCK` apply. The API 37 emulator's screen-off test supports retaining that configuration for the tested window. It does not measure CPU suspend on physical hardware. Media3 recommends considering `WAKE_MODE_LOCAL` with a foreground service for screen-off audio. That mode uses a CPU wake lock during eligible ready and buffering states. `WAKE_MODE_NETWORK` also addresses specific Wi-Fi conditions on older devices. Physical-device suspend, Doze, vendor behavior and Bluetooth hardware still need device tests. API 24 runtime, older legacy media-key attribution and lock-screen presentation are tracked separately from API 37 instrumentation. [ExoPlayer wake modes](https://developer.android.com/reference/androidx/media3/exoplayer/ExoPlayer.Builder#setWakeMode(int)) · [Platform controller trust](https://developer.android.com/reference/android/media/session/MediaSessionManager#isTrustedForMediaControl(android.media.session.MediaSessionManager.RemoteUserInfo))

ExoPlayer 1.11.1 enables Android playback diagnostics by default. The shared engine disables the Media3 playback analytics listener with `setUsePlatformDiagnostics(false)`. Android can still create an OS media-metrics session and log-session identifier. The app supplies no new analytics SDK or diagnostics endpoint. [ExoPlayer platform diagnostics](https://developer.android.com/reference/androidx/media3/exoplayer/ExoPlayer.Builder#setUsePlatformDiagnostics(boolean))

## Validation and residual work

The existing 170 JVM and 56 Android tests remain in the project. The Android test application injects the controlled HTTP/HTTPS transport at the engine factory. Tests exercise the normal service binding and playback owner while keeping fixture types out of the app package. The isolated dependency audit and its package builds ran before production integration.

| Check | Result |
| --- | --- |
| Clean online `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleRelease`, `bundleRelease` | Passed with `--no-build-cache`. |
| Clean offline APK, AAB, JVM and Lint tasks | Passed with `--offline --no-build-cache`. |
| JVM tests | 170 passed online and 170 passed offline. |
| Android API 37 `connectedDebugAndroidTest` | All 60 tests passed with `--no-build-cache`, including the 56 previous tests and four new session tests. |
| Lint | Zero errors. The 21 online and 14 offline warnings match the established issue categories. Intentional playback HTTP policy and Gson findings remain visible. |
| R8 | `minifyReleaseWithR8` ran online and offline. The mapping declares compiler R8 9.5.29 and min API 24. |

See [build results](../audits/stage-1d3/build.tsv), [test counts](../audits/stage-1d3/test-counts.tsv) and [Lint inventory](../audits/stage-1d3/lint.tsv). The first Android test attempt encountered a build-directory lock during concurrent Kotlin compilation. A subsequent run found that canceling a pending connection could destroy a service before Media3 registered the session. Releasing the session directly delegates deregistration to Media3 and prevents that failure. The first targeted rerun read only standard output from the Android shell and missed the refusal written to standard error. The final regression reads both streams and passed. Android test outcomes are counted from instrumentation XML.

The session tests observed foreground promotion, existing media metadata in the platform notification, media-key Pause and Resume while the Activity controller was disconnected, fresh HTTP connections after Resume, Stop cleanup and notification removal. They also covered repeated and canceled binds, recreation with the same engine, task removal with the screen off, HTTPS through the service, disallowed playlist operations and private destination rejection. Existing regression tests rendered MP3 and AAC-LC over HTTP and HTTPS on nonstandard ports and covered generation changes, stale ICY rejection, request cancellation, watchdogs, retries, redirects, TLS and catalog isolation. The AVD process was subsequently force-stopped while idle and relaunched without a playback service. [Android cases](../audits/stage-1d3/android-tests.tsv) · [Renderer events](../audits/stage-1d3/renderer.txt) · [Idle process recreation](../audits/stage-1d3/process-recreation.txt)

The final APK's API 37 cold-start capture showed the greeting and no startup exception over 30.002 seconds. App UID RX/TX and traffic-tag deltas were 0/0 bytes, with no attributed playback startup, network access or Binder request to Play Services. The capture recorded 15,181 device IP packets during the cold start and 44,029 during the 30.000-second idle control. Perfetto found 43 app markers and no app font-provider query. [Sanitized startup evidence, trial A3](../audits/stage-1d3/startup.tsv)

| Package | Stage 1D.2B online | Stage 1D.3 online | Stage 1D.3 offline |
| --- | ---: | ---: | ---: |
| Debug APK | 15,570,997 B | 16,294,563 B | 16,294,563 B |
| Unsigned release APK | 2,951,926 B | 3,427,434 B | 3,427,434 B |
| Release AAB | 4,830,186 B | 5,619,292 B | 5,619,222 B |

Package inspection found the service and engine classes, four baseline native libraries and no test-runner, fixture or Google Play Services classes. Merged manifests add only the declared service, FGS permissions and Bluetooth validation activity to the component and permission inventory. Application and network security configuration identities are preserved. [Package hashes](../audits/stage-1d3/packages.tsv) · [DEX and native entries](../audits/stage-1d3/package-contents.tsv) · [Manifest delta](../audits/stage-1d3/manifest-delta.tsv)

## Acceptance

| Criterion | Result |
| --- | --- |
| Dependency, licensing and security audit | PASS. The four approved coordinates match publisher checks and have no OSV matches in the scope of this stage. |
| One authoritative engine and operation owner | PASS. One engine across Activity recreation, controller disconnect and reconnect in the controlled API 37 test. |
| Secure session commands | PASS. Play can only resume the selected station. Queue editing and raw item submission are unavailable, and selection requires verified same-app identity. |
| Pause, Resume, Stop | PASS. Real controlled transport closes, resumes on a fresh connection, and stops with Idle and cleared metadata. |
| MediaController lifecycle | PASS. Pending cancellation, rebind, service release and state recovery are covered. |
| Background playback and foreground service | PASS on API 37. Foreground promotion, foreground demotion on pause, cleanup on stop and screen-off continuation after task removal were observed. |
| Media notification and platform controls | PARTIAL PASS. Notification metadata, system media-key Pause and Resume and notification removal passed on the emulator. Lock-screen presentation, physical headset and Bluetooth keys and older legacy attribution remain unverified. |
| Untrusted stream injection | PASS for the tested app boundary. Android denies external service access, the session allowlist rejects playlist edits, and private stream addresses fail through the engine. |
| HTTP/HTTPS, catalog and existing regression | PASS. 170 JVM and 56 existing Android tests passed along with four new session tests. |
| Deterministic new coverage | PASS for the exercised session cases. The tests run with controlled local fixtures. |
| New high-severity production security risks | No unresolved issue was identified in the scoped artifact and session audit. The pre-existing build-time Kotlin Embeddable Guava finding remains open. |
| Documentation and review | PASS. Changes are ready for owner review. Physical-device checks remain part of accepting the background controls across supported hardware. |

Physical deep sleep and Doze, runtime on API 24, and process death with an actively rendering stream or device reboot were outside the executed checks. The production manifest and `START_NOT_STICKY` behavior provide the design evidence for the restart policy.

## Changed files

| File | Purpose |
| --- | --- |
| `app/build.gradle.kts` and `gradle/libs.versions.toml` | Declare Media3 Session at the shared version and register the Android test runner. |
| `app/src/main/AndroidManifest.xml` | Application factory, private playback service and media playback FGS permissions. |
| `TuneScapeApplication.kt` | On-demand engine factory. |
| `playback/ExoPlayerPlaybackEngine.kt` | Deterministic service destruction and opt-out from Media3 platform diagnostics. |
| `playback/PlaybackController.kt` | Documents the authority behind the state interface. |
| `playback/PlaybackSessionService.kt` | Sole owner, controller authorization and service lifetime. |
| `playback/SessionPlayer.kt` | URI-free Media3 player projection and limited transports. |
| `playback/SessionPlaybackController.kt` | Lifecycle-scoped MediaController and service snapshots. |
| `playback/PlaybackSessionProtocol.kt` | Bounded authorized selection and private state serialization. |
| Android tests `PlaybackTestRunner.kt` and `playback/PlaybackSessionAndroidTest.kt` | Android-only dependency injection and service regressions. |
| `README.md`, `docs/ARCHITECTURE.md`, `docs/dependencies-release.txt`, `THIRD_PARTY_LICENSES.md` | Feature, ownership, runtime inventory and licensing updates. |
| `docs/stages/STAGE-1D.3.md` and `docs/licenses/stage-1d3/README.md` | Stage decision, validation, rollback and upstream license evidence. |
| `docs/audits/stage-1d3/` | Publisher integrity and component evidence (`artifact-integrity.tsv`, `bytecode.tsv`, `publisher-manifest.tsv`, `osv.tsv`), graphs (`graph-delta.tsv`, `graph-hashes.tsv`), builds and tests (`build.tsv`, `test-counts.tsv`, `android-tests.tsv`, `renderer.txt`, `external-service.txt`, `process-recreation.txt`, `lint.tsv`), and outputs (`manifest-delta.tsv`, `packages.tsv`, `package-contents.tsv`, `startup.tsv`). |

## Rollback

Preserve the Stage 1D.2B baseline commit and any current user work. To reverse this stage, review the final diff, restore only the modified stage files to `ec441f8` and remove only the newly added Stage 1D.3 source and evidence files identified in the report. Leave subsequent edits and prior stage documentation intact. Run the prior foreground playback regression after reversal.
