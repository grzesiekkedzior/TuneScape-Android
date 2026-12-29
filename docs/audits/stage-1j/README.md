# Stage 1J verification

[Revision and test inventory](verification-summary.txt) records the baseline, added case names and the two JVM run comparisons. The [stage design and safe rollback](../../stages/STAGE-1J.md) define the ownership and lifetime rules. The working tree began clean on the accepted Stage 1I.2F revision. [Implementation inventory](implementation-files.txt) lists the production and test paths. This directory also contains native emulator evidence, raw counts and SHA-256 inventories.

## Implementation inventory

| Owner | Changed paths and responsibility |
| --- | --- |
| Service and engine | PlaybackSessionService owns the deadline, retires callbacks and stops the common engine. SleepTimer validates presets and serializes replacement, cancellation and expiration. SessionPlayer hooks the existing transport Stop. |
| In-process phone binding | The application composition root publishes the service handle and elapsed deadline. MainActivity connects the shared state and the deferred favorites callback. PlaybackViewModel keeps the existing binding for idle setup and invalidates stale requests. |
| Android UI | The application shell owns the dialog visibility. SettingsScreen renders the playback row. PlayerScreens renders only the active full-player indicator. SleepTimerDialog and sleep_timer.xml provide preset selection, localized actions and the lifecycle-aware display. |
| Local tests | SleepTimerTest, PlaybackOperationsTest and PlaybackViewModelTest cover interval validation, queued callbacks, elapsed time, stop semantics, stream transitions and deferred playback. |
| Device tests | The instrumentation application overrides elapsed time only in the test process. The library, service, UI and theme suites exercise the common engine, lifecycle, authorization, timer actions and native captures. |

## Build and regression results

The Windows wrapper ran clean, then testDebugUnitTest, lintDebug, assembleDebug, assembleDebugAndroidTest, assembleRelease and bundleRelease with two workers. The offline run used --offline on both calls. The online run used normal repository resolution. Both used the same wrapper, platform, JDK and app configuration. See [task completion](build-tasks.txt), [offline results](artifacts-offline.txt), [online results](artifacts-online.txt) and [size deltas](sizes.tsv).

| Validation | Evidence |
| --- | --- |
| JVM | [Offline](jvm-offline.tsv) and [online](jvm-online.tsv) each passed 316 cases, with zero failures or skips. The 308 baseline identifiers remain present. |
| Debug Lint | [18 offline warnings and 30 online warnings](lint.tsv), zero errors. The additional online checks are version availability notices. The Stage 1I.2F counts by issue ID match. |
| Debug and release | Both clean passes assembled both debug APKs, the unsigned release APK and the release AAB. R8 ran in both builds. SHA-256 matched across the two runs for all four packages and mapping.txt. |
| Instrumentation | [Full Android runner](android-results.tsv) on the API 37 phone AVD ran 226 cases. 205 passed. The same 21 opt-in cases as the baseline reported assumptions. All 201 former mandatory passes are present. |
| New Android cases | [Four targeted passes](focused.txt) cover real idle settings with Activity recreation, shared fixture UI, playback after Activity closure and car browser selection with pause, resume, expiration and explicit Stop. |
| Adaptive inventory | [Visual audit](visual.md) covers the inactive reference, the active indicator, cancellation, theme inventory and font scaling. |

The final [Gradle connected run](connected.txt) passed. Its [class and case results](gradle-connected.tsv) match all 226 identifiers and outcomes of the direct runner. There were 205 passes, 21 skips, no errors and no failures. The focused run took place before the two clean builds. The installed debug app matched the clean debug APK digest. The pre-clean test package had different archive bytes. Comparing every uncompressed ZIP entry found identical entry names and content digests. The final Gradle run installed the rebuilt APKs.

The Android table uses class, case, Stage 1I.2F status and current runner status, in that order. Assumption entries are conditional and excluded from the regular pass count. The raw runner's OK (226 tests) includes them. Palette probes ran separately and do not inflate the ordinary suite. The accelerated tests advance a test-only elapsed source and invoke the same due check used by the service. They exercise session publication and actual controlled stream teardown. They do not measure OEM wakeup latency.

## Failure analysis

The first offline configuration lacked the release Compose mapping tool in the local cache. Normal repository resolution populated the cache. An intermediate combined build timed out in the existing catalog socket discovery fixture. Lint's Kotlin frontend also failed while analyzing the in-progress UI test file. An overlapping cleanup could not remove a connected runner output file on Windows. The clean passes above ran after that file was released with limited parallelism. Both retained the existing test expectations, Lint checks and timeout values.

The first Gradle connected pass preserved all 201 baseline passes and 21 assumptions. The new accessibility assertion dereferenced a null text value on a merged Settings container. The corrected test waits for the actual numeric time label. The [focused rerun](focused.txt) and full on-device run passed. A subsequent Gradle connected run passed the four new cases but timed out in the unchanged catalog pagination case while revealing the first appended Polish station. That case had passed both previously and in the full direct Android run. The [standalone Gradle retry](catalog-retry.txt) passed. There was no catalog change, test exclusion or timeout increase.

The first dependency inspection encountered ambiguous self-project artifact variants on the unit-test compile classpath. The final collector resolves graph edges for every component and hashes external module files independently of the project output.

Lint continues to flag earlier unchecked parser results, a label, dependency versions, the exported browser service, the network configuration, unused resources and KTX suggestions. The Media3 deprecated override, the existing artwork accessibility test, external browser Java probe and Gradle host Unsafe warnings remain visible. Release builds use the established optimizer configuration. No baseline, suppression, exclusion or test filter was added to obtain the clean results.

## Security and dependencies

The [configuration comparison](configuration.tsv) records tracked path, accepted Git blob, current blob and equality. This covers the manifests, declared versions, build scripts, wrapper configuration and license notices. Both service and Activity are in the same process. Timer access uses an internal reference only. The existing private Stop command checks its authorized caller and argument shape before cancellation. The Media3 transport callback disarms the timer on Stop. The exported library and notification capability checks retain their original scope. The controller allowlist, platform browser, external UID rejection and browser playback tests run on the emulator. Android Auto projection and vehicle testing remain pending.

The [graph comparison](dependency-graphs.tsv) covers two buildscript graphs, three Kotlin compiler inputs, eight application/test compile and runtime graphs and eight external artifact inventories. The [init script](compare-graphs.gradle) records sorted requesting, requested and resolved identifiers. Each external artifact row includes the owning component, file name and SHA-256. The baseline uses Gradle inputs extracted directly from HEAD before any commit. Both executions used the same SDK and offline cache. Set the stageDir system property to a fresh absolute report directory and run the app compareStageGraphs task with --offline, --no-configuration-cache and -I pointing to the script. Compare corresponding output hashes between the two runs. All 21 pairs matched.

No runtime library or license change was needed. [Native libraries and notices](licenses-native.tsv) list production archive, path without the bundle module prefix, byte length and SHA-256. Debug APK, release APK and AAB agreed on all 18 entries. The application ID, SDK levels, permissions, manifests, build inputs, schema, third-party notices and GPL-3.0-only terms have no changes.

## Behavior covered by the new tests

- The clock fixture exercises all six intervals, rejection without losing a valid deadline, last-second rounding, early and late delivery, duplicate callbacks, cancellation and replacement in the same tick and at the expiry boundary. Wall-clock time is absent from the domain API.
- The playback machine follows station replacement, pause, resume, transport failure, delayed retry, buffering and late output. The phone owner drops an obsolete asynchronous favorite result and a selection waiting on controller attachment.
- The idle Activity test opens Settings, starts the service from idle without starting a station, recreates the Activity, replaces the deadline and cancels. The full-player test checks both entry points and the accessibility tree after cancellation.
- The library fixture controls the shared engine from an authorized MediaBrowser. A pause and resume keep the deadline. Elapsed-time expiry clears the item on the browser and the phone. Starting again and explicitly stopping cancels the next timer. The service test keeps a separate observer through Activity recreation and closure, then verifies Idle, removal of the shared selection and the platform controller leaving Playing.
- The regular suite includes the existing car command restrictions, forged client and separate UID, media button, notification, screen-off, task removal, pause retention and engine release tests. The stage-specific deterministic device tests inject elapsed time. The existing background tests exercise actual display changes.

## Limits

Local controlled fixtures exercise the production playback and session paths. UI selection and replacement do not require a live catalog. Expiration tests use injected elapsed time on the shared engine. No physical suspend timing, vendor process survival, public streaming endurance, Android Auto projection, vehicle or publication claim follows from this report. Release artifacts remain local. The owner retains the acceptance decision.
