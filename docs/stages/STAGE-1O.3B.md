# Stage 1O.3B — Compatibility & Final Regression

**PASS WITH LIMITATIONS** for TuneScape 1.0.0 (1). The standard phone suite passed. Three optional tablet runs failed at the same Sleep Timer accessibility assertion. No reproducible release-blocking application defect was established. The owner can accept 1O.3B and authorize 1O.3C — Release Compliance & Documentation. Acceptance is pending. Publication stays on hold and Stage 1L stays deferred.

[Evidence and reproduction](../audits/stage-1o.3b/README.md) · [Regression checklist](../audits/stage-1o.3b/checklist.md) · [Build extracts](../audits/stage-1o.3b/gradle.txt) · [Android](../audits/stage-1o.3b/android.csv) · [JVM](../audits/stage-1o.3b/unit.csv) · [Focused attempts](../audits/stage-1o.3b/focused.txt)

## Baseline and validation

Clean `feature/architecture-foundation` at `57f7f53046f30cb376927d26b1dc934d44ffab37`. The diff from the [1O.3A](STAGE-1O.3A.md) starting point is documentation only. The owner accepted that audit with limitations and closed [1O.2C.5B](STAGE-1O.2C.5B.md). [Roadmap](../ARCHITECTURE.md) and [host inventory](../audits/stage-1o.3b/environment.txt). This audit adds documentation, raw screen evidence and report extracts only.

| Task | Status | Elapsed and scope |
| --- | --- | --- |
| assembleDebug | PASS | 4.08 s, up-to-date |
| testDebugUnitTest | PASS | 3.61 s up-to-date, then forced, 334 PASS, 0 FAIL, 0 SKIPPED |
| lintDebug | PASS | 3.61 s with reused report, then fresh analysis and reporting. 0 errors, 29 warnings |
| assembleRelease | PASS | 3.71 s, existing unsigned build variant, build only |
| assembleDebugAndroidTest | PASS | 4.33 s, up-to-date |
| connectedDebugAndroidTest | PASS | 24m 12s Gradle, 237 entries, 216 PASS, 0 FAIL, 21 SKIPPED |

The forced JVM and lint invocation took 157.80 s combined. All 237 Android identities and outcomes match 1O.3A (28m 55s). The 21 assumption skips are separate from regular passes. They include live services, opt-in measurement, screenshots, stress and restart fixtures. Selected probes ran separately. The intentional Favorites process kill returned a runner crash marker. The database reopen test recovered only committed state offline. Settings and artwork selections survived separate force-stop and restore runs.

[Lint](../audits/stage-1o.3b/lint.txt) again reports 29 warnings including the exported media service, cleartext base configuration, dependency notices, ignored token-reader results, unused resources and KTX suggestions. The connected task also printed a protobuf Unsafe deprecation warning on JDK 25. The service authorizes callers in code and the progressive playback policy permits HTTP subject to destination checks. The already accepted supply-chain and transport decisions remain relevant to release review.

## Runtime matrix

| Android or behavior | Status | Scope |
| --- | --- | --- |
| API 24 minimum, 25–27 | BLOCKED | No image or handset. Pre-O navigation scrim and artwork cache branch, legacy service, decoder and browser paths remain runtime gaps |
| API 28–32 including 29/30 storage | BLOCKED | No image. Android 9 bitmap and caller-trust branches, storage transition, background service limits and 31/32 launch restrictions require separate devices |
| API 33–36 | BLOCKED | No image. Notification behavior, service start restrictions, focus and edge-to-edge changes unverified on these releases |
| Android 17 API 37, target, compile and newest installed | PASS | One x86_64 Google Play phone AVD. Version 1.0.0 code 1, min 24. No upper SDK cap declared |
| Installed permissions and storage on 37 | PASS | Internet, network state and foreground service grants including mediaPlayback. No runtime storage permission. App-private preferences, cache, non-backup SQLite, malformed data, limits and reopen tests |
| Service and controller lifecycle on 37 | PASS | Start, media notification, background continuation, task removal, expiry of paused notification, screen lock, transport and release. Engine focus policy covered by JVM simulation |
| Actual foreground denial, OEM notification policy, OS kill during active playback | NOT TESTED | Test process interruption targeted storage. Service returns START_NOT_STICKY and owns volatile playback and timer state |
| Android Auto projection | BLOCKED | Windows DHU present. Only Android Auto stub 1.2.565520-stub installed, no active head unit server. Phone protocol tests passed. No vehicle observed |
| Physical phone, tablet, foldable, ARM, other OEM and release execution | NOT TESTED | No physical device attached. SDK inventory covers the local machine |

## Display and lifecycle matrix

One AVD with temporary overrides. Successful rows include application assertions and review of the linked states. The native probe verifies layout mode, rendered audio, transport geometry in dual pane, the reachable 48 dp catalog action in short mode and Stop. Dark/light system configuration also ran separately in the automatic theme-following case. Gesture navigation was enabled. Portrait, landscape, reduced motion, accessibility action separation, large font and labels retained their baseline assertions.

| Window in dp, dpi, font | Status | Observation |
| --- | --- | --- |
| 360 × 640, 320, 100% | PASS | [Ivory phone](../audits/stage-1o.3b/small-portrait-02-playing.png), [full player](../audits/stage-1o.3b/small-portrait-03-full-player.png). Scrollable list continues under fixed region. Visible player and navigation actions are separate |
| 411 × 914, 420, 100% | PASS | [System dark](../audits/stage-1o.3b/phone-portrait-02-playing.png), [timer](../audits/stage-1o.3b/phone-portrait-03-timer.png). Fallback initials, album art and metadata, catalog transport and Mini Player agree |
| 914 × 411, 420, 100% | PASS | [System light](../audits/stage-1o.3b/phone-landscape-02-timer.png), [cancel](../audits/stage-1o.3b/phone-landscape-02-canceled.png). Active and inactive indicators in right pane |
| 686 × 343, 420, 100% | PASS | [Short phone](../audits/stage-1o.3b/short-phone-landscape-02-playing.png). Header yields space. Partial scroll rows visible, first action reachable. [Player](../audits/stage-1o.3b/short-phone-landscape-03-full-player.png) |
| 480 × 1013, 480, 100% | PASS | [Large phone](../audits/stage-1o.3b/large-handset-portrait-03-timer.png), Nordic. Long probe, 190.67 s |
| 853 × 1280, 240, 130% | PASS | [Dual-pane tablet viewport](../audits/stage-1o.3b/tablet-font-portrait-02-playing.png). Long multilingual text wraps. Three active transport targets met the size and non-overlap assertions before capture |
| Same tablet, timed playback accessibility lookup | FAIL | Two attempts at 130% and one at 100% timed out at the indicator assertion. Inspect the diagnosis below |
| 853 × 1280 to 673 × 907, 240, 130% | PASS | [Offline cold](../audits/stage-1o.3b/cold.png), [resized](../audits/stage-1o.3b/resized.png), [hot return](../audits/stage-1o.3b/warm.png). Real freeform task changed from two panes to one, retained Discover, failure feedback and Retry. [Task bounds](../audits/stage-1o.3b/windows.txt) |
| Dual to compact, rotation with playback, theme change, timer controls, dialogs and history confirmation | PASS | Adaptive player and pagination cases, system-follow, history, timer, artwork and About cases. No obscured fixed controls or system bar collisions in inspected states |
| Split screen with Settings | PASS | [Half height](../audits/stage-1o.3b/split-screen.png), [short dialog](../audits/stage-1o.3b/split-dialog.png), [scrolled choices](../audits/stage-1o.3b/split-scrolled.png) and [return](../audits/stage-1o.3b/split-restored.png). Discover to Settings, drag divider, select a different duration, Close. Timer stayed off and Settings retained its route |
| Fold hinge, cutout variations, three-button navigation, extreme text scale | NOT TESTED | [1I.2E](STAGE-1I.2E.md) has earlier cutout and three-button evidence |

## Findings, severity and release impact

**F1 · Medium validation risk, reproducible on the tablet viewport.** In the optional ThemeAndroidTest adaptive evidence case, use 1280 × 1920, 240 dpi, system light, portrait, dual layout, overview and sleep evidence. The first invocation incorrectly requested compact mode and failed at line 933 in 15.284 s. That invocation is a setup FAIL. Correcting the selector left the actual timer check intact. It failed twice at font scale 1.3 (338.466 and 128.428 s) and once at 1.0 (342.011 s). All three stopped at [line 980](../audits/stage-1o.3b/tablet-stack.txt). The generic search timeout message originates from the shared accessibility driver. This test is waiting for the sleep-indicator tag in the active accessibility tree after starting a 30-minute deadline. Later cancellation assertions in these runs are BLOCKED.

During the repeat the [before](../audits/stage-1o.3b/repeat-font-portrait-02-playing.png), [29:49](../audits/stage-1o.3b/timer-visible.png) and [29:38](../audits/stage-1o.3b/timer-later.png) states show a working visual countdown. [Frame totals](../audits/stage-1o.3b/tablet-samples.txt) advanced. Manual offline [selection](../audits/stage-1o.3b/timer-menu.png), [Start](../audits/stage-1o.3b/timer-running.png), [active dialog](../audits/stage-1o.3b/timer-stop.png) and [Cancel](../audits/stage-1o.3b/timer-clear.png) passed at 130% without a selected stream. The standard timer suite passed. [1J](../audits/stage-1j/visual.md) recorded a dark dual-pane check at 130%. Palette, geometry and run order differ, so the onset of the lookup problem is unknown. The system-light phone landscape probe also found and canceled the indicator. Accessibility delivery during active animation, delayed instrumentation synchronization or a transient semantics state could explain the missed node. Screen reader access on a playing tablet is unresolved. The current evidence supports a validation defect or gap, with no established timer malfunction. Review with a physical tablet and screen reader before release. Capture the deadline write, accessibility tree and runner stack together. If the tag is absent in a synchronized tree, inspect its semantics in SleepTimerDialog.kt. If the driver stalls, isolate the blocking lookup before considering a test-only fix. Leave the existing timeout in place. No code change authorized.

**F2 · Medium timing risk, variable.** The adaptive case improved from 396.083 s to 33.103 s with 38.068 s on repeat. A relaunch occurred within three seconds of the recorded start. The earlier empty-state assertion passed in 2.192 and 5.214 s. A different [Popular cancellation case](../audits/stage-1o.3b/navigation.png) took 119.431 s versus 12.250 in 1O.3A and 5.704 in isolation. The first large-font palette loop took 161.589 s versus 88.017. The navigation probe deliberately holds a call and waits on accessibility and framework idleness. The sampled screen shows the fixture loading and the app in focus. No input or animation override advanced the suite. Capture runner and main stacks before the next slow transition. No production freeze demonstrated.

**F3 · Medium responsiveness risk, repeated.** The same quick [catalog probe](../audits/stage-1o.3b/StationScroll.txt) counted 352/670 late frames playing (52.5%) and 241/554 paused (43.5%), versus 62.8% and 41.8% in [1O.3A](STAGE-1O.3A.md). Users may see uneven scrolling. The active drawing path and emulator scheduling remain candidates. Compare release traces on hardware before prioritizing rendering changes.

**F4 · Low fixture risk, repeated.** [Stress](../audits/stage-1o.3b/Stress.txt) passed. There were 185 sockets with zero owners and calls at final idle and nine after fixture cleanup, compared with 183 and nine before. Separate server and client processes if real-world descriptor growth appears. The full progressive/HLS switch case passed in 16.917 s and the repeat took 20.516 s. The [historical 12-second operation timeout](../audits/stage-1o.2b/validation.md) remains a timing watch. These durations include multiple operations.

**F5 · Medium power uncertainty.** The previous 221 versus 93 process CPU seconds over an hour remains unresolved. The stress run covered command churn only. Stage 1P.2 owns the matched screen-on/off CPU and battery comparison, representative signed-release profiling and extended production soak. Also repeat audio route changes, weak connectivity and sleep timing on hardware.

## Decision and handoff

The full standard suite is green. The [separate probe ledger](../audits/stage-1o.3b/focused.txt) has 14 PASS and four FAIL JUnit outcomes plus the intentional process termination. The two non-JUnit resource probes passed separately. The tablet failures remain open and are excluded from any claim of full compatibility. The historical radio provider probes remain SKIPPED. No changes were made to assertions, timeout values, production code, approved layouts, dependency inputs, network rules or signing.

The owner must explicitly accept these limitations and decide whether to require tablet accessibility and additional OS runs before advancing. Before publication, cover API 24, 26, 28, 30, 31, 33, 34, 35 and 36, a real phone and tablet, Auto projection and vehicle, host identity and OEM service behavior. Resolve the residual release decisions in 1O.2C.5B and perform the deferred live update check when the endpoint becomes available. A reproduced inaccessible control or a failure to stop audio on a supported device would require a release hold and owner-approved correction. Stage 1O.3C has not started.
