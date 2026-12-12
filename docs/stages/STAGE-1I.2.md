# Stage 1I.2 — Settings architecture and durable preference persistence

## Starting point

The worktree started clean on `feature/architecture-foundation` at `ca9286b62bda511c0741f40afcc6c5d29edc045f`. It contains the Desktop-derived themes and Stage 1I.1A Now Playing surplus-space layout. The Stage 1I.1 report describes the preceding session-only theme owner. The adaptive layout is recorded in the design specification and the existing Compose geometry regression. [Stage 1I.1](STAGE-1I.1.md) · [Design specification](../design/UI-DESIGN-SPECIFICATION.md)

## Settings ownership and restore

`AppSettings` is an immutable value containing the selected `ThemeId`. `TuneScapeApplication` provides one `SettingsRepository` to the Activity. The repository exposes the last confirmed selection, optional active preview and save outcome as immutable StateFlow snapshots. Compose sends selection intents to the repository. Settings displays pending persistence and announces a failed save before the user retries. The Android storage adapter uses the named private SharedPreferences file and updates just the versioned theme key.

A single IO worker restores settings before MainActivity installs its first Compose content. The existing Android launch window remains in place. A missing, unsupported or unavailable preference falls back to Dark. System stays a selected identity. The Activity resolves its current palette from the Android configuration on each relevant composition. Palette definitions, display labels, status bar handling and Now Playing geometry carry over from the accepted design.

The worker commits one selection at a time and retains at most one waiting selection. New intents replace that waiting selection. A selection shows its preview immediately, with confirmation gated by `commit()`. When it fails, a newer pending selection stays visible or the last confirmed choice returns. Repeating an already confirmed selection does not write. The process-scoped worker outlives navigation and configuration changes.

The settings owner shares no data paths with player commands and service state, the Favorites helper, catalog queries or artwork requests. The current backup rules continue to apply to the non-sensitive theme preference. Existing Favorites data remains in `no_backup`. [Storage, compatibility, failure and backup decision](../audits/stage-1i2/persistence-decision.md)

## Controlled Android checks

The API 37 storage tests opened real isolated preferences, committed every supported ID, reopened ownership and inspected the XML. A wrong type and an unknown identifier remained intact until an explicit save. The repair retained other readable keys. Malformed XML fell back safely and remained byte-identical through startup. A separate controlled write failure restored the previous palette and displayed the accessible error. StrictMode reported zero app-attributed settings disk operations on the main looper during initialization, read and save.

The focused playback run submitted 32 selections in 22.075 seconds. Eight selections used the Settings screen and 24 exercised rapid repository admission. The admitted writes survived navigation, Activity recreation and a background transition. Ten commits completed, including two commits for the burst while the write gate held one active and one latest waiting choice. Successful commit durations ranged from 3.019 to 12.629 ms after the controlled gate. The final choice was Nordic.

The same player, playback observer and selection revision remained active. One stream continued and rendered buffers advanced from 396 to 681. The observed catalog and artwork counts held at one and two. The Favorites owner, order and database bytes remained stable. Pause and Stop occupied the same screen bounds before and after the theme changes. The accepted 0–36 dp surplus space, scrolling and enlarged-text behavior are covered by the existing geometry test. The two samples measured PSS at 159,075 and 154,330 KiB, file descriptors at 204 and 196, threads at 50 and one open Favorites database handle. These finite samples describe the measured run. [Resource samples](../audits/stage-1i2/resources.tsv) · [Operation timings](../audits/stage-1i2/preference-operations.tsv)

Separate host-controlled runs force-stopped the package and launched a fresh test process with the same isolated preferences. They restored the final Nordic stress choice, Ivory after an Android night-mode change and System against both Android configurations. An ordinary emulator reboot produced a different kernel boot ID. A compatible Debug test update used the same package and signing identity with a temporary versionCode increase from 1 to 2. Both checks retained System and the dedicated SQLite favorite. Startup created no playback session. The Now Playing capture followed an explicit station selection after Nordic restoration. [Attempt log](../audits/stage-1i2/runtime-verification.tsv) · [Native captures](../audits/stage-1i2/README.md#native-captures)

## Builds and packaging

The clean build for the starting SHA measured 16,805,998 bytes for Debug APK, 4,195,174 for unsigned Release APK and 7,159,096 for Release AAB. This baseline includes the adaptive layout. Its full Android attempt enumerated 112 regular cases and 11 opt-ins. The Favorites output-buffer case failed in that attempt and passed in a targeted replay on the same baseline source. [Full regression attempts](../audits/stage-1i2/regression-attempts.tsv) · [Focused baseline replay](../audits/stage-1i2/runtime-verification.tsv)

The first Stage 1I.2 full Android run exposed a race in the existing catalog playback test between sending Home and relaunching the Activity. The test now waits for the Activity to stop and for the foreground app window to return. Its playback and UI assertions remain intact. The corrected case passed in an isolated replay. [Focused attempts](../audits/stage-1i2/runtime-verification.tsv)

The second full Android run passed the launcher case and reproduced the baseline Favorites output-buffer race. The Favorites test now waits for rendered audio before Stop and for the final counter delivered by the asynchronous codec callback after cleanup. The waits retain the rendering and shutdown assertions. [Full regression attempts](../audits/stage-1i2/regression-attempts.tsv)

The final `connectedDebugAndroidTest` run passed all 118 regular API 37 cases in 6m 32s. It retained every baseline case and passed all 112 baseline regular cases plus six Stage 1I.2 cases. The suite skipped 12 opt-ins by default. The separate Stage 1I.2 process, reboot and update checks passed as recorded above. [Individual Android case results](../audits/stage-1i2/android-tests.tsv)

Clean Debug assembly, JVM tests, Lint, unsigned Release APK and Release AAB passed online and offline. The final JVM inventory passed all 265 tests in each mode, including 255 baseline tests and 10 new tests. The new cases include deterministic playback and Favorites state independence. Lint recorded zero errors, 23 warnings online and 15 offline. The new `UseKtx` advisory suggests the convenience editor extension, which does not expose the synchronous commit result. The implementation uses the platform editor to surface a failed write and restore the last confirmed appearance. [Build task results](../audits/stage-1i2/build.tsv) · [Test counts](../audits/stage-1i2/test-counts.tsv) · [Lint diagnostics](../audits/stage-1i2/lint.tsv)

The two modes produced byte-identical app packages. Debug APK is 16,806,858 bytes (+860), unsigned Release APK is 4,196,062 (+888), and Release AAB is 7,167,299 (+8,203). R8 9.5.29 reports minimum API 24. DEX inspection located the production preference and SQLite code. It found no test fixtures, test audio or compiler-shaded Guava. All 21 exported dependency reports, four merged manifests, license and notice entries, raster assets and native libraries matched the baseline. This change uses the Android platform API and introduces zero dependencies, plugins or permissions. [Packages](../audits/stage-1i2/package-sizes.tsv) · [Resolved graphs](../audits/stage-1i2/dependency-graphs.tsv) · [Merged manifests](../audits/stage-1i2/merged-manifests.tsv)

## Manual acceptance and rollback

ADB reported the isolated emulator during preflight. Physical phone verification is pending owner acceptance. The manual checklist covers appearance, restoration, TalkBack, adaptive Now Playing and audio. [Manual verification](../audits/stage-1i2/manual-verification.md)

Save a copy of the Stage 1I.2 diff and audit evidence before rollback. Reverse the listed Stage 1I.2 source and resource changes against the starting SHA, after reviewing overlapping edits. Keep the application ID, package signature and app data during replacement. The earlier app ignores the theme key and a compatible reinstallation can read it later. Retain the Favorites database and sidecars, existing artwork cache, platform preferences and all historical audit evidence. Rebuild and verify the restored source, including the accepted Stage 1I.1 and 1I.1A UI. [Complete file inventory](../audits/stage-1i2/files.tsv)

## Platform limitations

The platform can represent malformed XML as an empty preference map. TuneScape applies the missing-value fallback in that case and leaves the file untouched during startup. Passes after force-stop, ordinary reboot and a compatible update cover confirmed saves. An in-flight save can still be interrupted by process or power loss. The actual delivery and restoration of Android-managed backups depend on device and account policy.

## Historical release requirements

The existing older-Android compatibility, API 24–27 BitmapFactory, physical audio, Bluetooth, unplugged Doze and vendor hardware suspend checks remain release requirements. The earlier HWUI ANR, compiler-shaded Guava, public AAC row automation, Kotlin FIR Lint crash and public catalog/stream availability retain their documented dispositions. [Stage 1H release requirements](STAGE-1H.md#remaining-release-requirements)

## Stage verdict

**PASS.** The app restores confirmed settings across process termination, ordinary reboot and compatible update on the isolated API 37 emulator. The complete regular regression inventory, clean builds and package comparisons passed. Stage 1I.3 can follow owner review of this stage.
