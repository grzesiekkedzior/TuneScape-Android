# Stage 1F.6 audit

The [stage report](../../stages/STAGE-1F.6.md) records the disposition, changes and rollback. [Environment](environment.md) · [Finding inventory](findings.tsv) · [Resource ownership](resources.md) · [Security review](security-review.md) · [Compiler Guava review](guava-review.md) · [Compatibility matrix](compatibility-matrix.tsv) · [Physical-device checklist](physical-device-checklist.md)

## Results

- Build and release verification. [Gradle task results](build.tsv) · [Test counts](test-counts.tsv) · [Lint diagnostics](lint.tsv) · [Resolved dependencies](dependency-graphs.tsv) · [Merged manifests](merged-manifests.tsv) · [Package sizes and hashes](package-sizes.tsv) · [Package entry differences](package-entry-differences.tsv) · [R8 and package inspection](package-inspection.tsv) · [Test and compiler package isolation](package-isolation.tsv)
- Android regression and coverage. [Full attempts](regression-attempts.tsv) · [Case results](android-tests.tsv) · [Isolated repetitions](flaky-test-attempts.tsv) · [Network failure coverage](network-failure-tests.tsv) · [Pagination attempts](pagination-stress.tsv) · [Process-death trials](process-death.tsv)
- Startup and resource probes. [StrictMode before and after](cold-start-io.tsv) · [Startup attempts](startup-attempts.tsv) · [Startup timing](startup-summary.tsv) · [Per-launch data](startup-measurements.tsv) · [Hot return](startup-return.tsv) · [Startup trace markers](startup-trace.tsv) · [Playback stress](playback-stress.tsv) · [Long-duration decoder output](long-duration-playback.tsv) · [Power observations](soak-power.tsv) · [Resource measures](resource-measurements.tsv) · [Artwork stress](artwork-stress.tsv) · [Interpretation](observations.md)
- Bounded public observations. [Catalog](public-catalog.tsv) · [Playback](public-playback.tsv)
- [Complete changed-file inventory](files.tsv)

The Search regression investigation kept separate records for the first correction, an exact-row probe and a different gesture driver. These experiments retain the failures for comparison. The targeted diagnostic compared the model, UiAutomation and screenshot. [First correction](flaky-search-before-final.tsv) · [Exact-row experiment](flaky-search-exact-row.tsv) · [Alternate gesture experiment](flaky-search-alternate-gestures.tsv) · [Viewport diagnostic](search-viewport-diagnostic.tsv) · [Final cache-refresh repeats](flaky-search-cache-cleared.tsv)

## Reproduce the controlled runs

Build and install the debug and test APKs on the isolated API 37 TuneScape AVD. Check its ADB serial before running a probe. Each mode uses the existing Android runner and is separate from the regular JUnit count. Soak60 plays for an hour, with the screen on during the first five minutes and off during the remaining session. Stress uses the private controller to execute the controlled command batches. ColdInitialization reports Android StrictMode diagnostics.

```powershell
$pkg = 'io.github.grzesiekkedzior.tunescape'
$serial = 'emulator-5586'
adb -s $serial shell am instrument -w -r -e playbackLifecycleProbe Soak60 "$pkg.test/$pkg.PlaybackTestRunner"
adb -s $serial logcat -d -s TuneScapeLifecycleProbe -v raw
adb -s $serial shell am instrument -w -r -e playbackLifecycleProbe Stress "$pkg.test/$pkg.PlaybackTestRunner"
adb -s $serial logcat -d -s TuneScapeLifecycleProbe TuneScapePlaybackStress -v raw
```

Run the host script on the same isolated AVD with `ANDROID_HOME` set and choose a different output directory for each attempt. The startup mode samples the installed debug APK outside instrumentation. The trace mode captures a separate launch. The process mode reuses the Stage 1E SIGKILL harness and the expanded controlled phases. The flaky mode runs the five previously unstable JUnit cases individually.

```powershell
python docs/audits/stage-1f6/run-device-audit.py $serial .gradle/stage-1f6/startup startup
python docs/audits/stage-1f6/run-device-audit.py $serial .gradle/stage-1f6/startup-trace trace
python docs/audits/stage-1f6/run-device-audit.py $serial .gradle/stage-1f6/process process
python docs/audits/stage-1f6/run-device-audit.py $serial .gradle/stage-1f6/flaky flaky --repeats 10
```

Raw Gradle logs, Gradle test XML, emulator output, app diagnostic logs and traces are kept under the ignored `.gradle/stage-1f6/` directory. The published records contain measured results and fixed classifications. Preserve the historical stages and their original evidence.
