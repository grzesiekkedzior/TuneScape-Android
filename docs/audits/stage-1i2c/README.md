# Stage 1I.2C audit

## Design and interaction

The owner-approved PNG applies to the Mini Player. The panel uses the existing theme surface, outline, accessible foreground and text styles. It follows the reference's order of header and chevron, artwork and station details, then full-width activity. The activity drawing uses the theme accent because the reference's cyan is specific to its illustration. Screen content and bottom navigation retain their existing layout.

Compose gives the panel a single labelled click action. The transport controls are independently clickable descendants. The chevron and waveform add no independent accessibility announcement. The panel retains the existing fallback status and final retry reason. Long names and titles can wrap without displacing the transport targets horizontally. The controller still owns confirmed Stop, selection, metadata and playback state.

## Animation

The existing full-player motion gate is shared with the Mini Player. It reads playback eligibility, Activity lifecycle, focus, interactive screen, lock state and the platform motion setting. The Mini Player delays at least 33 ms between requested frames. Its Canvas reads the phase, so a phase change invalidates drawing and leaves station list composition alone. The phase resets on Pause, buffering, error, disconnect, disabled motion and backgrounding. Confirmed Stop removes the panel, and the full Now Playing route disposes the Mini Player animation. The full-player sizing, placement and sampling behavior are retained.

## Performance method

The existing Stage 1I.2B FrameMetrics probe runs the same 200-station fixture with controlled, rendered progressive audio. A test-only switch displays the baseline Mini Player or its updated implementation with the confirmed-playing flag. It runs each interaction mode, three vertical swipes and three turning swipes each. Frame percentiles and missed deadlines use Android Window FrameMetrics. Row commits count instrumented row composition calls. CPU and PSS describe the instrumented process, including the player, fixture server and Android services. The same API 37 emulator, Debug build type, display and coordinates are used for both revisions. The findings describe short measurements on software graphics. [Android FrameMetrics](https://developer.android.com/reference/android/view/FrameMetrics)

### Measured comparison

| Interaction | Path | Frames before → after | Janky frames before → after | Jank % before → after | p50 ms | p95 ms | p99 ms |
|---|---|---:|---:|---:|---:|---:|---:|
| Play button only | Turning | 58 → 124 | 32 → 60 | 55.17 → 48.39 | 38.55 → 46.38 | 68.55 → 67.73 | 84.47 → 68.86 |
| Play button only | Vertical | 66 → 114 | 41 → 67 | 62.12 → 58.77 | 54.42 → 50.36 | 76.43 → 68.12 | 84.33 → 84.43 |
| Whole row | Turning | 116 → 144 | 47 → 60 | 40.52 → 41.67 | 49.99 → 50.50 | 69.04 → 68.16 | 84.56 → 89.42 |
| Whole row | Vertical | 115 → 127 | 54 → 66 | 46.96 → 51.97 | 50.22 → 50.45 | 84.01 → 85.53 | 117.51 → 119.06 |

All 12 swipes moved the list in both revisions. No FrameMetrics samples were dropped. Row commits were 45 → 48, 48 → 45, 45 → 48 and 44 → 41 respectively. Counts reflect rows entering the viewport during scrolling. Canvas phase state is read in the draw phase. The trace and source limit the continuous animation work to drawing the small waveform. The whole-row vertical jank rate rose by 5.01 percentage points and p95 rose by about 1.5 ms. Other p95 values improved. These short software-rendered measurements do not establish device-wide frame pacing or battery behavior.

| Interaction | CPU ms before → after | Wall ms before → after | PSS KiB before → after | Threads before → after | FDs before → after |
|---|---:|---:|---:|---:|---:|
| Play button only | 6,259 → 9,110 | 9,254 → 9,235 | 160,799 → 165,207 | 54 → 55 | 206 → 207 |
| Whole row | 7,662 → 9,591 | 9,516 → 9,378 | 168,559 → 174,197 | 53 → 55 | 209 → 207 |

The measured CPU increase is approximately 46% and 25%, respectively. PSS increased by approximately 4.3 MiB and 5.5 MiB. Both revisions retained one stream request, one player owner, one active call, successful audio output and zero artwork requests in this controlled scenario. These resource costs require physical-device review. The measured list movement and frame-duration percentiles indicate the gesture correction remains effective.

Settled 900 ms windows of the focused Mini Player lifecycle probe produced 17 frames and 428 ms process CPU during playback, zero frames and 96 ms CPU with the screen off, zero frames and zero CPU during Pause, zero frames and 4 ms CPU in the background, and zero frames and 1 ms CPU after Stop. The process includes the fixture and Android services. The same test checks static bars during buffering, connection, error and disconnection, motion scale zero, reopening after expansion, and resumed animation after screen wake and Activity foregrounding.

Raw per-run observations are in [frame-runs.tsv](frame-runs.tsv), aggregates in [frame-summary.tsv](frame-summary.tsv), and resource samples in [resources.tsv](resources.tsv).

## Focused visual tests

The three `MiniPlayerAndroidTest` methods passed together on API 37 (40.213 seconds). The fixture uses controlled state and locally generated artwork bytes. Actual progressive rendering is exercised separately by the scroll probe. The tests verify expansion regions and independent transport, accessible action and Back, motion and lifecycle, all theme accents, the narrow large-font layout and the final retry reason. During development the initial exact accessibility-text lookup timed out because the clickable panel merges descendant text. The final test locates the complete message in the refreshed merged text or exact state description. The production responsive layout stacks transport controls when needed.

Separate emulator runs of the expansion and transport test passed under the confirmed three-button navigation overlay (16.257 seconds) and under locked landscape rotation with that overlay (10.672 seconds). The emulator was returned to free rotation and gesture navigation before the regression suite. The portrait captures use the regular gesture navigation inset.

The [native screenshots](../../stages/STAGE-1I.2C.md#native-visual-evidence) were captured at 1080 × 2400 on the emulator. The reference PNG remains at `docs/design/references/10-Mini-Player-Enhanced.png` with SHA-256 `aa4d6a25b6d2acaaf66bc74eee3a47e0ce94a4cd7f6ab47e7f97184d57b66a62`.

## Public catalog observation

The opt-in `DiscoverLiveProbe.observeOnePublicPopularPage` passed separately from the deterministic suite. Normal Android mirror discovery selected `de1.api.radio-browser.info`, one TLS 1.3 request returned HTTP 200 with a 60,269-byte response, and 50 stations were mapped and displayed. The request took 3,808 ms and content became visible in 4,401 ms. This single sample documents availability during execution. Public 503 responses observed by the owner remain possible. No catalog networking behavior was changed and the deterministic regressions remain independent of the public service.

## Build and package audit

The clean offline command sequence (`clean` then `assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug assembleRelease bundleRelease`) exited successfully. All 290 JVM test identifiers matched the Stage 1I.2B baseline, with zero errors, failures or skips. Lint completed with 16 warnings in the same categories and counts as the baseline. R8 and release APK/AAB generation completed. The following sizes are the actual ZIP-checked offline outputs in bytes.

| Artifact | Stage 1I.2B | Stage 1I.2C | Delta |
|---|---:|---:|---:|
| Debug APK | 17,089,128 | 17,089,128 | 0 |
| Unsigned Release APK | 4,382,181 | 4,398,565 | +16,384 |
| Release AAB | 7,486,186 | 7,489,815 | +3,629 |

The merged Debug and Release manifests were byte-identical to the accepted baseline. `aapt2 dump permissions` produced identical output for each APK. Native-library and license/notice entries were identical; the ZIP entry sets were identical and the reference PNG was absent from the packaged application. R8 mapping contains the Mini Player, existing Now Playing and both waveform methods. The project configuration, version catalog, manifest source, license and `THIRD_PARTY_LICENSES.md` have unchanged Git content. All Android/Compose APIs used are already approved. No dependencies, permissions, fonts or external artwork were introduced. The owner supplied the reference for documentation; the screenshots use synthetic fixture artwork and existing colors.

The independent clean online run also passed every task and all 290 JVM cases. Online lint produced the accepted 24-warning inventory, which includes additional version checks that are unavailable offline. The APKs and AAB had identical SHA-256 digests in the online and offline runs. The separate `:app:auditResolved` dependency resolution succeeded and all 21 baseline dependency graph and artifact inventory files were byte-identical. See [build-validation.txt](build-validation.txt) for actual counts, hashes, sizes and ZIP differences.

## Connected Android regression

The API 37 `connectedDebugAndroidTest` run discovered 183 cases. It used a separate build directory with identical source bytes to allow the clean build audit to run without deleting the connected build outputs. The connected Debug APK had the same SHA-256 as both audited Debug APKs.

The full Gradle invocation exited 1. Before interruption it completed 151 regular cases and 12 expected opt-in skips. The existing `CatalogPaginationAndroidTest.popularAppendsKeepsRowsOnFailureAndRetainsPositionAfterRecreation` reported an assertion failure at line 87. The existing `DiscoverPopularAndroidTest.navigationCancelsPendingHttpsCallAndReturnStartsOneNewRequest` subsequently stopped reporting progress for more than three minutes. The test process was deliberately stopped on the isolated emulator. Gradle also recorded a synthetic `android-test.testRunFailed` result because the instrumentation was interrupted.

The failed case, all remaining regular cases and the outstanding opt-in selectors were rerun in separate instrumentation invocations using the audited offline APKs. The pagination case passed in 25.046 seconds. The interrupted HTTPS cancellation case passed in 5.332 seconds. The three Discover Search cases, four station-row gesture cases and the regular UiFoundation cases also passed. All three new Mini Player cases passed again together on the final APK in 30.792 seconds. The final per-case inventory contains 169 regular passes, 14 expected opt-in skips and no missing or unresolved cases. The public catalog opt-in was exercised separately as documented above. The other opt-ins retain their baseline gating.

The regression includes controlled progressive and HLS audio rendering and continuity during station flings, catalog and player navigation, selection changes, Favorites and Settings, Activity recreation, and service/controller lifecycle transitions. It also retains the existing HTTP, stream security, decoder, playlist and HLS validation cases. The [per-case inventory](android-results.tsv) preserves the initial failure and subsequent successful attempts. The combined evidence gives complete case-level coverage. A single uninterrupted passing Gradle connected invocation was not observed.

## Stage file boundaries

The [changed-file inventory](changed-files.txt) records the source, test, reference and audit deliverables for Stage 1I.2C. The owner supplied three additional theme references (`11-Theme-Phosphor.png`, `12-Theme-Odyssey.png` and `13-Theme-Last-Signal.png`) during the resumed validation. Those files remain intact in the working tree for future stages and are outside the Mini Player change inventory.

## Physical-device acceptance

- Check the new header and chevron against the approved Mini Player reference. Verify expansion from the header, chevron, artwork and lower panel and confirm independent playback controls with touch and TalkBack.
- Verify that the Mini Player clears the catalog and navigation on a narrow phone, in landscape and at large font scale. Check gesture and three-button navigation, long metadata and retry errors.
- Listen to progressive and HLS audio while switching screens, recreating the Activity and scrolling in both interaction modes. Verify that reduced motion, backgrounding and screen-off suspend the wave.
- Review the active accent on each existing theme and both effective System appearances. Check long-session frame pacing and battery behavior on the device.

## Safe rollback

Compare the stage inventory with `0bb1517` and preserve overlapping changes and the approved reference image. Revert the Mini Player layout, its animation addition, and the associated tests and evidence together. The stage changes no persistent data format. Build and verify the previous miniature player, station-row gestures, progressive audio and HLS before replacing an installed artifact.

## Post-review waveform lifecycle correction

The physical-device owner reported continuous playback with a frozen waveform after screen-off and unlock. Source inspection identified a stale state path shared by Mini Player and Now Playing. Previously the availability value was set by the screen/user-present receiver and its initial read. When the receiver read `isKeyguardLocked == true` before dismissal completed, subsequent lifecycle and focus changes only reevaluated the cached boolean. The animation effect consequently could remain in its static state even with active audio and an interactive, unlocked foreground window.

The new receiver and cancellable screen check are scoped to active playback, resumed lifecycle and focused window. On eligible entry the gate reads the current state immediately. A locked interactive screen is rechecked with a 100 ms suspending delay while eligibility lasts. Screen-off immediately clears availability, and loss of eligibility or composition cancels the wait and unregisters the receiver. The duration observer uses its existing conflated channel and off-main settings read, and the phase retains one `LaunchedEffect` per composed waveform. No animation updates are scheduled by the waiting coroutine. The drawing code and Mini Player frame pacing are unchanged.

The regression tests in `PlaybackWaveformTest.kt` model the early-notification sequence deterministically, including the absence of a subsequent broadcast, screen-off and cancellation. The new method `CatalogPlaybackAndroidTest.waveformsResumeAfterUnlockDuringContinuousPlayback` checks actual decoder output while the display is off, waveform pixels after waking, repeated cycles, full player, paused unlock, resume, Home, recreation, Stop and subsequent playback. The API 37 emulator initially had the lock screen disabled. The pre-correction APK did not reproduce a frozen waveform in that configuration. For the post-correction focused trial, the emulator's ordinary swipe keyguard was temporarily enabled without adding a credential. The original owner device remains the source of the reported freeze.

The first corrected focused run passed all five Android methods in 72.291 seconds. The lifecycle timing log recorded 18 frames in the 900 ms active-playback window, with zero frames in each settled screen-off, paused, background and stopped window. It recorded keyguard locked at one of the wake transitions. To make the lock scenario explicit on a swipe-enabled emulator, the final regression adds a one-second screen-off dwell and waits for the locked state before dismissal when the lock screen is enabled.

Both clean offline and online build sequences succeeded, including Debug, Android test APK, JVM, Lint, R8, unsigned Release APK and AAB. All 293 JVM cases passed (290 retained and three added). Lint retained the prior 16 offline and 24 online warnings. The 21 resolved graph and artifact inventory files and the merged manifests were identical to the accepted pre-correction Stage 1I.2C results. ZIP tests and native-library and license/notice entry comparisons passed. Debug and Release APK sizes were unchanged, and the AAB grew by 159 bytes, to 7,489,974 bytes.

The full `connectedDebugAndroidTest` invocation completed successfully on API 37 in 14 minutes and 1 second, with 184 discovered cases, 170 regular passes, 14 expected opt-in skips, and zero failures or errors. The connected Debug APK SHA-256 matched the clean audited Debug APK. The complete Stage 1I.2C case inventory was preserved and one regular case was added. The four station-row gesture regressions and controlled progressive/HLS playback cases passed. The test-only stricter lock scenario was subsequently compiled with `assembleDebugAndroidTest` against the same production APK. See [lifecycle build validation](lifecycle-build-validation.txt) and [lifecycle Android case results](lifecycle-android-results.tsv).

### Reproduction and corrected behavior

The stricter comparison used the same instrumentation APK and swipe-enabled API 37 emulator for both the accepted pre-correction production APK and the corrected production APK. The first comparison failed on the previous APK (20.260 seconds, 12-second timeout) and passed on the corrected APK (26.951 seconds). The additional diagnostic assertion and foreground log then isolated the failing condition in a second comparison. On the old APK, the keyguard was locked at 22:17:10.590 and the Activity was unlocked, resumed and focused at 22:17:11.410 while the engine still played the selected station. The pixel comparison then failed with `Visible playback waveform did not resume drawing` after 12 seconds (total test time 20.494 seconds). On the corrected APK the same case passed in 27.801 seconds, with all five wake transitions reporting a locked keyguard followed by an unlocked, resumed and focused Activity. Four cycles retained active audio (three Mini Player and one Now Playing) and one occurred while paused in Now Playing. Resume, Home, recreation, Stop and subsequent station playback all passed within the same case. The new test verifies one active playback owner and the expected three stream requests across the first play, resume and subsequent new selection.

The reproduction establishes the old stale screen-availability path and confirms recovery on the corrected APK under the controlled Android scenario. The dedicated test APK, diagnostics and production build are distinct from the original visual audit captures. The emulator's previous disabled-lockscreen setting was restored after the comparison. A physical-device retest with the owner's actual lock configuration remains pending.
