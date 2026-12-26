# Stage 1I.2F — Android Auto phone-side audit

The [implementation report and rollback procedure](../../stages/STAGE-1I.2F.md) describe the application at this stage. The [threat model](threat-model.md) covers the exported service and the [compatibility report](compatibility.md) records the protocol boundary, DHU procedure, official sources and vehicle checklist.

## Verification scope

The [host inventory](host-environment.txt) records the SDK tools and the API 37 phone AVD. The installed projection component was a stub. The owner deferred projection testing. No captured phone image is evidence of a DHU screen, vehicle behavior or Play acceptance.

The controlled tests use an in-process browser role for authorized protocol operations and a distinct test-APK UID for denial. The platform browser exercises the legacy binder and transport with media IDs and voice search. The Media3 browser checks root browsing, paged directories, current Favorites, subscription changes, errors, safe artwork and metadata, transport, selection cancellation and the private command boundary. The tests cover cold browsing and reconnection while audio is rendering. The phone playback suite covers screen-off, background, configuration and theme transitions with the shared playback engine.

All historical test identities are checked against 1I.2E. Two existing session test call sites previously required an unexported component. The replacement verifies the required service discovery actions and export state. A separate UID exercises library rejection, token-based transport, a private command attempt and a forged service start. The earlier destination and transport checks still run. The test service is present only in the instrumentation APK.

## Clean builds and package review

Both [Gradle task groups](tasks-and-lint.txt) ran after clean with the build cache disabled. Offline used the existing local artifact cache. Online used the normal repositories and the existing resolved-configuration audit. Both completed Debug, instrumentation APK, JVM, debug Lint, R8, unsigned release APK and release AAB. All 303 baseline JVM identities and five new cases passed in each run, with zero skipped, failed or errored. See [offline](jvm-offline.tsv) and [online](jvm-online.tsv) case inventories.

The [binary comparison](build-validation.txt) includes exact byte counts, SHA-256, archive integrity, R8 mapping, packaged artwork and font hashes. Clean online and offline artifacts, including the test APK and R8 mapping, matched byte for byte.

| Artifact | 1I.2E bytes | 1I.2F bytes | Increase in bytes |
|---|---:|---:|---:|
| Debug APK | 17,436,982 | 17,471,651 | 34,669 |
| Unsigned release APK | 4,713,796 | 4,748,404 | 34,608 |
| Release AAB | 7,827,461 | 7,893,602 | 66,141 |

Lint reported zero errors and 18 offline / 30 online warnings. Relative to 16 / 28, the two additional warnings are ExportedService and UseKtx for bitmap scaling. The exported endpoint is required for discovery. A signature-level permission belonging to this application would prevent the projection host from binding. Admission checks, per-command authorization and the external UID probe cover this boundary. The platform bitmap operation preserves the size and allocation bounds. No Lint suppression or baseline file was added. Existing warnings and JVM tool deprecations remain.

The [manifest comparison](manifest-delta.txt) covers debug and release in both modes. The [APK analysis](package-inspection.txt) and [decoded bundle manifest](bundle-manifest.txt) verify browser discovery, the media descriptor and exclusion of the external test component. R8 shortens the XML entry path in the release APK. The check resolves the actual resource table entry before decoding it. The launcher search filter, two visibility queries and car metadata use the existing application and service. Permissions match 1I.2E.

All [21 resolved graphs](dependency-graphs.tsv) match. [License files and build configuration](licenses-and-configuration.txt) match the accepted revision. Each production archive retains the matching four native libraries and 14 license/notice entries. The application stays GPL-3.0-only. The Android Auto descriptor is manifest metadata. The SDK's DHU tooling stays outside the product. No runtime dependency, permission, analytics, tracking, paid API, Play Services client or vehicle SDK was added.

## Full device regression

The final `connectedDebugAndroidTest` run on the API 37 phone AVD completed successfully in 14 minutes 20 seconds. The [connected summary](android-run-summary.txt) records 222 discovered, 201 passed, 21 conditional skips, zero failures and zero errors. All 192 previously passing cases and all nine new cases passed in that single run. The [per-case comparison](android-results.tsv) shows the original and final status, including all skipped identities. The [keyguard record](connected-keyguard.txt) covers the test configuration. The waveform cases explicitly exercise motion changes and locking. The phone did not require a Google account for the component suite.

The initial rejection case and Unicode timeout were followed by a successful complete rerun. The passing run includes live metadata, the phone error display, phone Pause/Resume/Stop controls, navigation, adaptive rotation and platform commands. The [original result](initial-connected.txt) and [focused repetitions](focused-results.txt) are retained for diagnosis.

## Native phone comparison

The [13 landscape captures](native-attempts.txt) each ran the adaptive evidence probe for both empty and playing states. One separate portrait inventory run passed and captured the catalog, playing Mini Player and Now Playing with fixture and fallback artwork. These 14 successful optional invocations produced [30 phone screenshots](screenshots/). The [comparison table](ui-comparison.tsv) pairs each PNG with its same-path 1I.2E image. Dimensions match in every pair. Comparing RGB pixels after excluding the top and bottom 80 physical pixels yielded zero differing pixels in all 30 content rectangles. Hashes refer to the full PNGs, including system regions. Different animation phases, external content, devices and projection UI are outside this comparison.

The regular suite also exercised compact and dual-pane navigation, catalog pagination, phone scroll, user rotation, screen-off, task removal, lock and unlock, waveform motion, theme changes and Activity recreation. The only change in the phone Activity handles a new intent. The Compose layout, theme and artwork resources were untouched.

## Resource and security observations

The [device trace](connected-evidence.txt) includes the before, attached and after samples for a controlled progressive stream, 20 browser reconnects and the test-APK probe. The test verifies one engine, the same selection revision and a single fixture request. The application-owned call counter and process socket count measure different things.

| Sample | Expected owners | Expected calls | Sockets | Threads | FDs | PSS in KiB |
|---|---:|---:|---:|---:|---:|---:|
| Before | 1 | 1 | 17 | 73 | 210 | 177,572 |
| Attached | 1 | 1 | 17 | 73 | 210 | 179,164 |
| After | 1 | 1 | 17 | 73 | 214 | 180,851 |

PSS rose by 3,279 KiB and four path descriptors remained at the immediate last sample. The external probe runs between the attached and final samples. Three samples cannot establish long-term memory behavior or attribute every descriptor to browsing. Audio continued through the unauthorized browser, arbitrary URI, custom action and forged media button attempts. A notification from the application then paused playback, followed by a successful resume. The authorized test roles use the app UID. A real projection client's signing history and identity propagation are outstanding verification items.

The same trace records positive renderer output counts for MP3, AAC, Ogg Vorbis, Ogg Opus and native FLAC. The HLS cases include MPEG-TS, fragmented MP4, discontinuity, byte ranges, manifest refresh and a switch to progressive output. Tests use controlled fixtures. The 21 baseline conditional probes include public catalog and artwork requests, process-boundary harnesses, stress probes and optional screenshot collectors. Dedicated visual runs are counted separately from the Gradle connected totals.

The resource logger takes the owner and call fields as inputs. The fixture checks the engine list and HTTP server request count directly after reconnections and again after the notification control. The FD, thread and PSS fields are sampled from the process.

## Earlier attempts and corrections

- Initial compilation required a non-null generic result bound and explicit completion of a Unit future. The first focused run passed 5 tests. A wider run passed 19 of 20. The legacy action assertion timed out because it required Play and Pause together. It now checks the applicable mask in both states, including selection by ID/search and Stop. A subsequent ADB attempt went offline before a usable result. The next focused run passed 7 tests.
- The [initial full run](initial-connected.txt) failed one historical live-metadata test. The original host formatter truncated already bounded ICY text by UTF-16 units. The corrected formatter shares the existing Unicode sanitizer and checks for URLs before and after sanitization. The new browser assertion compares the actual strings, including supplementary characters. The initial timeout alone does not identify a source line.
- The first clean offline and online validations failed Lint with MissingIntentFilterForMediaSearch. The phone search filter now accepts only editable query text. The regression verifies the accepted name and rejected URI and checks for retained playback. A simultaneous incremental Lint invocation lost intermediate files when clean started. The final clean mode validations run sequentially.
- In the two-case search and metadata check, the public search case passed. The playback test reached the final rejected-stream UI check and timed out at line 925 during the online rebuild. This separate failure occurred after the live title and notification assertions.

The [focused results](focused-results.txt) include an isolated successful replay of the metadata case after the build finished. Its original assertions and deadlines remain intact.

## File inventory

The [source and document inventory](implementation-files.txt) lists the exact paths. Kotlin and Java names below refer to the application's package. The evidence files are indexed in this directory.

| Area | Changed files and purpose |
|---|---|
| Discovery | `main/AndroidManifest.xml`, `main/res/xml/automotive_app_desc.xml`, `main/res/values/ui_strings.xml`, `MainActivity.kt` for host discovery, the media declaration, messages and the phone search fallback |
| Composition | `TuneScapeApplication.kt` shares application-scoped data and artwork |
| Admission and transport | `playback/PlaybackSessionService.kt`, `CarControllerTrust.kt`, `SessionNotificationActions.kt` for browser identity, command grants, notification capabilities and lifecycle |
| Library | `CarLibraryCallbacks.kt`, `CarLibraryPolicy.kt`, `CarStationLibrary.kt` for bounded browsing, search, station resolution and safe metadata |
| Playback | `SessionPlayer.kt`, `PlaybackOperations.kt`, `ExoPlayerPlaybackEngine.kt` for one resolved selection and one engine |
| JVM | `CarLibraryPolicyTest.kt`, `PlaybackOperationsTest.kt` for validation, paging, admission and selection |
| Instrumentation | `androidTest/AndroidManifest.xml`, `ExternalBrowserProbeService.java`, `CarLibraryAndroidTest.kt`, `PlaybackSessionAndroidTest.kt` for the external UID, browser and historical session regression |
| Documentation | `docs/ARCHITECTURE.md`, `docs/stages/STAGE-1I.2F.md`, this audit, its threat model, compatibility report and evidence |
