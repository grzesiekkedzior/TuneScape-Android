# Test and validation report

## Execution record

Windows PowerShell, wrapper 9.9.3, JDK 25.0.5.1, AGP 9.5.3, Kotlin 2.4.21 and cached SDK 37. The connected target was a single API 37 phone AVD. All final Gradle commands used --offline --continue --console=plain. Public station and live artwork probes require separate opt-in. The dependency advisory lookup used public coordinates independently of Gradle.

| Task or check | Outcome | Evidence |
| --- | --- | --- |
| assembleDebug, assembleDebugAndroidTest | PASS | Both debug APKs present |
| assembleRelease, bundleRelease | PASS for packaging | Unsigned APK and AAB, cached R8 mapping, local [package hashes](packages.tsv) |
| testDebugUnitTest --rerun | PASS | 43 suites, 328 passed, zero errors, failures and skips. [Individual results](jvm.tsv) |
| lintDebug | PASS | 0 errors, 18 warnings, incremental reuse |
| lintRelease | PASS | 0 errors, 18 warnings, full release report available |
| connectedDebugAndroidTest | PASS with skips | 20 min 3 s Gradle wall time, 233 discovered, 212 passed, 21 skipped, 0 failures and errors. [Individual results](android.tsv) |
| CarLibraryAndroidTest | PASS within the connected total | 11 of 11. No separate addition to totals |
| prepareLegalAssets, :app:dependencies --configuration releaseRuntimeClasspath | PASS | Distinct 90-module list matched the release artifacts |
| :app:compareStageGraphs and :app:dependencies --configuration androidLintTool | PASS | [21 comparisons](graph-comparison.tsv), Lint uses Guava 33.7.2-jre |
| OSV Maven batch | Completed with matches | [Eight tool advisories](dependencies.md), no matched release module |
| Release signature verification | FAIL as expected for unsigned build | apksigner verify failed on missing META-INF/MANIFEST.MF. AAB ZIP had no signing block under META-INF. See O-08 |
| testReleaseUnitTest | Unavailable | Wrapper rejected this task during selection. No release JVM cases counted |

The sandbox initially denied the wrapper distribution lock. The permitted local-cache retry then identified the missing release unit-test task. The successful task group was an incremental offline run without clean. The JVM suite ran again and connected instrumentation executed on the device. R8 work was up to date. The existing graph collector ran with configuration caching disabled, using the same offline cache. The build host emitted deprecated Unsafe calls from protobuf. These diagnostics were outside the app process.

```powershell
.\gradlew.bat --offline --continue --console=plain assembleDebug assembleRelease bundleRelease testDebugUnitTest --rerun lintDebug lintRelease assembleDebugAndroidTest :app:dependencies --configuration releaseRuntimeClasspath
.\gradlew.bat --offline --continue --console=plain connectedDebugAndroidTest
.\gradlew.bat --offline --continue --console=plain -I docs/audits/stage-1j/compare-graphs.gradle '-DstageDir=build/stage1oGraphs' --no-configuration-cache :app:compareStageGraphs :app:dependencies --configuration androidLintTool
```

Per-case TSVs contain suite, method and outcome in that order. JVM cases come from testDebugUnitTest XML and Android cases from the connected debug testsuites report. The pass count excludes every skipped element. The 21 assumptions cover six live probes, four isolated process or device cases, three extended catalog playback scenarios and eight optional theme/UI evidence cases. The separate runner modes for public playback, hardware lifecycle, stress and capture have no default pass credit. [Runner and injection boundary](../../../app/src/androidTest/java/io/github/grzesiekkedzior/tunescape/PlaybackTestRunner.kt#L37)

## Regression evidence

| Boundary | Executed evidence | Remaining coverage |
| --- | --- | --- |
| Catalog and malformed data | RadioBrowserParserCorpusTest, mapper, TLS policy, DNS, cancellation, mirror, status, response and paging suites. Connected main-thread, input replacement, cache and navigation checks | Real DNS, mirror availability and geographic station behavior vary |
| Stream and artwork | 15 StreamBoundaryTest and 8 PlaylistPolicyTest JVM cases, 17 SecurePlaybackAndroidTest and 13 GuardedPlaylistAndroidTest on device, 11 artwork transport and queue JVM cases plus emulator cache cases | No broad malformed decoder fuzzing, OEM decoder or low-memory matrix |
| One playback owner | 27 PlaybackOperationsTest and 5 SleepTimerTest cases, 14 PlaybackSessionAndroidTest cases, progressive and HLS rotation, background controls, pause expiry, reconnect and transport switching | No real headset focus/call sequence, physical Bluetooth, overnight idle or forced system kill in this run |
| Library access | CarLibraryPolicyTest and all 11 CarLibraryAndroidTest cases, including modern and legacy clients, forged identity, external UID, selection, Favorites, HLS and sleep deadline | The Android Auto package reports a stub host. Only one emulator was connected. No functional projection host, DHU connection, actual signer rotation or vehicle |
| Storage | FavoriteRecordTest, six FavoritesStorageAndroidTest cases, history, settings persistence, artwork maintenance and playback lookup | No actual platform backup/restore or independent owner profile migration. Stage 1L has no code path |
| Updates and composition | Eight UpdatesTest cases, settings restart, update dialog through recreation and ongoing playback. Android test app uses isolated responses | Count external search requests (O-01), fail opt-out persistence (O-03), confirm wide recreation at the historical dimensions and the real browser handoff |
| UI and resource budgets | Adaptive paging, theme changes, controls, navigation, rotation and visible-artwork cancellation. R8 and both lint variants | No new macrobenchmark, heap dump, battery trace, legacy API execution or TalkBack sweep |

Per-variant lint breakdown totals 18. Seven unused colors, three UseKtx, two GradleDependency and one RedundantLabel are maintenance diagnostics. Three CheckResult warnings occur when consuming discarded JSON tokens in RadioBrowserJsonDecoder.kt:219,229–230. The consumption advances the parser. ExportedService and InsecureBaseConfiguration point to the controller and HTTP policies assessed in [security and privacy](security-privacy.md). No baseline was edited. No fresh online lint dependency freshness assessment is implied by these counts.

## Evidence boundaries

The default Android counts agree with the [1N compact baseline](../stage-1n/README.md#L75). The prior audit reported stalls at 2520 × 2100 and a subsequent resize. API 37 compact execution does not resolve that observation. The [1M recreation history](../stage-1m/README.md#L21) makes it important to isolate test navigation from production behavior. The owner deferred real projection, and [the historical Android matrix](../stage-1e/android-matrix.md) shows why the SDK floor still needs hardware evidence. No untested scenario above counts as passed. No source, test, fixture, shrinking rule, dependency, lint baseline or emulator display override was edited for a pass.
