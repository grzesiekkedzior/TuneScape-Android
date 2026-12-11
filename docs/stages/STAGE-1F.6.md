# Stage 1F.6 — Reliability and production stabilization

## Baseline and scope

The starting branch was feature/architecture-foundation at `41444edcd28b8bed9d7d8ba77e4669583d184173`. The working tree was clean. That commit is the accepted Stage 1F.5B. The baseline evidence records 234 JVM passes per mode, 97 regular Android passes and seven separate opt-in skips, 21 resolved dependency reports, zero Lint errors and 21 online and 14 offline warnings. The actual preceding debug, release APK and AAB sizes are listed in the baseline audit. [Baseline test counts](../audits/stage-1f5b/test-counts.tsv) · [Baseline package sizes](../audits/stage-1f5b/package-sizes.tsv)

The stabilization scope covers the catalog, artwork, paging and one service-owned playback engine. The approved Compose design and current feature set remain the release baseline. The audit uses the app's ActivityScenario and UiAutomation integration, real Android decoder and session stack, bounded TLS fixtures, and the original synthetic radio tone. The controlled workloads and public smoke observations have separate results.

## Architecture and evidence

The app uses Activity-scoped ViewModels and application-scoped catalog and artwork ownership. The private MediaSessionService remains the sole audio engine owner. Its serialized commands, generation ownership, application UID and package check, and current-versus-historical snapshot distinction are used by the stabilization probes. The probes and test fixtures run from the Android test APK.

The four-window pager case verifies raw offset progression and old identity release across repeated 600-row windows, including an explicit retry at the same failed window boundary. The Android catalog and audio isolation case injects HTTP 502 and 503 through the catalog TLS fixture while the audio decoder continues the original request. The artwork case drives bounded batches through the checked HTTPS client, samples file descriptors after each drained batch, cancels an active request and checks in-memory eviction, disk retrieval and negative-cache behavior. The decoder corpus covers legacy WebP fixture generation when running on an older platform.

The audit includes a reproducible environment description, each historical finding with an explicit disposition, and a resource ownership review. [Audit index](../audits/stage-1f6/README.md) · [Findings](../audits/stage-1f6/findings.tsv) · [Resource ownership](../audits/stage-1f6/resources.md)

## Confirmed startup issue

On the committed production composition path, Android StrictMode reported two main-looper disk reads in `ContextImpl.getCacheDir` when the Activity first obtained the shared artwork store. Creating the store now retains a cache-directory provider. A worker resolves it when the disk cache is first needed. Off-main diagnostics may also access the disk cache. Disk storage location, file format, pruning, byte budgets and memory trimming retain their existing policy. A focused test constructs a store from the main dispatcher and verifies zero cache-directory lookups until a request reaches the worker.

The same StrictMode test passed on the corrected binary with zero recorded main-looper I/O violations. The disk accesses are a confirmed startup-thread violation. Their role in the historical HWUI ANR has not been established. [Before and after](../audits/stage-1f6/cold-start-io.tsv)

## Startup and idle behavior

The corrected host measurement completed 20 cold launches with a new process and 20 warm launches in the resident process. Android's reported TotalTime had a median of 1,742 ms cold and 347 ms warm. Cold minimum, nearest-rank P95 and maximum were 1,558, 2,182 and 2,252 ms. The warm values were 178, 598 and 618 ms. A separate hot return took 224 ms in the same process. The previous host attempt supplied a second set of 20 valid cold launches and rejected the named warm launch flag. The numeric task flags recovered the warm samples. Each valid launch and return was checked for the playback service and found none. The sample sizes do not support population tail estimates. [Timing summaries](../audits/stage-1f6/startup-summary.tsv) · [Per-launch data](../audits/stage-1f6/startup-measurements.tsv) · [First measurement attempt](../audits/stage-1f6/startup-first-attempt.tsv)

The two measured series recorded no package ANR or crash events. A separate ATrace capture recorded application creation, Activity resume and launch completion after 1,635 ms from the Activity Manager trace marker. The historical HWUI stall was not reproduced in the quiet, isolated configuration. Its root cause remains open. [Trace markers](../audits/stage-1f6/startup-trace.tsv)

## Continuous playback

The initial debug playback binary completed the 3,600.009-second controlled MP3 run on API 37. The same fixture call served the entire session. All 60 minute samples showed Playing and increasing decoder output. The decoder rendered 137,834 buffers, with zero observed underruns and zero non-Playing state transitions. The display was on for the first five minutes and off afterwards. The AVD stayed externally powered with light and deep idle both ACTIVE during sampled screen-off intervals. This covers emulator screen-off operation. Actual Doze entry, unplugged hardware sleep and audible device output remain separate checks.

At the last active sample the process had 176,321 KiB PSS, 18,829,232 native allocated bytes, 45,142,304 Java used bytes, 167 descriptors, 45 threads and one fixture call. After confirmed Stop and controller release, the process had 176,192 KiB PSS, 18,239,104 native allocated bytes, 45,634,112 Java used bytes, 135 descriptors, 40 threads and zero playback owners or fixture calls. The instrumented process retained the synthetic server, fixture allocations and system resources. The result shows cleanup at the service and socket boundaries and a plateau in the latter playback checkpoints. [Decoder samples](../audits/stage-1f6/long-duration-playback.tsv) · [Process samples](../audits/stage-1f6/resource-measurements.tsv) · [Power observations](../audits/stage-1f6/soak-power.tsv)

## Controlled lifecycle, artwork and failures

The final focused run passed the 50 Play and Stop, 50 station-switch, 30 Pause and Resume, 20 rapid replacement and 20 Stop-during-connection sequences. It verified startup of only one owner, retired work, confirmation of the private Stop, notification removal, recovery from a connection reset and exhaustion after four controlled attempts. The Android catalog and audio isolation case observed the existing audio connection during initial HTTP 502 and 503 failures and successful explicit Retry. The JVM and Android corpus covers bounded transport failures, parsing rules, cancellation and retention of visible pages and offsets. [Playback batches](../audits/stage-1f6/playback-stress.tsv) · [Failure coverage](../audits/stage-1f6/network-failure-tests.tsv)

The direct HTTPS artwork stress case decoded 140 unique thumbnails with four active and up to 16 queued requests from 20-request batches. It reached the 8 MiB bitmap cap, then verified memory trimming and disk reuse. An existing queue-saturation case separately exercises all 32 waiting slots. The samples showed zero active or pending work at repeated checkpoints. Final artwork disk occupancy was 60,340 bytes for this corpus. [Artwork stress](../audits/stage-1f6/artwork-stress.tsv) · [Resource interpretation](../audits/stage-1f6/observations.md)

The pager advanced through four 600-row windows in the JVM tests with unchanged raw-offset and retry semantics. The separate Android eviction test traversed 13 pages using 101 controlled gestures. Continue replaced the existing window while the service kept playing the evicted station on its original connection. Stop removed its selection and notification. The first two opt-in attempts stalled observing viewport progress. The successful driver allowed bounded alternate gestures while checking the actual visible rows. [Pagination attempts](../audits/stage-1f6/pagination-stress.tsv)

Eight same-UID SIGKILL trials targeted Idle, CatalogLoading, ArtworkLoading, Connecting, Buffering, Playing, Paused and Reconnect. Each trial observed the old process and service gone, a new process after explicit relaunch and no playback service during the follow-up window. Relaunch could cause intended catalog and eligible artwork traffic. The artwork case terminated an in-flight load. The cache's interrupted-write and corruption logic is tested separately. [Process-death evidence](../audits/stage-1f6/process-death.tsv)

## Public catalog and playback

The measured public catalog launch resolved de1.api.radio-browser.info, received HTTP 200 on its first TLS 1.3 call, and mapped 50 records in 1,285 ms. Content was observed at 1,644 ms. The combined playback smoke used Compose row actions for HTTPS and HTTP MP3 and reached Playing in 1,506 and 992 ms. It completed station replacement, Pause, Resume, Home, return and Stop with 991 rendered buffers. That combined attempt missed its AAC row. A separate AAC attempt encountered an HTTP failure before selection. Its single manual retry reached Playing over HTTPS in 3,207 ms using an AAC ADTS catalog record passed through the production Activity ViewModel. The decoder rendered 43 buffers while the lifecycle steps completed. These are service observations from a bounded validation window. [Public catalog](../audits/stage-1f6/public-catalog.tsv) · [Public playback attempts](../audits/stage-1f6/public-playback.tsv)

## Test automation stability

The four formerly unstable lifecycle and navigation cases each passed ten isolated repeats. The Search case initially passed six of ten. Its driver missed the result of the last gesture and sometimes queried stale viewport data. A failure capture showed the production screen displaying appended rows 95 through 100 and the next-page loader while UiAutomation returned rows 7 through 9. The corrected test observes the final gesture and refreshes the UiAutomation cache before viewport queries on API 34 and newer. It passed ten isolated repetitions after that correction. All original assertions on the appended page, replacement query, offsets and cancellation remain in the test. [Initial repeats](../audits/stage-1f6/flaky-test-attempts.tsv) · [Search diagnostic](../audits/stage-1f6/search-viewport-diagnostic.tsv) · [Final Search repeats](../audits/stage-1f6/flaky-search-cache-cleared.tsv)

## Build and packaging

The clean online and offline debug, JVM, debug Lint, release APK and release AAB tasks completed. Both JVM suites passed 236 cases, including all 234 accepted baseline cases. Lint reported zero errors and 22 online and 14 offline warnings. The additional online warning advertises a newer Gradle version. All 21 exported dependency comparisons matched the accepted build. Debug and release merged manifests were byte-identical in both modes. R8 9.5.29 reports minimum API 24. License and notice entries, native libraries and raster entries matched the baseline release archives. Release DEX inspection excluded the test probes, MockWebServer and the Kotlin compiler's shaded Guava namespace. [Build tasks](../audits/stage-1f6/build.tsv) · [Test counts](../audits/stage-1f6/test-counts.tsv) · [Lint diagnostics](../audits/stage-1f6/lint.tsv) · [Dependency graphs](../audits/stage-1f6/dependency-graphs.tsv) · [Manifest comparisons](../audits/stage-1f6/merged-manifests.tsv) · [Package inspection](../audits/stage-1f6/package-inspection.tsv)

Four complete API 37 regressions passed 99 regular cases each, including all 97 accepted Stage 1F.5B cases. Each run skipped eight opt-in cases. The last run used the final UiAutomation cache refresh. The interrupted second attempt has a start log without test XML or a Gradle outcome. It is recorded separately. [All Android attempts](../audits/stage-1f6/regression-attempts.tsv) · [Android cases](../audits/stage-1f6/android-tests.tsv)

| Artifact | Online bytes | Clean offline bytes |
| --- | ---: | ---: |
| Debug APK | 16,696,863 | 16,696,863 |
| Unsigned release APK | 4,095,906 | 4,095,906 |
| Release AAB | 7,045,382 | 7,045,313 |

[Package sizes and SHA-256 digests](../audits/stage-1f6/package-sizes.tsv)

## Compatibility, security and acceptance

The only available runtime was the isolated Android API 37 AVD. Its results cover the platform ImageDecoder path, notification controls, foreground playback, Activity recreation and media-key delivery. The earlier BitmapFactory runtime gap on API 24–27 remains open. Legacy media keys, the API 28 and 33 boundaries, and a separate API 34–36 configuration were unavailable. No physical device or accessory was attached. Physical audio routes, Wi-Fi to cellular changes, unplugged Doze and vendor suspend behavior remain owner checks. [Compatibility matrix](../audits/stage-1f6/compatibility-matrix.tsv) · [Physical-device checklist](../audits/stage-1f6/physical-device-checklist.md)

The security and privacy review covered the existing checked HTTP and HTTPS stream policy, catalog and artwork TLS, request and cache budgets, private session authorization and normal startup without playback. The app requests functional catalog and visible eligible artwork data. The review found no new tracking SDK, permission or telemetry path. [Security and privacy review](../audits/stage-1f6/security-review.md) · [Package isolation](../audits/stage-1f6/package-isolation.tsv)

**Verdict: PARTIAL PASS.** The available builds, playback endurance, resource and controlled functional evidence support the stabilization changes on API 37. The older Android runtimes and physical audio, route and power checks remain open. The historic HWUI stall and embedded build-tool Guava have separate dispositions. Begin Stage 1G only after owner review of this partial result. Keep the missing device checks as separate release verification.

## Licensing and rollback

The project remains GPL-3.0-only. Existing fixtures, licenses and attribution carry forward. The separate Kotlin Compiler Embeddable shaded Guava review tracks the susceptible build-tool copy and the availability of an official fix. [Guava review](../audits/stage-1f6/guava-review.md)

To reverse the stage, first preserve the current working tree, including new files, and review the Stage 1F.6 inventory and diff against `41444edcd28b8bed9d7d8ba77e4669583d184173`. Reverse only Stage 1F.6 hunks in the listed modified paths, and remove only the listed additions after review. Keep overlapping owner work, the approved design references, previous audits, the accepted catalog and artwork behavior, and the Stage 1F.5B playback implementation. Revalidate debug assembly, JVM, Lint and the device regression after rollback. [File inventory](../audits/stage-1f6/files.tsv)
