# Stage 1I.2D.5 — Theme validation and rendering optimization

## Scope and accepted baseline

The owner accepted all twelve production theme choices at `eca2240` on
`feature/architecture-foundation`. This stage preserves every approved
visual identity, the thirteen effective palettes, persisted settings,
and the shared gesture, catalog, playback and waveform architecture.

The actual baseline inventories contain 297 passing JVM cases, 187
regular Android passes and 18 opt-in cases. The previous technical
observations and asset provenance remain in their accepted stage files.
The [stage audit](../audits/stage-1i2d5/README.md) records the fresh
measurements, test evidence and acceptance criteria.

The roadmap includes owner-approved future Android Auto integration in
Stage 1I.2F. That work and the adaptive layout remain outside this stage.

## Rendering optimization

The initial isolation measurements identify potential costs in generic
chamfered borders and repeated control texture drawing. The resolved
Compose artifact uses a per-node bitmap cache for generic outlines.
A repeated warmed control series shows that the static control texture
is the more reproducible frame-time contributor. Last Signal's artwork,
playback and Favorite surface roles select the existing native cached
inset outline path. Its frequently repeated small light-metal texture
also prepares a transparent image at the same pixel size, reusing the
original geometry and colors. The existing twelve-size LRU bounds
retained raster data to 3 MiB. Larger surfaces keep their vector drawing.
The same chamfer definition, semantic ink, dimensions, weathered metal
treatment and original icon drawings remain in use. The other waveform
and theme definitions retain their accepted characteristics.

The updated test probes cover all thirteen palettes, isolated frame
costs, expanded Now Playing frame measurements, the native catalog
surfaces, international labels and three complete theme-selection
cycles with controlled progressive and HLS audio. An initial frame
collection race in the probe was corrected using a synchronized
snapshot of its callback samples. The native fixture also uses row-specific
controls to select the intended stations deterministically.

## Rendering results

All thirteen final scrolling probes completed with 496/496 moved
gestures and zero dropped FrameMetrics samples. Relative to the
corrected warmed baseline, the original Last Signal playing P95 of
101.882 ms decreased to 85.447 ms and paused P95 of 101.527 ms decreased
to 84.373 ms. The quick repeat confirmed P95 values of 85.195 and
84.226 ms. Playing jank decreased from 80.83% to 68.36%, and paused
jank from 75.78% to 53.35%, with lower process CPU and comparable PSS.
The paired eight-run repeat for Classic, Amber, Obsidian and Cyberpunk
resolved the larger initial cross-session variations, completing all
256 gestures. The audit contains the complete per-palette performance
table, raw frame samples, resource measurements, failed measurement
attempts and separate expanded-player results.

The final clean Debug artifact confirmed Last Signal P95 of 84.717 ms
playing and 83.590 ms paused, with jank 65.70% and 46.71%. Its matched
Dark reference measured 69.387/68.216 ms. All 96 clean confirmation
gestures moved with zero dropped samples. The expanded-player paired
repeat retained the original drawing and cadence, with comparable
P95 and zero settled paused frames in both versions.

## Build and artifact validation

The independent clean offline and online builds passed, including Debug,
Android test APK, all 297 existing JVM cases, Lint, release R8, unsigned
release APK and release AAB. All 21 dependency graphs and both merged
manifests match the accepted baseline. Offline Lint reported 16 warnings;
online Lint reported 28 warnings, including available-version metadata,
with zero errors in either invocation. The final clean Debug and Release
APK sizes are unchanged at 17,403,778 and 4,696,980 bytes. The AAB grew
by 237 bytes to 7,810,111 bytes. Packaged font, artwork and license hashes
match the original resources. The build [audit record](../audits/stage-1i2d5/build-validation.txt)
contains the exact results. The incrementally measured Debug ZIP differs
in entry order from the clean Debug ZIP, while all 263 decompressed
entry SHA-256 values match. The clean package received a final targeted
measurement confirmation.

## Functional and visual regression

**Technical verdict: PASS.** The final clean `connectedDebugAndroidTest`
invocation passed in 16m 52s with 189 regular passes, 20 expected opt-in
skips and zero failures/errors across 209 cases. Both new regular cases
passed in this invocation, and all 187 earlier regular and 18 earlier
opt-in identities are preserved. Separately executed native inventory,
audio stress, process-boundary and feedback tests retain individual
attempt evidence. The two final independent clean build workflows
after the focus test-fixture correction passed in 2m 20s and 2m 09s.
Production hashes remained identical and the final Android test APK
hash matched between the two clean builds.

The native visual comparison contains 260 before/after content pairs
across thirteen effective palettes. Of these, 240 are pixel-identical.
The twelve unaffected palettes account for 236 exact pairs and four
Obsidian pairs differing in six pixels each. The remaining localized
Last Signal edge and raster compositing differences preserve the approved
design and are shown in the audit. All 52 paused expanded-player sample
windows recorded zero frames. The controlled switching stress retained
one playback engine and the existing catalog/artwork owners and Favorite
data. All 26 process seed/restore opt-in invocations confirmed distinct
process identities and restored the selected effective appearance and
saved station. The stress invocations covering 72 selections during
progressive/HLS playback and 36 visual/resource selections passed.
The final focus/pressed-state check confirmed
all thirteen effective palettes without transport activation.

Owner visual and physical-device acceptance remain separate from this
technical verdict. The high active expanded-player frame cost on the
software-rendered emulator, measured PSS variability, and cold-start
measurement limits are documented in the audit.

## Changed-file inventory

| Area | Files |
|---|---|
| Production rendering | `ui/theme/LastSignalTheme.kt` |
| JVM validation | `ui/theme/ThemePalettesTest.kt` |
| Instrumentation | `playback/CatalogPlaybackAndroidTest.kt`, `playback/ThemeAndroidTest.kt`, `ui/MiniPlayerAndroidTest.kt`, `ui/StationScrollProbe.kt` |
| Roadmap | `docs/ARCHITECTURE.md` |
| Documentation | This stage document and `docs/audits/stage-1i2d5/` |

Source paths in the table are relative to the TuneScape package within
the corresponding `app/src/main`, `app/src/test` or `app/src/androidTest`
Kotlin source roots. The original
theme resources, dependency configuration, manifest, third-party notices,
and accepted design references remain in their original locations.

## Safe rollback and future work

All twelve theme identifiers, the existing settings storage and the
default Dark fallback remain compatible. Users can select another
accepted appearance through Settings while playback continues. A future
source rollback can reverse the isolated Last Signal native outline and
small-texture raster changes; no preference, Favorites or artwork-cache
schema migration is required. The accepted reference screenshots and
historical audits remain available. Physical-device frame pacing and
owner visual acceptance are separate from the software-rendered emulator
measurements. The adaptive layout and Android Auto stages require their
own implementation contracts.

## Owner physical-device acceptance checklist

- Compare the final Last Signal Popular, Mini Player and expanded
  receiver screenshots with the approved reference, including its
  original textures, icons, frames, typography and accent.
- Review the thirteen effective appearances, their font fallback,
  enlarged text, narrow portrait and existing landscape presentation.
- Scroll a populated station list with artwork enabled and disabled,
  both row interaction modes, active playback and settled Pause.
- Assess sustained CPU use, thermal behavior, frame pacing and the
  high-cost expanded Last Signal animation on intended target hardware.
- Exercise independent transport and Favorites actions, pagination,
  continuous progressive/HLS playback through theme switching, and
  screen-off/unlock in both player presentations.
- Confirm settings and Favorites persist across an actual process
  restart, including System light/dark changes.
