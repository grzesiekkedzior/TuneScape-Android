# Stage 1I.2B audit

## Root cause and correction

Station artwork, metadata and the row's click were composed in the weighted content area. The heart and explicit playback control were already siblings. Only the whole-row station content carried `cancelSwipedTap()`. It observed Initial-pass changes in a pointer coroutine and latched horizontal movement after one sample over slop. It consumed every later movement. The containing vertical LazyColumn therefore lost drag recognition for a gesture that began horizontally and turned up or down. Countries uses ordinary clickable rows. Its separate alphabet-rail handler is outside the scrolling row area.

A baseline turning gesture on 200 stations reproduced the loss of movement with artwork off and on. Each quick whole-row condition produced two gestures with no further visible-index or pixel offset movement. The same motion advanced both the button-only station list and Countries. Baseline straight vertical swipes moved both station-list modes. This isolates an input ownership defect. The frame timings characterize the emulator under these scenarios. [Compose pointer event propagation](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/understand-gestures#event-propagation)

The revised row uses Compose `clickable` for clicks, press state, ripple, keyboard and accessibility. An outer node on tappable content tracks displacement from the press and observes whether the list consumes movement. It never consumes movement. It suppresses only the final release of a swipe beyond slop that no scrolling ancestor has claimed. Cancellation and lazy-item reuse clear the tracked state. The list retains the release when it has claimed a drag, which preserves native velocity and fling handling. Existing selected-row suppression and independently clickable actions continue to apply.

Station identity keys, pagination caps and artwork request ownership already existed. The old pointer coroutine used a constant key. The failure reproduced on an already visible row and persisted with the store disabled. The mode-specific difference is event consumption, so the treatment leaves collection reuse, content types, layout, drawing and artwork demand alone. The node has no coroutine or explicit interaction source. The activity waveform lives in Now Playing and the list fixture contains no waveform. No markup, style, settings schema, cache or playback ownership changed.

## Method

The opt-in `StationScroll` instrumentation probe uses the production `CatalogStationList`, `StationListItem`, `stationLogo` and `CountryDirectory` on one API 37 emulator. Each code revision uses a Debug APK and the same measurement source. The directory uses 120 synthetic countries with the same initial, so it measures the country rows with the alphabet rail inactive. Station scenarios use 50, 200 or 600 held records, both interaction modes, both artwork options and both playback states. Enabled artwork decodes a local synthetic PNG using the existing request and cache path and begins each scenario in a fresh cache. Active playback renders controlled progressive MP3 through one ExoPlayer. Separate integration tests cover the actual session and HLS.

Each condition injects three straight and three turning swipes with the same screen coordinates and event spacing. One measurement includes the gesture and a 600 ms post-release interval. The list resets before each repetition. The turning gesture starts with 42 dp of horizontal travel, then continues vertically. Report displacement independently of the frames. A gesture that yields no frames and no movement represents failed scrolling.

Android Window FrameMetrics records frame times and the platform deadline for each frame. The probe collects first-draw exclusions, callback drops, input time, and the sum of animation, layout and draw phases. These phase durations are indicators of UI work. Row `SideEffect` counts committed fixture row composition calls, including rows first appearing during scrolling. They do not measure all Compose work across the app. Resource snapshots record process PSS, descriptors and threads, the artwork queue and request counts, and the controlled playback owner and connections. [FrameMetrics reference](https://developer.android.com/reference/android/view/FrameMetrics)

Both revisions share the headless emulator, display settings, configuration and instrumentation. Debug measurements on software graphics have significant rendering variance and cannot establish speed on a physical device or a 60 FPS guarantee. The reported medians and tails use observed frame durations and jank uses the deadline reported by the platform.

Install the corresponding Debug and Android test APKs on the same device, then use the existing instrumentation runner. Save the `TuneScapeStationScroll` log during the run. Run a single instrumentation command at a time because Android stops the target process when a new invocation starts.

```text
adb shell am instrument -w -e playbackLifecycleProbe StationScroll io.github.grzesiekkedzior.tunescape.test/io.github.grzesiekkedzior.tunescape.PlaybackTestRunner
```

## Test and measurement attempts

- The quick baseline and the full baseline FrameMetrics runs completed. The first proposed gesture-test driver hit an API 37 Espresso `InputManager.getInstance` reflection error in all four cases. The gesture tests use the platform's UiAutomation input and accessibility actions with the existing dependencies.
- The same four platform gesture tests on the baseline APK reproduced exactly one functional failure. The turning swipe left the list stationary. The other three cases passed.
- The first corrected run was interrupted after 12 frame samples when another instrumentation invocation started. ActivityManager recorded `stop … due to start instr` for the process. The corrected focused gesture run passed all four cases. Valid before-and-after frame comparisons use complete, sequential runs.
- The sequential corrected rerun completed all 150 samples and passed all four platform gesture cases. The separate production-session case passed both progressive and HLS playback while flinging the station list. It checked advancing decoder output, one engine, the retained selection revision and zero requests to unselected stations.

## Frame results

The complete runs recorded 150 measurements each at 60 Hz. The nominal display interval was 16.67 ms. The jank column uses the per-frame Android deadline, which can differ from one refresh interval. Frame percentiles below pool the measured frames across the indicated sizes, artwork and playback states. Counts include the sampled fling interval. No FrameMetrics callback reported a drop.

| Mode and gesture | Moving gestures before → after | Janky frames before → after | P50 / P95 / P99 before, ms | P50 / P95 / P99 after, ms |
|---|---:|---|---:|---:|
| Whole row, turning | 0/36 → 36/36 | No scrolling frames → 562/1497 (37.54%) | — | 49.47 / 68.31 / 83.80 |
| Whole row, straight | 36/36 → 36/36 | 566/1466 (38.61%) → 585/1483 (39.45%) | 42.69 / 68.12 / 84.60 | 49.28 / 68.40 / 84.19 |
| Play button only, turning | 36/36 → 36/36 | 436/1205 (36.18%) → 458/1198 (38.23%) | 44.14 / 67.80 / 69.03 | 43.46 / 68.02 / 81.90 |
| Play button only, straight | 36/36 → 36/36 | 419/1156 (36.25%) → 430/1163 (36.97%) | 45.09 / 67.56 / 68.27 | 45.81 / 67.93 / 68.78 |
| Countries, turning | 3/3 → 3/3 | 8/160 (5.00%) → 10/156 (6.41%) | 30.13 / 48.84 / 50.88 | 23.60 / 49.60 / 51.25 |
| Countries, straight | 3/3 → 3/3 | 9/155 (5.81%) → 13/157 (8.28%) | 20.46 / 50.71 / 99.35 | 17.98 / 50.95 / 99.07 |

Whole-row turning gestures advanced a median of four item indices after the change, up from zero. The corrected Play button only control advanced a median of 5.5. Whole-row straight gestures retained a median advance of four item indices. Straight whole-row P95 and P99 stayed close to baseline, while P50 increased by 6.59 ms and the fraction missing the reported deadline rose by 0.84 percentage points. The measurements demonstrate restored gesture ownership and movement. They leave the physical-device frame pacing outcome open. [Per-scenario summaries](frame-summary.tsv) · [Per-run timings](frame-runs.tsv)

For straight whole-row swipes, mean measured input-phase work was 477 → 488 µs per frame. Animation, layout and draw phases totalled 5805 → 5387 µs per frame. The corresponding whole-row fixture recorded 624 → 657 row commits across 36 gestures. Turning swipes recorded zero row commits before the correction because the list was stationary, and 676 after it. These samples include newly visible rows and provide no basis for a broader recomposition rewrite.

## Resource observations

| Playback and revision | Process PSS, KiB | Threads | Descriptors | Active playback connections |
|---|---:|---:|---:|---:|
| Idle, baseline | 157332–180032 | 37–41 | 163 | 0 |
| Idle, corrected | 158663–173543 | 37–42 | 163 | 0 |
| Playing, baseline | 173196–189477 | 56–58 | 206–211 | 1 |
| Playing, corrected | 175646–188396 | 57–60 | 206–210 | 1 |

The fixture retained one engine and one progressive connection during the playing group. The idle group opened zero stream connections. The controlled artwork queue reached at most four concurrent requests in both revisions and was idle at the recorded scenario boundaries. The production-session case also verified continuous HLS and progressive playback during repeated swipes. [Resource samples](resources.tsv)

## Builds and package comparison

The clean offline build passed Debug, Android test APK, all 290 JVM tests, Lint, unsigned Release APK and AAB. R8 completed, and the merged manifests and release permissions match Stage 1I.4A.3. Offline Lint reported zero errors and the same 16 warnings as the baseline.

The first clean online invocation produced all packages and passed Lint and R8. Its JVM task failed on the 3000 ms timeout in the existing `ArtworkRequestsTest.retirementDropsSharedAndPendingResultsButKeepsAnActivePermitUntilCleanup` while builds and Android instrumentation were running. The isolated online rerun of the full JVM suite passed all 290 cases, with zero failures, errors or skips. The artwork test and implementation are unchanged.

| Package | Stage 1I.4A.3 bytes | Stage 1I.2B bytes | Difference |
|---|---:|---:|---:|
| Debug APK | 17089128 | 17089128 | 0 |
| Unsigned Release APK | 4382181 | 4382181 | 0 |
| Release AAB | 7478957 | 7486186 | +7229 |

Archive inspection found the same native libraries, licenses, and notices. R8 renamed an existing coroutine service entry. The mapping retains the same service type and provider. All 21 exported dependency and artifact inventory files match Stage 1I.4A.3. The online and offline production packages are byte-identical. Online Lint reported zero errors and the same 24 warnings as the baseline. The Debug APKs used by the corrected frame measurement and clean build have the same archive entry contents. The combined regression source copy matched the workspace, and both of its APK hashes matched their clean offline counterparts. The application adds no dependency, permission or third-party asset. GPL-3.0-only remains in effect. [Build and package evidence](build-validation.txt)

## Functional regression

The connected Gradle run executed 180 cases. It recorded 165 regular passes, one regular failure and 14 expected opt-in skips. The existing `nowPlayingShowsControlledLiveMetadataAndReturnsToTheOriginAfterStop` timed out at the “Stream address rejected” accessibility text assertion. The same historical symptom was recorded in Stage 1I.4A.2. An isolated run of this case on the same APKs passed in 23.23 seconds. The combined Gradle result and the isolated outcome are both retained. All 161 baseline regular Android cases and all five new cases passed across these attempts. [Android case results](android-results.tsv)

Existing cases cover the Popular and Search lists, country results, genre and subgenre results, exact tag results, Favorites, pagination, settings writes and reopening, Activity recreation and rotation. The new cases exercise turning drags, repeated fast swipes from the row's artwork, text and controls, single-row cancellation and returning inside slop, native accessibility clicks, playback controls and Favorites isolation, and continued rendering on the same session through progressive and HLS scrolls.

See the [complete changed-file inventory](changed-files.txt).

## Owner verification on a physical device

- Compare both interaction modes using the same display refresh setting, station lists and gestures. Swipe diagonally from station artwork and text in each direction and keep the vertical part of the gesture going.
- Compare artwork on and off, idle and playing, and a long list while new pages arrive. Use a device system trace or frame timing to check responsiveness with the ordinary thermal and graphics configuration.
- Check ordinary taps, dragging from Play and Favorites, TalkBack actions, active-station taps, rotation, Activity recreation and preference restoration after relaunch.
- Verify continuous progressive and HLS playback while scrolling, and review the approved Compact Professional appearance.

## Rollback

Use the changed-file inventory and compare with `113e1b8`. Preserve any overlapping owner changes. Restore the station gesture modifier together with the stage-specific tests and audit references. The existing interaction preference, artwork, Favorites and playback behavior use the same persistent data across the rollback. Build and verify both modes and the earlier playback regression before replacing an installed artifact.
