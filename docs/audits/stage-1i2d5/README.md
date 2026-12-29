# Stage 1I.2D.5 audit — theme validation and rendering optimization

## Accepted baseline and method

The clean `feature/architecture-foundation` worktree at
`eca224089b12ce78e74fbc04afccd605ca64a7f9` is the owner-accepted complete
theme collection. The [baseline inventory](baseline-inventory.txt) checks
the actual previous result XML and assets. It contains 297 unique passing
JVM cases, 187 regular Android passes and 18 expected opt-ins. The fresh
baseline Debug APK has the accepted SHA-256
`50c6f1b09204b007dc464270b889a9e014a831f6fbb981aaed2b78e8b40600f2`.

The complete inventory is System light, System dark, Dark, Classic,
Cyberpunk, Nordic, Graphite, Ivory, Obsidian, Last Signal, Odyssey,
Phosphor and Amber. System retains one persisted identity with two
effective appearances. The gesture, waveform and secure playback
baselines are documented in the preceding stage audits.

The fresh Debug measurements use the existing Medium Phone AVD, Android
API 37, 1080 × 2400 pixels, 420 dpi, 60 Hz and Google SwiftShader. The
production station list contains 200 controlled rows in each measurement.
Playing and settled Pause, both interaction preferences, both artwork
preferences and vertical and direction-changing gestures use the same
instrumentation entry point and controlled MP3 source. The five detailed
palettes use three gestures per path and scenario. The other palettes use
two. First-draw frames are excluded from the steady-state frame percentiles.

## Rendering isolation

The shared theme registry caches immutable specifications. Last Signal
already retains prepared deterministic metal-grain paths in a bounded
size cache. Icons cache their parsed paths, the fallback receiver uses a
single lazy local bitmap, and both waveform styles consume the existing
draw-phase state. The outer and nested frame modifiers use the common
surface decoration and Compose border implementation. The repeated
chamfered controls and artwork used the generic border route while the
Odyssey technical frames already use a native inset stroke.

Inspection of the **resolved** Compose Foundation Android 1.10.4 AAR
confirmed that `BorderModifierNode.drawGenericBorder` is backed by a
per-node `BorderCache`, creates an `ImageBitmap` and a bitmap canvas, and
calls `prepareToDraw` on that image. The exact artifact hash and method
references from local bytecode inspection are in
[border-inspection.txt](border-inspection.txt). The existing native inset
route caches an outline and stroke and draws them directly. This supports
the measured cost association without changing Compose or its version.

Three test-only isolation variants remove the screen texture, remove the
two station-control textures, or use the existing native inset outline
for station playback, Favorite and artwork frames. The first equivalent
series produced these pooled values:

| Variant | Playing P95 ms | Paused P95 ms | Playing jank % | Paused jank % |
|---|---:|---:|---:|---:|
| Dark | 118.885 | 118.251 | 81.42 | 71.66 |
| Last Signal | 191.682 | 151.464 | 97.06 | 93.10 |
| Isolate screen grain | 167.756 | 159.464 | 94.32 | 88.27 |
| Isolate row control grain | 153.768 | 116.224 | 92.96 | 67.24 |
| Native row outlines | 101.953 | 101.732 | 82.68 | 73.93 |

Each of these opt-in probes completed with its own PASS result. One
original Last Signal playing sample contains 713 logged durations for
714 reported frames; the percentile uses the recorded durations and
the jank fraction uses the reported frame counts. The diagnostic run
order and warm-up variation must be considered when interpreting the
absolute values. Earlier historical stage observations are preserved in
their original audits. The further control/diagnostic repeat and final
production measurements are recorded below.

All thirteen effective production palettes and the three isolation variants
completed the first instrumentation series. The [probe results](baseline-probe-results.txt)
are read from the custom runner's explicit `playbackLifecycleProbe=PASS`
output. A subsequent repeat of the original Last Signal failed in the
measurement harness with `ConcurrentModificationException` while consuming
frame callbacks. Two native-outline repeats and the Dark repeat completed.
The probe now takes a synchronized snapshot of received frames after
listener removal. This also addresses the inconsistent raw duration count
in the initial sample. A new measurement series uses the corrected probe.
The failed attempt is retained separately from successful measurements.

## Corrected repeated isolation

The subsequent API 37 emulator session used the corrected frame snapshot
and identical 48-gesture configurations. It reproduced a smaller overall
Last Signal slowdown than the initial session. A further control-grain
isolation completed on the same baseline APK.

| Variant | Playing P95 ms | Paused P95 ms | Playing jank % | Paused jank % |
|---|---:|---:|---:|---:|
| Dark | 68.957 | 68.383 | 48.78 | 36.23 |
| Last Signal | 101.882 | 101.527 | 80.83 | 75.78 |
| Native row outlines | 101.707 | 101.536 | 82.49 | 72.53 |
| Isolate row control grain | 88.261 | 85.167 | 71.49 | 55.40 |

The native border reduces generic border allocations by construction,
but its isolated steady-state P95 gain was small in the corrected
series. The repeated control-grain observation shows a more consistent
reduction in both P95 and missed deadlines. The production candidate
retains the texture itself and caches its small static transparent
raster at the original pixel dimensions. This is measured in combination
with the native outlines. The initial paired comparison is retained
to show the software-rendered emulator's between-session variability.

## Native inventory baseline

All thirteen effective palettes completed the native inventory capture
on the unchanged accepted Debug APK. Each provides twenty screenshots
including navigation, Popular, search loading/error, independent player
controls, local and genuine artwork states, large-font and landscape
views. The [baseline screenshots](baseline/screenshots/) contain 260 PNGs.
The expanded-player probe samples two three-second windows during
Playing and two after settled Pause for each palette. It excludes first
draws and records raw frame durations, deadline misses, process CPU,
PSS, platform graphics accounting, threads and file descriptors.

Native capture attempts are preserved independently. One initial Last
Signal attempt stalled on `ActivityScenario.onActivity` while animation
was active. The probe now attaches and removes the frame listener through
`runOnMainSync`. Some subsequent attempts observed incompatible engine
and presentation selections during the screenshot sequence. The
diagnostic Nordic and Graphite screenshots are preserved in
[baseline diagnostics](baseline/diagnostics/). The inventory probe
waits for both the engine and the Activity's authoritative presentation
to confirm the intended active selection before expanding it. Both
baseline cases then completed their screenshot and state checks.
The default Dark option also required checking its already selected,
non-clickable state. Existing historical test assertions are retained.
The large image differences in the first final native series identified
the underlying fixture defect: the generic `Play` accessibility query
could select Studio Two from the six-row Popular list during the first
play action. Subsequent capture steps expected Studio One first and
Studio Two second. The earlier failure diagnostics showed the resulting
inconsistent selection. The inventory fixture now selects each station
through the existing row-specific control mechanism and checks the exact
station identifier in the engine and Activity presentation. The approved
active-to-active playback path remains covered. The temporary attempt
with an extra Pause was retained as a separate measurement attempt.
The [final fixture diagnostics](final/diagnostics/) retain representative
incorrect-first-station screenshots from the earlier executions. The
baseline and candidate/final performance runs are independent of this
screenshot driver and use their explicitly selected controlled station.
The new native inventory and three-cycle audio stress cases are opt-in.
The standard-palette large-font accessibility case and the all-palette
focus/pressed-state case belong to regular regression.

## Native visual compatibility result

The final correct-station native executions completed all thirteen
effective palettes. The [final screenshots](final/screenshots/) contain
260 PNGs, paired with the 260 accepted-baseline captures from this stage.
The [pixel comparison](visual-comparison.tsv) uses the historical
application-content crop, excluding 80 px at the top and bottom for
device system-bar variability. All 260 pairs are present and 240
content crops are pixel-identical. Of the 240 pairs belonging to the
twelve unaffected effective palettes, 236 are exact. Four Obsidian
captures differ in only six pixels each (0.00025%–0.00027% of the crop).

Last Signal retains four exact captures; the other sixteen differ in
the small frame borders and rasterized static detail. Popular differs
in 2.646% of content pixels and Mini Player Playing in 2.875%; the
normalized image RMSE of these representative pairs is about 0.006.
Expanded fallback Now Playing differs in 0.594% of content pixels.
Direct inspection of the [baseline Popular](baseline/screenshots/last_signal/01-popular.png)
and [final Popular](final/screenshots/last_signal/01-popular.png) and the
[baseline receiver](baseline/screenshots/last_signal/10-now-playing-fallback.png)
and [final receiver](final/screenshots/last_signal/10-now-playing-fallback.png)
shows the preserved geometric proportions, readable stencil typography,
original textured surfaces and receiver illustration. The changed edge
antialiasing and minor compositing differences warrant owner review as
part of the existing visual acceptance. No decorative component was
removed. Other visual comparisons, including error/loading, theme
chooser, large fonts and landscape, are retained in the same inventory.

All 104 expanded-player sample windows across the baseline/final
inventory are in [expanded frame data](expanded-frames.tsv) with the
[pooled summaries](expanded-summary.tsv). All 52 paused windows reported
zero frames; no dropped samples were reported. Last Signal playing
expanded P95 remained close (136.938 to 135.929 ms), and jank remained
high on this software-rendered emulator (100.00% to 98.55%). The full
player's animation cadence and visible drawing remain the accepted
implementation; the primary measured improvement is in recurring list
and control rendering. The first expanded inventory also showed
between-session PSS variation across unchanged palettes, motivating a
same-session Last Signal repeat for resource interpretation.

That matched repeat passed on both the accepted baseline and clean
final APK. Using the fixed station-selection fixture, each produced
132 playing frames across two sample windows. Playing P95 was
133.540 ms baseline and 135.164 ms final; both samples were above
the emulator deadlines. CPU was 8,431 and 8,815 ms. The PSS ranges
were 211,445–211,613 KiB baseline and 180,707–181,427 KiB final,
reversing the direction of the earlier cross-session observation.
Both paused states produced zero frames, with process CPU 41 and
39 ms. This variation is inconsistent with a sustained 27 MiB
increase attributable to the small raster cache. The
[paired windows](expanded-pair-frames.tsv) and
[summary](expanded-pair-summary.tsv) preserve the direct comparison.

## Production optimization measurement

The first final Last Signal run completed all 48 controlled gestures.
It retained one playback owner, one original stream request, advancing
audio during Playing and the fully retired decoder/source while Paused.
The shared small raster cache retains the original grain, scratch,
patina, gradient and bevel drawing; it replaces repeated processing of
that static geometry in small control surfaces with an exact-size
transparent image. Native inset borders avoid the per-node generic
border masks. The 12-size cache is bounded to 3 MiB retained raster
storage, with large surfaces retaining their original vector paths.

| State | Corrected baseline P95 ms | Candidate P95 ms | Baseline jank % | Candidate jank % | Baseline / candidate CPU ms |
|---|---:|---:|---:|---:|---:|
| Playing | 101.882 | 85.447 | 80.83 | 68.36 | 47,457 / 44,645 |
| Paused | 101.527 | 84.373 | 75.78 | 53.35 | 26,843 / 25,324 |

| State | Baseline / candidate P50 ms | Baseline / candidate P99 ms | Baseline PSS range (KiB) | Candidate PSS range (KiB) |
|---|---:|---:|---:|---:|
| Playing | 67.297 / 50.602 | 117.781 / 102.608 | 167,203–192,848 | 165,747–187,287 |
| Paused | 72.638 / 51.785 | 102.212 / 86.744 | 171,454–191,822 | 179,985–191,279 |

The candidate held up to 58 process threads during playback and 56
while paused, comparable to the prior maxima of 59 and 57. The
individual native and Java heap, file descriptor, artwork queue and
playback request observations are retained in the resource inventory.

This is the actual combined production candidate, with the original
decorative elements retained. The matched repeat and native visual
comparison are recorded separately.

All thirteen final scrolling probes passed. Each of the 496 gestures
advanced the list, with zero dropped FrameMetrics samples and no
unwanted playback action. The detailed palettes use 48 gestures,
and the other eight use 32. The independent final quick repeat
also completed all 64 gestures. Last Signal's repeat P95 is 85.195 ms
playing and 84.226 ms paused, with jank 65.55% and 47.39%, respectively.

| Effective palette | Baseline / final playing P95 ms | Baseline / final paused P95 ms | Baseline / final playing jank % | Baseline / final paused jank % |
|---|---:|---:|---:|---:|
| System light | 72.674 / 73.344 | 69.002 / 68.734 | 56.55 / 57.36 | 36.36 / 38.25 |
| System dark | 84.819 / 84.453 | 68.700 / 68.460 | 56.45 / 53.07 | 38.91 / 36.68 |
| Dark | 68.957 / 81.033 | 68.383 / 68.279 | 48.78 / 53.91 | 36.23 / 36.35 |
| Classic | 68.925 / 84.822 | 68.346 / 68.715 | 51.16 / 60.67 | 38.22 / 41.70 |
| Cyberpunk | 73.777 / 84.002 | 68.304 / 69.176 | 58.62 / 52.95 | 39.06 / 39.97 |
| Nordic | 86.016 / 81.332 | 69.373 / 68.435 | 58.22 / 55.17 | 39.61 / 38.71 |
| Graphite | 78.653 / 73.652 | 68.486 / 68.472 | 52.46 / 57.80 | 35.39 / 39.97 |
| Ivory | 71.517 / 71.881 | 68.168 / 68.238 | 51.57 / 54.63 | 34.38 / 38.85 |
| Obsidian | 70.751 / 84.270 | 69.084 / 68.547 | 54.59 / 59.41 | 39.77 / 37.44 |
| Last Signal | 101.882 / 85.447 | 101.527 / 84.373 | 80.83 / 68.36 | 75.78 / 53.35 |
| Odyssey | 69.091 / 68.632 | 68.819 / 69.933 | 57.32 / 55.65 | 45.98 / 49.53 |
| Phosphor | 69.241 / 71.785 | 68.269 / 68.261 | 40.31 / 41.24 | 33.44 / 39.66 |
| Amber | 68.563 / 84.235 | 68.075 / 70.324 | 43.36 / 41.25 | 32.98 / 49.02 |

Dark and Last Signal use the corrected, warmed baseline for this table;
the other palettes retain the first full-inventory observations. Dark's
quick final repeat P95 was 71.178 ms playing, demonstrating the
between-run variance of this environment. Classic, Obsidian, Cyberpunk
and Amber show larger individual changes in the first inventory
comparison. These unchanged rendering roles were measured again in
alternating paired runs on the same live emulator, reinstalling the
byte-verified baseline and candidate production APK between the pairs.
All eight quick runs passed and all 256 gestures moved, with no dropped
frame-metrics samples.

| Palette | Paired baseline / final playing P95 ms | Paired baseline / final paused P95 ms | Paired baseline / final playing jank % | Paired baseline / final paused jank % |
|---|---:|---:|---:|---:|
| Classic | 80.690 / 84.095 | 68.099 / 68.825 | 59.34 / 54.27 | 39.59 / 41.81 |
| Amber | 83.377 / 84.136 | 68.553 / 68.364 | 42.39 / 41.28 | 41.29 / 41.56 |
| Obsidian | 83.552 / 69.053 | 68.413 / 68.111 | 56.45 / 55.74 | 38.94 / 35.85 |
| Cyberpunk | 69.483 / 69.429 | 68.282 / 68.232 | 56.65 / 54.57 | 35.30 / 35.83 |

The paired data resolve the larger first-series differences: the largest
remaining positive playing P95 change is 3.405 ms in Classic, with lower
jank. Amber's paused jank changes by 0.27 percentage points and Obsidian's
playing P95 is lower. The controlled measurements show no reproducible
material regression in these unaffected theme paths. Emulator variability
and physical-device review remain explicitly distinct.
The [raw frame samples](frame-runs.tsv), [resource observations](resources.tsv)
and [pooled results](pooled-performance.tsv) retain the full measurements.

The incrementally assembled measurement APK and the clean Debug output
have different outer package hashes and entry order. Inspection of all
263 ZIP entries found identical decompressed SHA-256 values, compressed
lengths and timestamps. See [candidate/clean entry inspection](candidate-clean-package-entries.txt).
The production classes, resources, manifests, fonts and other payloads
therefore match byte-for-byte. The clean Debug artifact is used for the
final Last Signal/Dark confirmation and connected regression.

The clean artifact's Last Signal confirmation passed all 48 gestures,
recording 930 playing frames and 745 paused frames. Pooled P95 was
84.717 ms playing and 83.590 ms paused, with missed-deadline fractions
65.70% and 46.71%. This additional run corroborates the improvement
measured on the incremental package's identical production payloads.
The paired clean Dark reference also passed all 48 gestures, with
P95 69.387/68.216 ms and jank 50.53/33.95% during Playing/Pause.
Both clean runs had zero dropped FrameMetrics samples. Process CPU
for Last Signal was 43,263 ms playing and 24,954 ms paused, with PSS
ranges of 166,238–189,183 and 172,446–187,702 KiB. The corresponding
Dark CPU observations were 43,039 and 28,355 ms.

## Typography and provenance

The source resources are identical to the accepted theme inventory.
The [binary font inspection](font-inspection.txt) verifies the four
static TrueType files and their actual name/cmap tables. Black Ops One
Regular has 410 covered codepoints and all eighteen Polish accented
characters. Both Orbitron weights have 207 codepoints and cover Ó and ó;
Android's system fallback supplies the remaining Polish characters and
international scripts. VT323 Regular has 568 codepoints and all eighteen
Polish characters. Native Compose text retains Unicode identity and the
normal Android font scaling and fallback mechanisms.

The accepted Black Ops One source is the coherent historical Google
Fonts distribution at `35b26b31773a8ca372d6430899d705822e021699`,
version 1.003, with the original Sorkin Type Co. metadata, FONTLOG and
OFL 1.1. The later upstream PinyonScript naming discrepancy was resolved
in the accepted Last Signal stage through that pinned source. Orbitron
and VT323 also retain their original approved OFL 1.1 font binaries and
notices. The exact font and local receiver hashes are in the baseline
inventory and the three existing provenance records:

- [Last Signal assets](../../design/assets/last-signal/README.md)
- [Odyssey assets](../../design/assets/odyssey/README.md)
- [Terminal assets](../../design/assets/terminal/README.md)

Both generated receiver images, original icon paths and deterministic
metal/terminal textures remain project assets. The Last Signal raster
cache is generated from the same original Kotlin drawing in memory.
It introduces no new binary resource or remote font provider. The
[current drawing source hashes](final-theme-source-hashes.txt) identify
the optimized source and the shared unchanged drawing implementations.
The GPL-3.0-only project and the applicable third-party font licenses
remain in force. The provenance review does not establish comprehensive
trademark clearance for the theme names. The clean build audit verifies
the final package entries and license byte hashes.

## Clean build and package audit

The independent clean offline and online validation invocations passed
in 3m 25s and 2m 13s, respectively. Both assembled Debug and Android
test APKs, ran all 297 JVM cases, completed Lint and R8, and assembled
unsigned Release APK and AAB outputs. All 297 accepted JVM identities
remain present. Offline Lint reported 16 warnings and online Lint 28
warnings, including the dependency/tool version availability warnings;
neither invocation reported errors. No dependency or toolchain version
changed. All 21 resolved graph files and the merged Debug/Release
manifests are byte-identical to the accepted baseline.

| Package | Baseline bytes | Final bytes | Change (bytes) |
|---|---:|---:|---:|
| Debug APK | 17,403,778 | 17,403,778 | 0 |
| Unsigned Release APK | 4,696,980 | 4,696,980 | 0 |
| Release AAB | 7,809,874 | 7,810,111 | +237 |

The clean online/offline outputs match exactly, including their Android
test APK. The [build validation record](build-validation.txt) contains
the hashes, resolved graph comparison, Lint categories, R8 mapping
inspection, ZIP integrity results, and exact packaged font, receiver
and license byte hashes. The original native and notice entries remain
present without changes. The accepted reference screenshots and original
receiver source image hashes are in [reference-source-hashes.txt](reference-source-hashes.txt).

After correcting only the new focus-feedback test fixture, the clean
offline and online validation workflow was repeated successfully in
2m 20s and 2m 09s. The production Debug APK, Release APK and AAB hashes
and sizes remain identical to the first clean builds. The final clean
Android test APK has SHA-256
`181901b5fc33e71c3d29fab9e5c69c6c02c739b808ff447b4e8592c1671a384e`
in both build modes. All 297 JVM cases, the same Lint outcomes, R8 and
the 21 dependency graphs were verified again. The earlier successful
[build record](build-validation-before-focus-fixture.txt) preserves
the previous test artifact. A device installation attempt used the
historical environment script's other emulator serial and executed no
tests. The final installation explicitly selected the active 5574
emulator. The [actual APK permission dump](package-permissions.txt)
matches the baseline for Debug and Release.

## Audio and selection stress

The focused `inventoryStressKeepsProgressiveAndHlsOwnersAcrossThreeCompleteCycles`
case passed all three twelve-choice cycles for each controlled stream
format (72 theme selections in total). Each resource sample follows a
1.5-second settling period. The single engine, selection revision and
catalog request count remained stable. Progressive playback retained
one audio request and one active connection. HLS continued normal
manifest and segment requests through the same authoritative engine.
Rendered audio advanced in both formats.

| Format | PSS start / peak / final (KiB) | Threads start / final | FDs start / final | Rendered output start / final |
|---|---:|---:|---:|---:|
| Progressive | 159,941 / 168,165 / 163,175 | 56 / 53 | 207 / 206 | 76 / 542 |
| HLS | 171,244 / 171,260 / 170,782 | 75 / 71 | 212 / 214 | 92 / 515 |

The HLS fixture observed manifests 2–5 and segments 3–6 across the
settled samples, without unexpected requests. Platform graphics
accounting reported zero in this software-rendered emulator; PSS and
native heap evidence provide the practical resource observations. These
finite stress runs support bounded resource behavior and cannot prove
absence of leaks on all devices.

The separate 36-selection visual and resource stress invocation passed
in 67.798 s. It retained one engine and original stream connection,
two catalog requests, two artwork requests, and unchanged Favorites
database bytes. PSS was 160,814 KiB initially, 178,836 KiB at the
observed peak, and 176,617 KiB after the last selection and viewport
checks. Threads were 52 initially and finally; file descriptors changed
from 204 to 191. Rendered audio progressed from 377 to 2,437. The raw
[selection stress evidence](theme-switch-evidence.txt) and
[test result](theme-switch-result.txt) retain the separate invocation.

All 26 host-controlled seed/restore executions passed for the thirteen
effective palettes. Each restoration used a different process ID from
its seed, restored the persisted choice (including explicit Dark and
both System appearances), retained the saved Favorite and checked that
restoring preferences does not start audio. The [case pairs](process-restoration.tsv)
and [instrumentation evidence](inventory-device-evidence.txt) record
the actual process identities and resource observations.

## Accessibility and feedback verification

The focused standard-palette large-font test passed and the historical
special-theme cases remain in regular regression. These cases use a
narrow 332 dp content viewport and 165% font scale, exact accessible
international labels, and independent enabled 48 dp or larger Pause and
Stop targets in both Mini Player and expanded Now Playing. The JVM
contrast cases retain their existing semantic palette checks.

The all-palette feedback fixture initially attempted to clear the only
keyboard focus target and also accessed the focus manager before the
fixture composition was attached. These harness failures are preserved
in the [first](focus-initial-attempt.txt), [second](focus-second-attempt.txt)
and [third](focus-third-attempt.txt) attempt logs. The final fixture uses
two explicit focus requesters, including an inert focus target, and
waits for the actual control. It then samples visible keyboard-focus
feedback, presses the production transport component, verifies a visible
pressed-state change and cancels the gesture without any transport
activation. The [fourth invocation](focus-final-attempt.txt) passed in
24.084 s with all thirteen effective palettes confirmed in the
[focus and pressed evidence](focus-pressed-evidence.txt). These are
distinct targeted attempts. The final clean build and full connected
regression use the corrected test fixture.

## Full connected Android regression

The final clean `connectedDebugAndroidTest` invocation completed on the
API 37 emulator with Gradle exit 0 in 16m 52s. Its XML contains 209 cases,
189 regular passes, 20 expected opt-in skips and zero failures or errors.
All 187 accepted regular cases and all 18 accepted opt-in identities
remain present. The two added regular cases are the standard-palette
international/large-font touch-target check and the all-palette
focus/pressed-state check. The new native inventory and three-cycle
progressive/HLS stress cases are opt-in and passed separately.

The full regression ran at the original platform animation setting,
with actual lock-screen behavior enabled. No intervention was required
during the invocation. The keyguard's original disabled state was
restored after completion. The [case inventory](android-results.tsv),
[run summary](android-run-summary.txt), [keyguard evidence](connected-keyguard.txt)
and [lifecycle/feedback evidence](connected-lifecycle-evidence.txt)
record the actual results. The XML SHA-256 is
`b6edbb7d9b36c60cebe65e5f760ccc3b30532ffd2728e72624a22e6b54570eb3`.
The Debug and Android test APK hashes after the connected task match the
final clean artifact hashes in the build audit. The separately executed
native, frame, process-restoration, focus-harness and stress attempts
remain represented in their own evidence files.

## Technical verdict and boundaries

The stage passes the technical validation and rendering optimization
checks. Last Signal's recurring list/control rendering cost decreased
in the initial production candidate, repeated comparison and final clean
APK. The paired measurements of unaffected themes show no reproducible
material regression. All thirteen effective palettes retain their
approved appearance, with the localized minor Last Signal raster/outline
pixel differences and the six-pixel Obsidian comparisons documented.
The existing waveform lifecycle, settings and playback owners retain
their verified behavior. The full connected invocation, clean builds,
package, license, resource and native visual checks are complete.

The expanded Last Signal player retains high rendering cost in the
software-rendered emulator during active waveform animation. Warmed
frame observations exclude startup/first-draw frames, and the platform
graphics accounting is limited in this environment. Actual physical-device
frame pacing, thermals, long-term resource behavior and owner visual
approval remain for the project owner. The [stage document's checklist
and rollback procedure](../../stages/STAGE-1I.2D.5.md) describe that
review. The subsequent roadmap stages remain unimplemented.
