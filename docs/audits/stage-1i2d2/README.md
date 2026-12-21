# Stage 1I.2D.2 audit — shared retro terminal themes

## Accepted baseline and visual design

The clean working tree at `8381365` on `feature/architecture-foundation`
contains the owner-accepted Odyssey implementation, with 296 passing JVM
cases, 179 confirmed passing regular Android cases, 16 opt-ins, ten theme
choices and eleven effective palettes. The owner accepted Odyssey after
physical-device use. The unchanged
[11-Theme-Phosphor.png](../../design/references/11-Theme-Phosphor.png),
SHA-256 `765a058286263edeffb07279b11aa545ce033d8b1a434428bf62339e72ffc2d7`,
defines the shared visual identity. Amber uses the same design with its own
semantic amber ink.

## Palettes and contrast

| Semantic color | Phosphor | Amber |
|---|---|---|
| Background | `#070E09` | `#100C05` |
| Elevated/search/Mini Player | `#101C12` | `#21180A` |
| Navigation | `#0B160D` | `#191205` |
| Text / wordmark | `#9CF4AC` | `#FFD17F` |
| Secondary / Mini metadata | `#80BF8A` | `#C49E5F` |
| Technical outline/divider | `#568F60` | `#A77B3C` |
| Hover | `#1B3320` | `#36250D` |
| Active station | `#193B22` | `#39270F` |
| Active station metadata | `#A7DDB0` | `#E5BE80` |
| Accent/action/header signal/selected surface | `#67EC85` | `#FFBF55` |
| Selected control and navigation ink | `#070E09` | `#100C05` |
| Play button role | `#397A47` | `#91621F` |
| Disabled glyph | `#63956B` | `#B0915F` |
| Pressed / disabled-on-accent ink | `#9CF4AC` | `#FFD17F` |
| Selected text background | `#31543A` | `#4B3519` |
| Error text | `#C7F9B8` | `#FFE5B5` |

The starting background and elevated values are retained. The normal ink,
secondary labels and outlines use brighter phosphor tones for readable
mobile contrast. Selected tabs, settings options and navigation cells use
reverse-video surfaces with dark semantic ink. Active station rows use a
dark tinted surface and the actual playback and Favorite state.

Calculated relative-luminance contrast ratios for the final role values
are listed below. The JVM suite exercises the same semantic constraints.

| Foreground / background pair | Phosphor | Amber |
|---|---:|---:|
| Primary / background | 14.83 | 13.63 |
| Secondary / elevated | 8.14 | 7.00 |
| Active name / active station | 9.44 | 9.98 |
| Active metadata / active station | 8.05 | 8.16 |
| Reverse-video ink / selected | 12.93 | 11.92 |
| Inactive navigation / navigation | 8.58 | 7.44 |
| Technical outline / elevated | 4.59 | 4.62 |
| Primary transport glyph / background | 12.93 | 11.92 |
| Disabled glyph / active station | 3.57 | 4.80 |
| Selected text / selection background | 6.48 | 8.05 |
| Error / background | 16.43 | 15.91 |
| Play glyph / semantic play button | 3.44 | 3.23 |
| Monochrome initials or genre label / elevated | 13.33 | 12.24 |

## Shared architecture and local resources

Both fixed dark specifications reference the same immutable terminal
visuals, including its type roles, rectangular Material shapes, native icon
paths, 1 dp technical frames, 76 dp rectangular primary transport target,
48 dp independent small-control hit areas, unframed square list rows with
thin dividers, monochrome genre tiles and artwork placeholders. The
optional Mini Player header rule separates its title from the independent
transport controls. Existing layout, navigation and detail scrolling
preserve the established Compact Professional UI.

VT323 Regular v2.000 is bundled once, with the original OFL, author and
contributor files. Its 568-codepoint cmap includes all 18 Polish accented
characters. Android supplies glyph fallback for unsupported scripts.
The 40 sp uppercase wordmark, 20 sp station typography and 16 sp technical
labels are tuned to the font's pixel-like forms. The remaining type roles
use the same font and native system scaling. The original accessible text
preserves the station name or label.

The final application and detail headers use one static stripe path per
size (at most 512 stripes), behind text. Full-area screen and Mini Player
stripes were removed following the controlled rendering-cost experiment
below. The receiver is original local linework on
a 300 × 240 coordinate grid, drawn using two prepared paths and palette
ink. It needs no bitmap storage or decode. The two stepped activity
drawings share the existing waveform phase and animation lifecycle.
The [asset inventory](../../design/assets/terminal/README.md) records the
pinned source and exact font and notice hashes.

## Native visual evidence and reference comparison

The controlled catalog and original station artwork fixture provide consistent
native comparison data on the API 37 emulator at 1080 × 2400 pixels, 420 dpi.
Both final native-evidence cases rendered a controlled MP3 stream and
captured 19 surfaces, following the localized scanline correction. Each
theme uses the same component, font and drawing source. Phosphor's final
capture was repeated after the first invocation timed out while opening
the second saved station.

| Surface | Phosphor | Amber |
|---|---|---|
| Popular stations | [01](screenshots/phosphor/01-popular.png) | [01](screenshots/amber/01-popular.png) |
| Countries | [02](screenshots/phosphor/02-countries.png) | [02](screenshots/amber/02-countries.png) |
| Country station results | [03](screenshots/phosphor/03-country-results.png) | [03](screenshots/amber/03-country-results.png) |
| Genres | [04](screenshots/phosphor/04-genres.png) | [04](screenshots/amber/04-genres.png) |
| Subgenres | [04b](screenshots/phosphor/04b-subgenres.png) | [04b](screenshots/amber/04b-subgenres.png) |
| All Tags | [04c](screenshots/phosphor/04c-all-tags.png) | [04c](screenshots/amber/04c-all-tags.png) |
| Tag station results | [04d](screenshots/phosphor/04d-tag-results.png) | [04d](screenshots/amber/04d-tag-results.png) |
| Search | [05](screenshots/phosphor/05-search.png) | [05](screenshots/amber/05-search.png) |
| Favorites | [06](screenshots/phosphor/06-favorites.png) | [06](screenshots/amber/06-favorites.png) |
| Mini Player / playing | [07](screenshots/phosphor/07-mini-playing.png) | [07](screenshots/amber/07-mini-playing.png) |
| Mini Player / paused | [08](screenshots/phosphor/08-mini-paused.png) | [08](screenshots/amber/08-mini-paused.png) |
| Now Playing / original fixture station logo | [09](screenshots/phosphor/09-now-playing-fixture.png) | [09](screenshots/amber/09-now-playing-fixture.png) |
| Now Playing / terminal receiver | [10](screenshots/phosphor/10-now-playing-fallback.png) | [10](screenshots/amber/10-now-playing-fallback.png) |
| Now Playing / artwork disabled | [10b](screenshots/phosphor/10b-artwork-disabled.png) | [10b](screenshots/amber/10b-artwork-disabled.png) |
| Settings | [11](screenshots/phosphor/11-settings.png) | [11](screenshots/amber/11-settings.png) |
| Theme chooser | [12](screenshots/phosphor/12-theme-chooser.png) | [12](screenshots/amber/12-theme-chooser.png) |
| Directory HTTP 503 | [13](screenshots/phosphor/13-error.png) | [13](screenshots/amber/13-error.png) |
| Font scale 1.4 | [14](screenshots/phosphor/14-large-font.png) | [14](screenshots/amber/14-large-font.png) |
| Landscape | [15](screenshots/phosphor/15-landscape.png) | [15](screenshots/amber/15-landscape.png) |

| Approved Phosphor feature | Native implementation |
|---|---|
| Pixel-style wordmark and terminal station titles | Local VT323 with original Unicode names, pixel-like headings and technical metadata |
| Near-black CRT surface | Dark green or amber panels with localized static horizontal scanlines in the headers |
| Thin rectangles and reverse-video category controls | Square search, selected category fills, terminal dividers and artwork frames |
| Rectangular independent transport and Favorites buttons | Native shared icon actions and separate 48 dp hit targets |
| Framed Mini Player with title divider and activity bars | Existing expandable player, local bar glyphs and actual playback state |
| Radio receiver terminal linework | Original shared vector drawing with the active phosphor ink |
| Oscilloscope waveform and rectangular primary transport | Stepped native trace and 76 dp rectangular control |
| Reverse-video monochrome navigation | Shared navigation destinations, rectangular cells and high-contrast selected ink |

Direct review of the final native portrait, error, large-font and landscape captures
confirms the common geometry, typography, hierarchy and icon style in both
palettes. The reference samples are illustrative. The native design retains
the approved application layout, Android system insets, recorded station
names and actual codec/decoder/ICY metadata. The authentic VT323 has more
condensed glyph proportions than the illustrated display font. The existing
category controls retain small gaps, the full player keeps its accessible
back header and anchored transport, and its details scroll in limited
viewports. The local receiver is newly authored linework. Genuine station
logos remain full-color assets.

For the identical original expanded fixture logo, the central 620 × 620 pixel
crop in the two native screenshots has 12 differing pixels out of 384,400
with a maximum channel difference of one level on an 8-bit channel. The
image uses the shared `Image` and Fit scaling without a color filter. See
[artwork-comparison.txt](artwork-comparison.txt) for the pixel measurements.

### Focused device executions

All 15 focused invocations on the full-area CRT version passed. After
the scanline simplification, 14 of 15 focused invocations passed on the
first attempt. The one failed case was the Phosphor native-evidence opt-in,
which timed out in the UI driver while clicking the second Favorite
(`ThemeAndroidTest.kt:730`). After session resumption and reinstalling
the identical final APKs, the unchanged native-evidence case passed.
All 15 final focused invocations are therefore confirmed passing.

| Final case | Phosphor | Amber |
|---|---:|---:|
| Native evidence and both artwork paths | 29.867 s (retry) | 27.652 s |
| Real keyguard lock/unlock and both waveforms | 26.668 s | 25.431 s |
| Progressive/HLS audio, theme changes and station flings | 19.588 s | 20.548 s |
| Pagination, selection and Stop retirement | 12.687 s | 12.785 s |
| International labels and independent large-font controls | 4.202 s | 4.011 s |
| Persistent theme and Favorites seed | 4.590 s | 3.743 s |
| Persistent theme and Favorites restore in new process | 3.533 s | 3.053 s |

The final shared settings stress case passed in 33.675 s with 36 selections, one
settings owner, one active writer and at most one queued write. Before and
after selection it retained one playback engine, one active stream, one
connection, one storage handle, one catalog request and two artwork
requests. Rendered output increased from 403 to 1,155. PSS changed from
165,865 to 165,442 KiB, descriptors from 204 to 205 and threads from 51 to
53. The test checks the Favorites identity and bytes, stream revision,
owner identity, artwork admission and continued playback. Distinct-process
restoration retained Phosphor with one saved favorite (PIDs 10801 and 10868)
and Amber with one saved favorite (PIDs 10938 and 11007).

Both keyguard tests observed four real locked/woken cycles during continuing
audio and one while paused. The shared regression checks the Mini and full
player, paused motion, resume, Home, Activity recreation, Stop and a new
station selection. Both progressive and HLS fixture streams rendered output
while changing every registered theme. The original source ownership and
expected network requests were verified. The focused case executions and
resource samples are retained in [theme-device-evidence.txt](theme-device-evidence.txt).

## Build, package and licensing validation

The initial clean offline build completed in 3m 11s and the independent clean
online build in 2m 38s. After the test-only StationScroll correction, the
second independent clean offline and online builds passed in 2m 22s and
2m 26s. The final clean offline and online pair after reducing the
scanline coverage passed in 1m 54s and 2m 53s. Each completed pair ran `assembleDebug`,
`assembleDebugAndroidTest`, `testDebugUnitTest`, `lintDebug`,
`assembleRelease` and `bundleRelease` with exit 0. Both JVM XML inventories
contain 297 passes, zero failures, errors or skips. All 296 accepted
baseline JVM case identities are present. The additional case asserts the
shared terminal geometry, typography, artwork, waveform roles and
reverse-video contrast.

Offline Lint reports the same 16 historical warnings (3 CheckResult, 1
RedundantLabel, 2 GradleDependency, 1 InsecureBaseConfiguration, 7
UnusedResources, 2 UseKtx). Online Lint retains the same 24 warning
inventory as the accepted Odyssey online build, including the version
availability warnings. Both reports have zero errors.

All 21 resolved dependency graph files and both merged manifest files are
byte-identical to the accepted Odyssey baseline. No dependency, permission,
native library, build plugin or toolchain change was introduced. The
dependency audit exited 0, and R8 produced a 44,343,382-byte mapping
containing TerminalTheme.

| Output | Accepted Odyssey (bytes) | Terminal themes (bytes) | Delta |
|---|---:|---:|---:|
| Debug APK | 17,356,393 | 17,403,778 | +47,385 |
| Release unsigned APK | 4,633,371 | 4,696,980 | +63,609 |
| Release AAB | 7,754,800 | 7,809,874 | +55,074 |

All three production package hashes matched across the first two
offline and online build pairs. The initial focused and visual test APK had
SHA-256 `aef7cea5521775fe7f148bc5845055812ac7fcb5324b6ce28b0e21a66dc20ec4`.
Both corrected-probe Android test APKs shared SHA-256
`1795f95795d2b9a6a4cde66308688d3356aba61ec7d711ef1f84ed66fa7335e9`.
That intermediate correction changed the performance probe only. Following
the production scanline reduction, the final online and offline artifacts
again match their respective hashes, including the final Android test APK
SHA-256 `d49ea213c81ab5cee6a6b4e29b547c41b0ebb87704d38a5caaf6966ad4c8cfae`.
ZIP integrity passed. Every original packaged native library, license and
notice retains its previous CRC and size. The only added license entries
are the original VT323 OFL, AUTHOR and CONTRIBUTORS. The source font and
all notice hashes match their exact packaged bytes in Debug, minified
Release and the AAB, with one VT323 binary per package. The Android test
HLS fixtures remain absent from production archives.

The detailed [build validation](build-validation.txt) records both
independent build results, case identities, package hashes, manifest and
dependency comparisons, exact resource entry locations and notice hashes.
The application remains GPL-3.0-only and the original font retains OFL 1.1.

## Legacy theme compatibility

The accepted Odyssey production and test APKs were reinstalled and the
existing deterministic visual stress case passed 30 selections in 58.064 s.
All 42 freshly captured historical surfaces matched the application-content
pixels in the [accepted Odyssey legacy evidence](../stage-1i2d3/legacy-themes/).
The [historical comparison](baseline-historical-comparison.txt) records
zero content differences for those surfaces. The four additional accepted
Odyssey surfaces are retained in
[legacy-baseline/odyssey](legacy-baseline/odyssey/).

The full-area terminal APK passed the same stress case in 67.535 s.
After the localized scanline correction, the final APK repeated it in
62.787 s and completed 36 selections across all twelve choices. All 46
final comparison pairs have
zero differing pixels in the application-content crop, including all ten
previous choices, both System appearances and historical Obsidian landscape
and enlarged-font states. The [comparison inventory](visual-comparison.tsv)
includes dimensions, full-image difference counts, content differences and
SHA-256 values for both sides. The final legacy captures are in
[legacy-themes](legacy-themes/). The comparison excludes the top and bottom
80 native pixels to account for changing system bars and time.

Throughout the final 36 selections, Activity recreation and orientation/font
changes, the original single engine, stream connection, storage handle,
two catalog requests and two artwork requests remained stable. Rendered
output increased from 377 to 2,302. PSS ranged between 162,131 and
185,527 KiB and ended at 180,033 KiB. File descriptors ranged between
189 and 208, with 204 at entry and 189 at exit. Threads ranged between
50 and 56 and ended at 55. The stress case asserts unchanged Favorites
bytes, playback revision, catalog/artwork requests, notification
continuity, no application-attributed main-looper disk I/O, and cleanup
after Stop.

## Performance and full connected regression

The initial expanded StationScroll probe completed all 24 active-playback
gestures for each of the three themes and six paused gestures per theme.
All three runs then failed a newly introduced paused-counter check. The
recorded first paused scenario in each theme had zero current rendered
output, one original playback request and zero active source calls. The
probe had captured the active decoder counter before its asynchronous
retirement and compared that generation-local counter after retirement.
The test harness was corrected to await decoder/source release, then check
zero active output, unchanged cumulative retired output, unchanged position
advance count and zero new source requests during paused gestures.
This is a test-only correction; the production source is unchanged.

The active preliminary samples showed a P95 increase of approximately
16 ms compared with Dark, with lower process CPU. The completed active
part of that run is recorded here to justify an additional directly
controlled Phosphor diagnostic with the two scanline textures disabled
in the test-only specification.

| Initial playing samples | Dark | Phosphor | Amber |
|---|---:|---:|---:|
| Completed gestures | 24 | 24 | 24 |
| Frames | 1,076 | 1,007 | 1,015 |
| Janky % | 43.77 | 47.37 | 46.40 |
| P50 / P95 / P99 (ms) | 50.411 / 68.361 / 84.567 | 39.604 / 84.213 / 100.742 | 36.101 / 84.324 / 100.497 |
| Process CPU (ms) | 38,157 | 34,676 | 34,950 |

The [initial frame samples](initial-frame-runs.tsv) and
[initial resource samples](initial-resources.tsv) preserve the 90 gestures
and 15 resource observations separately from the final measurement.
The clean build pair passed for the corrected Android test probe,
with byte-identical production artifacts and byte-identical online/offline
test artifacts. The equivalent active/paused measurements then passed
all 192 gestures across Dark, Phosphor, Amber and the additional
test-only Phosphor without full-area scanlines. No FrameMetrics samples
were dropped and the paused output and call assertions passed in all
four variants.

| Variant | Playback | Jank % | P50 ms | P95 ms | P99 ms | CPU ms |
|---|---|---:|---:|---:|---:|---:|
| Dark | Playing | 45.96 | 50.376 | 68.599 | 84.617 | 38,453 |
| Dark | Paused | 31.54 | 48.128 | 67.694 | 68.779 | 27,759 |
| Phosphor with full-area stripes | Playing | 47.17 | 43.678 | 84.044 | 96.580 | 33,642 |
| Phosphor with full-area stripes | Paused | 48.00 | 51.604 | 75.383 | 85.021 | 23,990 |
| Amber with full-area stripes | Playing | 46.76 | 50.441 | 83.957 | 95.597 | 34,586 |
| Amber with full-area stripes | Paused | 48.41 | 51.254 | 69.443 | 84.755 | 21,808 |
| Phosphor diagnostic, stripes removed | Playing | 34.53 | 45.824 | 67.610 | 72.386 | 34,821 |
| Phosphor diagnostic, stripes removed | Paused | 28.43 | 45.019 | 67.392 | 68.285 | 23,337 |

With the same typography, geometry, interactions and playback fixture,
the test-only removal of the screen and Mini Player stripe textures
reduced active jank by 12.64 percentage points and P95 by 16.434 ms, and
paused jank by 19.57 points and P95 by 7.991 ms. The two terminal palettes'
full-area results showed similar tradeoffs. This observation warrants
reducing the effect within the production design. The final implementation
retains the static CRT treatment on the small application and detail
headers. The scrolling background, station rows and animated Mini Player
use plain phosphor surfaces. This preserves distinctive terminal typography,
rectangular geometry, monochrome palette, radio linework and waveform.
The temporary test-only texture override was removed after the diagnostic.

The [full-area experiment](scanline-experiment/pooled-performance.tsv),
[individual frame runs](scanline-experiment/frame-runs.tsv),
[grouped frame results](scanline-experiment/frame-summary.tsv) and
[resource samples](scanline-experiment/resources.tsv) preserve all 192
measurements, including the diagnostic. The [before captures](scanline-experiment/before/)
show both original full-area scanline treatments for direct owner comparison.
The experiment was performed sequentially on the controlled emulator and
does not establish an equivalent physical-device result.

### Final equivalent-frame comparison with localized scanlines

The final production and test APKs completed all three StationScroll probes
on the same API 37 emulator at 60 Hz. Each used the same 200-station list,
controlled stream, Mini Player, both station interaction modes and both
artwork preferences. Each combination had three vertical and three turning
gestures during playing and again during settled Pause. All 144 gestures
advanced the list, no frame-metrics samples were dropped and no unwanted
station playback actions occurred. The localized header treatment belongs
to the native header; the scrolling/active Mini Player fixture uses the
final plain screen and Mini Player surfaces.

| Theme | Playback | Frames / janky | Jank % | P50 ms | P95 ms | P99 ms | CPU ms | Wall ms |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| Dark | Playing | 1,046 / 513 | 49.04 | 50.210 | 83.144 | 117.070 | 37,802 | 37,426 |
| Phosphor | Playing | 1,135 / 389 | 34.27 | 48.946 | 67.952 | 84.479 | 33,637 | 36,676 |
| Amber | Playing | 1,152 / 387 | 33.59 | 49.978 | 67.850 | 84.588 | 34,985 | 36,677 |
| Dark | Paused | 940 / 350 | 37.23 | 50.490 | 76.908 | 100.723 | 25,437 | 36,461 |
| Phosphor | Paused | 931 / 272 | 29.22 | 43.180 | 67.640 | 68.329 | 23,858 | 36,244 |
| Amber | Paused | 858 / 249 | 29.02 | 39.923 | 67.630 | 68.327 | 21,888 | 36,062 |

| Theme | Playback | PSS range (KiB) | Native heap range (bytes) | Java heap range (bytes) |
|---|---|---:|---:|---:|
| Dark | Playing | 164,342–181,356 | 21,129,664–25,931,040 | 22,294,864–32,715,088 |
| Phosphor | Playing | 165,432–184,633 | 21,814,880–27,351,008 | 22,376,752–34,263,408 |
| Amber | Playing | 166,801–186,638 | 22,071,920–27,631,072 | 23,363,888–36,442,496 |
| Dark | Paused | 171,684–189,816 | 22,845,680–28,870,736 | 23,855,440–38,466,192 |
| Phosphor | Paused | 173,389–184,513 | 23,732,368–27,931,584 | 23,490,960–33,034,976 |
| Amber | Paused | 171,034–188,933 | 22,636,096–28,818,112 | 23,503,232–37,642,912 |

The [pooled results](pooled-performance.tsv),
[frame runs](frame-runs.tsv), [48 scenario groups](frame-summary.tsv)
and [24 resource samples](resources.tsv) include individual durations,
gesture/interaction/artwork combinations, UI work and heap observations.
Each playing scenario retained one stream request, one engine and one
active source call, with rendered output advancing. Each settled Pause
scenario retained the same single playback owner, one original request
and zero active source calls, with zero current rendered output and
unchanged cumulative retired output and advance count. With artwork
disabled there were zero artwork requests. With artwork enabled the
peak queue admission was four, and all scenario-end active counts
were zero.

This final run confirms the benefit of localizing the stripe treatment.
Both terminal themes have lower pooled jank, P95, P99 and process CPU
than the freshly measured Dark in both playback states. PSS ranges are
comparable. The test-specific Phosphor no-stripe result had predicted
similar frame pacing. Because the diagnostic and final runs observe
separate executions, the causal comparison of rendering cost remains
the controlled full-area versus no-stripe experiment within the same
sequential measurement series above.

The largest residual scenario-level P95 increase versus the final Dark
is the paused Play-button-only, artwork-enabled turning gesture
(Dark 53.153 ms, Phosphor 67.390 ms, Amber 67.461 ms).
In that same scenario the terminal jank percentages are lower (30.00%,
24.11%, 23.68%), P99 is nearly identical (67.688, 67.696, 68.065 ms),
and aggregate main UI time is lower. The earlier experimental Dark
sample for the same scenario measured P95 67.443 ms, showing
substantial between-run baseline variation. Its three-gesture
sample and the corresponding three terminal samples are preserved in
the raw files. The largest positive jank difference is 5.05 percentage
points for Phosphor's paused whole-row artwork-enabled turning gesture,
with P95 only 0.088 ms higher. Amber's largest is 3.36 points in the
same scenario, with lower P95. The overall diagnostic and final results
support the localized scanline treatment. Physical-device frame pacing
and final visual coverage remain for owner review.

### Full connected Android regression

The full final `connectedDebugAndroidTest` invocation passed in 27m 53s
with Gradle exit 0. Its XML contains 205 cases, 187 regular passes,
18 expected opt-in skips, zero failures and zero errors. All 179
accepted regular Android identities remain present, with eight new regular
terminal cases and two new native-evidence opt-ins.

Two historical UI-driver waits required an emulator-only recovery.
`DiscoverPopularAndroidTest.navigationCancelsPendingHttpsCallAndReturnStartsOneNewRequest`
waited almost six minutes on a visible animated loading indicator and
completed within a fraction of a second of setting the emulator's animator
duration scale to zero. The original unset value was restored immediately.
Later, `DiscoverSearchAndroidTest.rendersSearchWithKeyboardAndSharedArtworkThenRestoresPopularOnClear`
showed the same animated search-indicator wait and completed immediately
after the same brief intervention. Both cases passed their original
assertions. The exact timestamps, restored values and subsequent
normal-setting repetitions are recorded separately. No production or
test source changed during the connected invocation.

The original setting was `null` (platform default). Four cases overlapped
the two interventions, including the immediately following cases, and all
four were repeated individually at the restored setting:

| Android case | Time | Result |
|---|---:|---|
| `DiscoverPopularAndroidTest.navigationCancelsPendingHttpsCallAndReturnStartsOneNewRequest` | 4.556 s | Pass |
| `DiscoverSearchAndroidTest.separatesEmptyFromFailureAndRetryRecoversTheCurrentQuery` | 3.861 s | Pass |
| `DiscoverSearchAndroidTest.rendersSearchWithKeyboardAndSharedArtworkThenRestoresPopularOnClear` | 7.224 s | Pass |
| `MiniPlayerAndroidTest.odysseyRetainsInternationalLabelsAndFullTouchTargetsAtLargeFontScale` | 4.977 s | Pass |

Gradle had removed the test instrumentation after the full invocation.
An initial follow-up attempt therefore executed no cases. Both APKs were
reinstalled after hash verification and the four normal-setting repetitions
completed without further intervention. See the [recovery timeline](connected-infrastructure-recovery.txt),
[complete case inventory and attempts](android-results.tsv), and
[run summary](android-run-summary.txt). The full invocation and the four
separate repetitions are distinct test results.

The 18 expected opt-ins are excluded by the regular instrumentation entry
point. Both new native-evidence cases, the visual and selection stress runs,
process-restoration cases, and the final three scrolling probes were run
separately as documented above. The full XML SHA-256 is
`be14f1b1c70b322a3709f4f29cb120ba4c99a3a9bf1fd915e00413a3920c8e75`.
The verified final Android test APK SHA-256 is
`d49ea213c81ab5cee6a6b4e29b547c41b0ebb87704d38a5caaf6966ad4c8cfae`.

## Technical verdict and remaining acceptance

The two themes pass the technical acceptance checks, including dependency,
manifest, asset-license, package and regression validation. The twelve
production choices and thirteen effective palettes retain all previously
accepted designs. The terminal-specific header texture and original
receiver are native Compose drawing roles. The emulator measurements show
lower aggregate frame time and jank for both final terminal themes than
Dark in the controlled scrolling fixture, with scenario-level variation
documented above. Physical-device frame pacing and owner visual acceptance
are pending. The [stage acceptance checklist and rollback procedure](../../stages/STAGE-1I.2D.2.md)
describe the remaining owner review. No subsequent stage was started.
