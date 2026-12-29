# Stage 1I.2 verification evidence

The Stage 1I.2 report identifies the starting commit and summarizes the changes, validation and rollback. The audit compares clean builds and regression cases from that commit with the durable-settings implementation. [Stage report](../../stages/STAGE-1I.2.md)

- [Platform persistence decision](persistence-decision.md)
- [Build task results](build.tsv) · [Test counts](test-counts.tsv) · [Android cases](android-tests.tsv) · [Full regression attempts](regression-attempts.tsv) · [Lint diagnostics](lint.tsv)
- [Dependency graphs](dependency-graphs.tsv) · [Merged manifests](merged-manifests.tsv) · [Package sizes and R8 inspection](package-sizes.tsv)
- [Focused and durability attempts](runtime-verification.tsv) · [Resource samples](resources.tsv) · [Preference timings](preference-operations.tsv)
- [Manual emulator and phone checks](manual-verification.md) · [Complete change inventory](files.tsv)

## Native captures

The API 37 captures are 1095 × 2190 PNGs. The station artwork and audio come from the controlled synthetic fixture.

| Verification | Captures |
|---|---|
| Settings during playback | [Dark](screenshots/settings-dark.png) · [Nordic](screenshots/settings-nordic.png) · [Ivory](screenshots/settings-ivory.png) · [System](screenshots/settings-system.png) |
| After process relaunch | [Nordic](screenshots/restored-nordic.png) · [Ivory](screenshots/restored-ivory.png) · [System light](screenshots/restored-system-light.png) |
| System dark after reboot and compatible update | [System dark](screenshots/restored-system-dark.png) |
| Now Playing after Nordic restoration and an explicit Play action | [Now Playing](screenshots/restored-now-playing.png) |
| Controlled preference write failure | [Settings after rollback](screenshots/save-failed.png) |

## Probe controls

`SettingsStorageAndroidTest` uses test-local names and cleans up only those fixtures. The `ThemeAndroidTest` stress case runs in the regular suite. Set the instrumentation argument `settingsEvidence=true` to capture screenshots and keep its final Nordic selection in the dedicated device fixture for process-boundary checks.

Run `ThemeAndroidTest#isolatedThemeAndFavoritesSurviveHostControlledProcessBoundaries` separately on the isolated emulator. Pass `settingsDevice=seed` or `settingsDevice=restore` with `settingsTheme=nordic`, `ivory` or `system`. Pass `settingsNight=yes` or `no` to describe the Android appearance configured by the host. Force-stop the app and confirm its process has ended before changing the Android appearance or launching the next case. Preserve the fixture across restart and compatible update. Restore the original Android appearance after the probes.
