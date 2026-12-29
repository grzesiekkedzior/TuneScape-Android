# Stage 1O.2A — Application audit remediation

[Stage decisions](../../stages/STAGE-1O.2A.md) · [Original findings](../stage-1o.1/findings.md) · [JVM results](jvm.tsv) · [Device results](android.tsv)

**PASS for Stage 1O.2A** · Stage 1L deferred · Owner acceptance pending

## Finding traceability

| Finding | Disposition | Implementation | Evidence |
| --- | --- | --- | --- |
| O-01 | RESOLVED | MainActivity validates initial and delivered intents. A fresh query revision invalidates prior work even for identical text. A nonempty external draft and its edits keep the name route inactive. The keyboard submits the matching revision. Clearing returns to ordinary typed search. | StationSearchTest uses a counting fixture with a controlled debounce. DiscoverSearchAndroidTest counts actual repository calls through cold start, recreation, warm delivery and IME. CarLibraryAndroidTest covers the separate session route. |
| O-02 | RESOLVED | UpdateStorage puts the switch, reservation and skip under noBackupFilesDir/updates. Legacy XML is ignored on every start. Both rule formats exclude only tunescape_updates.xml. | SettingsStorageAndroidTest covers default startup, opt-in, restart, opt-out, legacy restore and an old file appearing after the new choice. The packaged XML was decoded with aapt2. |
| O-03 | RESOLVED | UpdateCoordinator cancels scheduled or in-flight automatic work on opt-out. It distinguishes effective, confirmed and unsaved choices. A failed opt-in leaves the session off. Only a successful opt-in arms checks. Updates.kt offers a retry and explains restart. | UpdatesTest injects false commits, IO exceptions and a late response. It checks manual use, unrelated writes, retry, reentry and process restart. SettingsStorageAndroidTest forces a failed replacement. ThemeAndroidTest checks the visible error and retry, including recreation. |
| O-05 | RESOLVED | A persisted reservation records wall time, elapsed realtime and boot count. The coordinator compares elapsed time across process recreation within one boot. After a reboot, wall time governs the interval. A future attempt without a comparable monotonic reading reserves a new quiet day before any automatic dispatch. | UpdatesTest exercises a maximum future value, manual bypass, 24-hour boundary, repeated forward and backward jumps, process restart, reboot, opt-out and cancellation. |

## Storage and failure boundaries

The owner approved a fresh opt-in for the old format. The old file has no evidence of installation identity. Even an old backup carrying true, a time and a skipped release cannot initialize the new store. Subsequent upgrades on the same installation read its own files. The old XML remains inert for this build. Favorites and History keep their own no-backup databases. Theme, artwork and interaction retain their existing policy.

Each update key uses a separate temporary file, descriptor sync and same-directory rename on IO. A failed replacement leaves the old target in place. A later skip or attempt replaces only its own file. Failed disable keeps this process off. A new process reloads the previous successful choice until retry succeeds. Manual work uses the existing independent path.

API 24–30 uses fullBackupContent. API 31+ uses cloud-backup and device-transfer exclusions for the target SDK. The dedicated directory also applies to the actual new data in both cases. The emulator test simulates restoration by writing legacy preferences. Physical migration, cloud transport and OEM-specific behavior remain field checks. [Android Auto Backup](https://developer.android.com/identity/data/autobackup)

Elapsed time includes sleep. When a boot count is unavailable, the current process still uses elapsed time. Across a reboot or an unknown boot the app cannot establish elapsed time from a wall clock alone. A later reset during another reboot can start a new quiet day. No periodic timer wakes the device. A valid clock, a successful reservation, foreground eligibility, consent and the usual startup delay are still required. [Boot count](https://developer.android.com/reference/android/provider/Settings.Global#BOOT_COUNT)

## Native evidence

The UI test injects write failures in the test application and uses the emulator display. [Failed opt-in](enable-failed.png) · [Failed opt-out after recreation](disable-failed.png)

## Validation

| Check | Stage 1O.1 | Stage 1O.2A |
| --- | --- | --- |
| Debug APK, release APK, release AAB | Built | Built, release artifacts unsigned |
| JVM | 328 pass | 334 pass in 43 suites, no skips, errors or failures |
| Phone | 212 pass, 21 skip | 215 pass, 21 skip, 0 failures or errors in the full run. One additional unique pass in the focused run. |
| Android Auto protocol, included in phone | 11 pass | 11 pass in each run, counted once |
| Debug and release Lint | 0 errors, 18 warnings each | 0 errors, 18 warnings each |
| Graphs and licensing | [Reference inventory](../stage-1o.1/dependencies.md) | All 13 graph exports and 8 artifact exports match by SHA-256. All 68 Lint coordinates match. The generated list matches 90 release modules and artifact hashes. Each debug APK, release APK and AAB matches all 22 legal asset digests. |

[Recomputed graph hashes](graph-comparison.tsv) · [Local package digests](packages.tsv)

The JVM comparison retained all baseline passes and added six. It includes all 15 StreamBoundaryTest, eight PlaylistPolicyTest and four CarLibraryPolicyTest cases. The complete device run installed its APK before the final query revision guard, draft hint, reservation cancellation guard and additional disk failure test. It preserved all 233 baseline outcomes and added three passes. The [focused run](focused.tsv) on the final APK repeated the affected search, installation storage, update UI, rotation and car protocol cases. Its 26 passes and one skip overlap the complete run except for the new failed replacement test. Across both executions there were **216 distinct passes and 21 distinct skips**. The baseline security runs include 17 SecurePlaybackAndroidTest and 13 GuardedPlaylistAndroidTest passes. The car tests exercise the phone protocol on the AVD.

The quiet day and persistence tests use controlled release responses. The APK rule inspection covers the legacy file in full backup, cloud and transfer, while unrelated files retain the default rules. The five added UpdatesTest cases exercise actual coordinator decisions with injected storage, time and sources. The failed opt-out test restarts a coordinator over the last durable map. The UI test independently recreates the Activity.
The skipped cases receive no pass credit. The public probes, process-specific workloads and optional evidence modes use the baseline runner defaults.

Windows PowerShell, cached SDK 37 and the wrapper in offline mode. The device was an API 37 phone AVD. The JVM and device TSVs retain suite, test method and verdict. Commands from the repository root follow.

```powershell
.\gradlew.bat --offline --continue --console=plain testDebugUnitTest --rerun assembleDebugAndroidTest assembleDebug assembleRelease bundleRelease lintDebug lintRelease
.\gradlew.bat --offline --continue --console=plain connectedDebugAndroidTest
.\gradlew.bat --offline --continue --console=plain connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=io.github.grzesiekkedzior.tunescape.ui.DiscoverSearchAndroidTest,io.github.grzesiekkedzior.tunescape.data.settings.SettingsStorageAndroidTest,io.github.grzesiekkedzior.tunescape.playback.ThemeAndroidTest#updateSaveErrorsExplainRestartAndAllowRetry,io.github.grzesiekkedzior.tunescape.playback.ThemeAndroidTest#updateChecksKeepPlaybackAndSurviveRecreation,io.github.grzesiekkedzior.tunescape.playback.CarLibraryAndroidTest'
.\gradlew.bat --offline --continue --console=plain -I docs/audits/stage-1j/compare-graphs.gradle '-DstageDir=build/stage1o2Graphs' --no-configuration-cache :app:compareStageGraphs :app:dependencies --configuration androidLintTool
```

Compare the generated files against the [21 reference digests](../stage-1o.1/graph-comparison.tsv), release runtime artifact column against [release.csv](../stage-1o.1/release.csv), worker selections against [lint.tsv](../stage-1o.1/lint.tsv) and packaged assets against [notices.tsv](../stage-1o.1/notices.tsv). The comparison checks regression against recorded evidence. O-04 and fresh advisory triage stay in the build review.

## Remaining decisions

Owner acceptance and commit authorization are pending. The [publication holds](../stage-1o.1/release.md) still include build-tool risk review, private signing and channel identity, public release and browser checks, physical startup traffic, expanded recreation and device evidence. O-06 release copy and O-07 HTTP disclosure remain with the release checklist. Real projection remains deferred. Stage 1L stays deferred.

## Changed files

Paths under each source set start at `java/io/github/grzesiekkedzior/tunescape/`.

| Root | Files |
| --- | --- |
| app/src/main | MainActivity.kt, TuneScapeApplication.kt, data/updates/UpdateCoordinator.kt, data/updates/UpdateStorage.kt, ui/discover/DiscoverScreen.kt, ui/navigation/TuneScapeAppShell.kt, ui/navigation/UiState.kt, ui/settings/Updates.kt |
| app/src/main/res | values/about.xml, values/ui_strings.xml, xml/backup_rules.xml, xml/data_extraction_rules.xml |
| app/src/test | data/updates/UpdatesTest.kt, ui/discover/StationSearchTest.kt |
| app/src/androidTest | data/settings/SettingsStorageAndroidTest.kt, playback/ThemeAndroidTest.kt, ui/DiscoverSearchAndroidTest.kt |
| docs | ARCHITECTURE.md, stages/STAGE-1O.2A.md, audits/stage-1o.2a/{README.md, jvm.tsv, android.tsv, focused.tsv, graph-comparison.tsv, packages.tsv, enable-failed.png, disable-failed.png} |
