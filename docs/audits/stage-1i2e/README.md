# Stage 1I.2E audit — adaptive dual-pane layout

## Baseline and controlled environment

The repository was clean at `678a6a9` on `feature/architecture-foundation`. The accepted Stage 1I.2D.5 audit has 297 passing JVM cases, 189 regular Android passes and 20 opt-ins. The [accepted artifact inspection](../stage-1i2d5/build-validation.txt) and [Android result inventory](../stage-1i2d5/android-results.tsv) are the comparison baseline. The available SDK has one installed system image (API 37, Medium Phone AVD). Controlled density and resolution changes are intended to exercise phone and tablet viewports without claiming additional Android versions or physical devices.

## Focused regression and native proof

The focused and opt-in native scenarios use the production application UI, original controlled fixture artwork and actual MP3 decoder output. The landscape Dark scenario records the right pane while using the catalog, search, country, genre, Favorites and Settings destinations.

- [Empty player pane](screenshots/phone-landscape/dark/01-empty.png)
- [Discover during rendering](screenshots/phone-landscape/dark/02-playing.png)
- [Search](screenshots/phone-landscape/dark/03-search.png)
- [Country results](screenshots/phone-landscape/dark/04-country.png)
- [Genres](screenshots/phone-landscape/dark/05-genres.png)
- [Favorites](screenshots/phone-landscape/dark/06-favorites.png)
- [Settings](screenshots/phone-landscape/dark/07-settings.png)
- [Paused](screenshots/phone-landscape/dark/08-paused.png)
- [Keyboard-visible Search](screenshots/phone-landscape/dark/03b-keyboard.png)
- [Connecting](screenshots/phone-landscape/dark/09-connecting-buffering.png)
- [Buffering](screenshots/phone-landscape/dark/09b-buffering.png)
- [Rejected stream address](screenshots/phone-landscape/dark/10-playback-error.png)

The focused real progressive-player test passed after adapting its accessibility scrolling to the shorter catalog viewport. It checks full-screen intent and catalog restoration, single owner and connection across rotation/recreation, continuous rendered output, two screen-off/unlock cycles, reduced-motion behavior, favorite removal without interrupting playback, switching, pause/resume and Stop with the left destination retained. The focused progressive and HLS rotation test passed after adapting the number of short landscape flings. Its progressive connection count remains one and the same engine and selection revision persist for both protocols. Decoder output advances from 89 to 1,205 buffers for progressive and from 48 to 641 for HLS during the controlled rotation sequence. The focused search pagination test passed with 55 loaded stations from offsets 0 and 50 and retained query and viewport after rotation and recreation. See [attempts](focused-attempts.tsv).

## Portrait comparison

Four paired Dark captures use the accepted Stage 1I.2D.5 native screenshot fixture and the same 1080 × 2400 emulator viewport at 420 dpi, with animation disabled for deterministic capture. The crop excludes 80 pixels from both system-bar edges, matching the prior stage's methodology. The first run after the cutout overlay test showed an extra 63-pixel system inset at the top; an earlier normal portrait capture independently matched the accepted Discover pixels. The emulator overlay was restored and the emulator rebooted to refresh SystemUI insets before the final comparison.

All four final pairs have **zero differing application-content pixels** out of 2,419,200 pixels per capture. See [pixel comparison and hashes](portrait-comparison.tsv), [before](screenshots/portrait-comparison/before/) and [after](screenshots/portrait-comparison/after/). The full PNG hashes differ because system status timestamps remain native.

## Native viewports and all themes

The final screenshot inventory contains 24 passing viewport/palette scenarios and 92 native PNGs, plus the eight paired portrait comparison PNGs. The [viewport matrix](viewport-matrix.tsv) records Android configuration width and height in dp, actual PNG dimensions, font scale, verified layout mode and final attempt status. These configuration dimensions include system areas on the tested target/API; the layout policy additionally deducts the actual safe insets and divider. The [native inventory](native-image-inventory.tsv) provides hashes of every viewport capture. The [attempt log](native-attempts.txt) retains the separate failed and successful attempts.

| Controlled configuration | Window configuration dp | Verified mode | Native playback evidence |
|---|---:|---|---|
| Phone portrait, 1080 × 2400 at 420 dpi | 411 × 914 | Compact | [Mini Player](screenshots/phone-portrait/dark/02-playing.png) |
| Short landscape phone, 1800 × 900 at 420 dpi | 686 × 343 | Compact | [Catalog and Mini Player](screenshots/short-phone-landscape/dark/02-playing.png), [full player](screenshots/short-phone-landscape/dark/03-full-player.png) |
| Standard landscape phone | 914 × 411 | Dual | [Dark](screenshots/phone-landscape/dark/02-playing.png) |
| Large landscape phone, 2640 × 1200 at 420 dpi | 1006 × 457 | Dual | [Dark](screenshots/large-phone-landscape/dark/02-playing.png) |
| Small tablet portrait, 960 × 1440 at 240 dpi | 640 × 960 | Compact | [Full player](screenshots/small-tablet-portrait/dark/03-full-player.png) |
| Small tablet landscape | 960 × 640 | Dual | [Dark](screenshots/small-tablet-landscape/dark/02-playing.png) |
| Large tablet portrait, 1280 × 1920 at 240 dpi | 853 × 1280 | Dual | [Dark](screenshots/large-tablet-portrait/dark/02-playing.png) |
| Large tablet landscape | 1280 × 853 | Dual | [Dark](screenshots/large-tablet-landscape/dark/02-playing.png) |
| Large font, 1.65, long Polish/Japanese station and ICY title | 1280 × 853 | Dual | [Dark](screenshots/large-font-landscape/dark/02-playing.png) |
| Resized portrait, 1000 × 1800 at 320 dpi | 500 × 900 | Compact | [Dark](screenshots/resized-portrait/dark/02-playing.png) |
| Three-button navigation | 1006 × 457 | Dual | [Dark with native system buttons](screenshots/three-button-landscape/dark/02-playing.png) |
| Emulated tall display cutout | 914 × 411 | Dual | [Dark with safe horizontal inset](screenshots/cutout-landscape/dark/02-playing.png) |

The short-window visual review showed that retaining the header during playback left only a fragment of the catalog. The short compact viewport now gives that space to the catalog/player when selected. The final opt-in verifies that an independently scrollable catalog transport target of at least 48 dp is reachable with the Mini Player still available. The final portrait comparison and all thirteen standard landscape palettes were rerun with the frozen final artifacts; the short and resized configurations were rerun too. The other tablet, large-font, three-button and cutout captures use the preceding production artifact, before the isolated short compact header change. Their verified modes do not enter that branch.

The detailed palette folders also contain the empty pane, search, country, genre, Favorites, Settings and paused examples. Native tests verify three separate reachable 48 dp player controls for every effective wide palette. Shared theme styling and the established focus/pressed semantics remain in use. The keyboard capture uses the actual system IME and shows the short-height compact search arrangement, then the dual pane returns when the IME is dismissed.

| Palette | Full landscape player |
|---|---|
| System light | [Screenshot](screenshots/phone-landscape/system-light/02-playing.png) |
| System dark | [Screenshot](screenshots/phone-landscape/system-dark/02-playing.png) |
| Dark | [Screenshot](screenshots/phone-landscape/dark/02-playing.png) |
| Classic | [Screenshot](screenshots/phone-landscape/classic/02-playing.png) |
| Cyberpunk | [Screenshot](screenshots/phone-landscape/cyberpunk/02-playing.png) |
| Nordic | [Screenshot](screenshots/phone-landscape/nordic/02-playing.png) |
| Graphite | [Screenshot](screenshots/phone-landscape/graphite/02-playing.png) |
| Ivory | [Screenshot](screenshots/phone-landscape/ivory/02-playing.png) |
| Obsidian | [Screenshot](screenshots/phone-landscape/obsidian/02-playing.png) |
| Last Signal | [Screenshot](screenshots/phone-landscape/last_signal/02-playing.png) |
| Odyssey | [Screenshot](screenshots/phone-landscape/odyssey/02-playing.png) |
| Phosphor | [Screenshot](screenshots/phone-landscape/phosphor/02-playing.png) |
| Amber | [Screenshot](screenshots/phone-landscape/amber/02-playing.png) |

The viewport matrix uses controlled system resolution and density overrides, orientation, font scaling and system overlay changes on the existing API 37 AVD. It provides varied actual viewport sizes. Physical tablets, foldables, an actual separate freeform/multi-window system and earlier Android SDK versions are pending device acceptance. The actual native three-button and cutout overlays were restored and an emulator reboot refreshed system insets before the final compact comparison.

## Build, packaging, security and licensing

Both final clean offline and online runs succeeded, including Debug assembly, Android test APK, JVM tests, Lint, Release APK/AAB and R8. All 297 previous JVM case identities are present, with six additional passing cases (303 total). The offline Lint report lists 16 existing warnings and zero errors. Online Lint reports 28 warnings including the update checks for AGP and dependencies, with zero errors. No upgrades or suppressions were introduced. The offline warning categories are CheckResult (3), RedundantLabel (1), GradleDependency (2), InsecureBaseConfiguration (1), UnusedResources (7) and UseKtx (2). The online run has 10 GradleDependency, one AndroidGradlePluginVersion and three NewerVersionAvailable warnings with the remaining categories unchanged.

| Package | Baseline bytes | Final bytes | Delta bytes |
|---|---:|---:|---:|
| Debug APK | 17,403,778 | 17,436,982 | +33,204 |
| Release unsigned APK | 4,696,980 | 4,713,796 | +16,816 |
| Release AAB | 7,810,111 | 7,827,461 | +17,350 |

The clean offline and online Debug APK, Android test APK, Release APK, Release AAB and R8 mapping are byte-identical across the two build modes. Debug SHA-256 is `9a9b91c14eeb0e16ff3bb1b58c4b9b2767f0a27e176abbf442fb5a6b001192c6`. The final test APK SHA-256 is `3c6cab82262c44ca71789595d6889e3aae9f051b47ddaedd562763def7a22ec2`; native evidence used the same production Debug APK with the preceding test APK `0c5355bffa5ee85893d68edce287754b0d0bc6c96b218133fac41230569400b4`, before the recreation-helper-only test correction. Both clean final builds reproduce the production artifact exactly. All 21 resolved graph and artifact inventory files match the accepted baseline byte for byte. Debug/Release merged manifests and package permissions are identical to the baseline. Packaged native and licensing ZIP entries and licensed fonts and original fallback art hashes were verified. The GPL-3.0-only project license and third-party notices, SDK and toolchain configuration files are byte-preserved. The earlier Lint FIR internal exception occurred while the short viewport policy was being edited during a build run; the frozen-source clean retry passed without altering Lint configuration.

Evidence: [build/graph/package audit](build-validation.txt), [package permissions](package-permissions.txt), [license and config hashes](license-and-config.txt).

## Connected regression

The initial invocation was externally interrupted after 74 finish events and produced no final XML or Gradle exit. The resumed full invocation completed successfully in 22m 11s, with 192 regular passes, 21 expected opt-ins skipped, all 189 accepted regular identities retained, and zero missing or regressed previously passing cases. Two temporary animator-scale changes released Android test runner waits on an active waveform recreation and an existing asynchronous loading test. Both changes were restored. The adaptive test explicitly verifies moving waveform, two real screen-off/unlock cycles and reduced motion. The recreation test harness now uses the existing lifecycle callback helper so it can observe recreation while animation remains eligible. The production artifact and all verification assertions are unchanged.

The corrected focused recreation test passed in 21.462 seconds without intervention. The subsequent final `connectedDebugAndroidTest` invocation used the frozen final Android test APK (`3c6cab82262c44ca71789595d6889e3aae9f051b47ddaedd562763def7a22ec2`) and completed with Gradle exit code 0 in 14m 4s without external intervention during the run. Its XML contains 213 cases: 192 passes and 21 expected opt-in skips, with all 189 accepted regular case identities and all 20 previous opt-ins retained. Animator duration scale was zero at the start following probe teardown. The waveform tests explicitly exercise enabled motion and reduced motion, and the final log records successful progressive/HLS audio rotation and two unlock cycles with the adaptive presentation. The emulator's pre-stage animator setting, keyguard, standard viewport, font scale, rotation, gesture navigation and cutout configuration were restored and verified after the tests. The controlled emulator was then shut down.

Evidence: [interrupted invocation](connected-interrupted.txt), [successful invocation with interventions](connected-run-with-intervention.txt), [corrected focused recreation](focused-recreation-helper.txt), [final regression summary](android-run-summary.txt), [case inventory](android-results.tsv), [lifecycle evidence](connected-lifecycle-evidence.txt), [keyguard and initial animation setting](connected-keyguard.txt), [emulator restoration](emulator-restoration.txt).

## Rendering and resource measurements

All eight portrait/dual palette measurements completed, covering Dark, Last Signal, Odyssey and Phosphor. The opt-in `StationScrollProbe` isolates the existing production lazy catalog, row controls, real shared image store, Mini Player/full Now Playing component and layout policy with the same 200-station fixture and real controlled MP3 playback in both modes. Each palette and mode has 32 gestures (vertical and turning paths, both row interaction modes, artwork disabled/enabled and playing/paused). It uses the API 37 Medium Phone AVD, 420 dpi, 60 Hz and Google SwiftShader. Portrait uses the natural 1080 × 2400 px viewport. The first dual series exposed an instrumentation orientation reset between runs; its uncertain labels were excluded. The repeated dual measurements record actual 2400 × 1080 px fullscreen geometry during each probe, with Last Signal repeated after its first incorrectly oriented attempt. The [environment](performance-environment.txt) and [attempt log](performance-attempts.txt) preserve these distinctions. All validated dual runs use the final test APK; the portrait probe code and production APK are identical to the earlier artifact used for that series.

The final sample includes 256/256 gestures that moved the list, 11,530 frame-duration samples, zero dropped frame-metric callbacks and 64 resource samples. The test check guards against unintended row play actions during gestures. Pooled frame times (milliseconds) and deadline jank percentages follow. Full P50/P95/P99, CPU, wall time, memory, PSS, thread/FD counts, row recompositions and individual scenario/path measurements are in [pooled performance](pooled-performance.tsv), [individual frame runs](frame-runs.tsv) and [resources](resources.tsv).

| Palette | State | Portrait P50/P95/P99 ms | Dual P50/P95/P99 ms | Portrait → dual jank % | Portrait → dual CPU % of one logical core | Portrait → dual peak PSS KiB |
|---|---|---|---|---|---|---|
| Dark | Playing | 51.18 / 85.91 / 119.21 | 50.96 / 68.95 / 117.32 | 56.33 → 22.36 | 109.5 → 117.0 | 182,749 → 179,834 |
| Dark | Paused | 42.52 / 67.61 / 68.43 | 34.46 / 63.09 / 73.14 | 32.18 → 34.22 | 69.2 → 51.4 | 190,989 → 173,941 |
| Last Signal | Playing | 50.79 / 84.98 / 104.31 | 67.38 / 84.82 / 99.96 | 63.69 → 43.58 | 102.1 → 121.7 | 187,142 → 184,221 |
| Last Signal | Paused | 51.46 / 84.08 / 85.45 | 50.88 / 83.88 / 85.17 | 50.52 → 55.46 | 67.1 → 56.0 | 189,793 → 177,192 |
| Odyssey | Playing | 50.55 / 77.89 / 101.57 | 50.86 / 67.87 / 78.47 | 53.94 → 19.24 | 101.5 → 117.5 | 186,908 → 180,974 |
| Odyssey | Paused | 50.74 / 68.84 / 84.25 | 34.61 / 52.76 / 67.76 | 39.77 → 35.66 | 63.5 → 50.6 | 187,914 → 185,134 |
| Phosphor | Playing | 47.85 / 70.14 / 86.97 | 50.35 / 67.51 / 84.05 | 46.90 → 15.40 | 101.2 → 121.8 | 187,675 → 181,701 |
| Phosphor | Paused | 44.43 / 67.72 / 68.22 | 34.55 / 62.15 / 68.17 | 27.37 → 34.66 | 71.7 → 49.1 | 183,830 → 174,986 |

Active dual-pane measurements use more process CPU (117–122% of one core versus 101–110% in portrait) alongside more recorded frames during the measured interval. The arithmetic process-CPU-to-recorded-frame ratio decreases from 37–44 ms to 30–40 ms, although this ratio includes playback and other process work as well as rendering. Playing row recompositions fall from 260–320 per palette series to 115–128, and summed main UI time decreases in all four active cases. Playing P95 and deadline jank improve for all four palettes, although Last Signal's median increases from 50.79 to 67.38 ms and paused deadline jank increases for Dark, Last Signal and Phosphor. Paused CPU falls while P95 remains equal or lower. These differing distributions and renderer costs need physical-device review; the isolated sequential software-rendered emulator runs provide no guarantee of a particular display rate.

All 64 resource samples contain one playback owner and one source request. Active calls are one during playback and zero in settled pause. Peak PSS remains within 191,000 KiB; the maximum thread and FD counts are 62 and 210 in portrait and 57 and 209 in the verified dual series. Settled artwork requests are zero when disabled and 15–19 in portrait versus 8–9 in dual when enabled, as fewer rows become visible. The queue peaks at four active items and has zero active items at every resource sample. The existing Thumbnail and Large variant cache keys remain distinct and can each fetch once when cold. There is one shared store, no second network client, and no duplicated same-variant cache owner. Native resource samples across viewport/palette cases are recorded separately in [native resource samples](native-resource-samples.txt). The repeated rotation/recreation audio tests confirm engine/selection retention and live output. The single eligible waveform presentation uses the existing draw-phase lifecycle and the actual unlock/reduced-motion check; animation job count was not separately instrumented.

## Owner physical-device acceptance checklist

- [ ] Compact portrait Discover, Mini Player, Favorites, Settings and full Now Playing are visually consistent with the accepted design.
- [ ] The landscape arrangement has one shared header and navigation, simultaneous independent catalog and full Now Playing panes, a stable empty player pane, readable status and reachable 48 dp transport controls.
- [ ] Wide and compact transitions preserve the origin, search and pagination, selected station, playback continuity and Favorites. Rotate repeatedly during a progressive and HLS stream.
- [ ] During active landscape playback, turn the screen off and unlock repeatedly. Pause, lock/unlock, return Home and resume, stop, and switch stations. Check static inactive waveform and restart when eligible.
- [ ] Inspect tablet portrait and landscape, multi-window resizing, cutouts, gesture and three-button navigation, keyboard-visible Search, large text and long international station names/ICY metadata. Inspect separating hinges on foldables before accepting their coverage.
- [ ] Check all twelve theme choices, including both effective System appearances and theme-specific art, typography and waveform styles.
- [ ] Confirm accessibility focus, labels, feedback, and independent favorite and playback actions.

Owner visual acceptance remains pending. See the [stage report](../../stages/STAGE-1I.2E.md) for thresholds, route rules, limitations and rollback.
