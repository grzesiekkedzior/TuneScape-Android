# Stage 1I.2D.4 — Last Signal Theme

## Scope and implementation

The owner-approved [Last Signal reference](../design/references/13-Theme-Last-Signal.png)
guides the ninth production theme choice. The accepted baseline is commit
`11e71f8` on `feature/architecture-foundation`, with 294 regular JVM cases, 171 regular
Android cases, 14 opt-ins, eight choices and nine effective palettes.

The fixed dark theme uses the stable identifier `last_signal`, appended after Obsidian.
The existing settings repository owns selection, confirmation, write serialization,
restoration and rollback. The approved default remains Dark and the System choice follows
Android night mode. The production inventory now contains nine choices and ten effective
palettes, including both System appearances.

The shared Compose UI renders all screens through `ThemeSpecification` and role-specific
styles. The new specification supplies stencil typography, original industrial icon paths,
weathered metal frames, a selected-navigation surface, a cached static grain drawing,
chamfered controls and an amber radio-meter waveform. Existing navigation, state owners,
touch gestures, screen insets and playback lifecycle remain in use. The primary expanded
transport is 82 dp and all independent small controls retain their 48 dp touch targets.
The expanded illustration is responsive up to 304 dp. On narrow or short viewports the
established compact layout and scrollable details remain available.

The original receiver illustration is eligible only inside expanded artwork with artwork
enabled and no available genuine station logo. Small station tiles retain their stable
initials and swatches, and genuine artwork retains its original pixels. The fallback is
decoded on a background dispatcher and cached as one bounded image. The waveform drawing
receives the existing normalized phase and adds no lifecycle, playback or animation owner.

## Provenance and license

Black Ops One Regular v1.003 is the unmodified official Google Fonts distribution from
revision `35b26b31773a8ca372d6430899d705822e021699` with SIL OFL 1.1. The actual binary
metadata and historical notices identify Sorkin Type Co. The 2022 PinyonScript naming
discrepancy is avoided using the coherent historical release. The upstream OFL text,
FONTLOG and METADATA are included in application assets and the third-party inventory.
Polish glyph coverage was checked against the exact TTF's cmap. Android supplies platform
fallback for unsupported scripts.

The generated receiver illustration, native metal drawing and icon design are original project
assets. The original source image, generation prompt, pinned font source, actual asset hashes
and license records are preserved in [Last Signal asset provenance](../design/assets/last-signal/README.md).
The application remains GPL-3.0-only. No library, dependency version, build plugin, SDK,
permission, network endpoint, or playback behavior is changed by the theme.

## Validation and owner review

**Technical implementation and regression: PASS.** Owner visual acceptance and
review of the measured frame-time tradeoff remain open.

The detailed [audit](../audits/stage-1i2d4/README.md) records the final palette, native
screenshots, performance, validation, package inspection and residual limitations.
The 17 native captures and 38 legacy-theme pairs enable direct owner comparison.
The 27-theme-selection controlled playback stress test retained one active engine,
one stream connection, the catalog request count and the Favorites database bytes.
All 38 compared legacy application-content crops were pixel-identical.

The final clean online and offline builds passed with 295 regular JVM cases,
Lint and R8, and byte-identical production Debug APK, release APK and AAB.
All 21 resolved dependency reports and the merged debug/release manifests
match the accepted baseline. The packaged font, artwork and notices retain
their exact source hashes.

The full final connected Android invocation passed in 18m 45s, with 190
cases, 175 regular passes, 15 expected opt-in skips and no failures or errors.
All 171 baseline regular Android cases remain present. The related visual,
native-evidence and process-restoration opt-ins passed in separate executions.
The first attempt after the interruption had no online emulator; the successful
full repeat began after restarting the existing AVD and completing boot.

The controlled scrolling comparison retained one active audio connection and
correct gesture behavior with artwork enabled and disabled and both interaction
modes. The Last Signal frame-time results showed a measurable tradeoff on the
API 37 emulator. Janky frames increased from 52.80% to 77.28% and pooled P95
from 84.298 ms to 118.441 ms. PSS remained in a comparable range, and all 48
gestures moved the list with no unintended playback. Owner review of this
performance tradeoff and the approved visual appearance is requested.
The measurements are emulator observations and cannot establish physical-phone
performance.

## Rollback and next stage

Users may choose Dark or any previous theme through Settings. A future source rollback
can revert the isolated Stage 1I.2D.4 changes after the owner has committed them.
If an older build encounters the stored `last_signal` ID, its existing unsupported-value
handling uses the approved default until the user selects a recognized theme.
Favorites, artwork-cache and playback storage schemas require no rollback.

Owner visual acceptance is still required. The revised roadmap places Last Signal
first after the foundation. Phosphor, Amber and Odyssey remain future stages.

## Owner acceptance checklist

- [x] Last Signal is selectable under its stable identifier and persists across processes.
- [x] Native artwork-enabled and artwork-disabled player, catalog, Settings and chooser captures exist.
- [x] All 38 legacy application-content captures match the accepted baseline.
- [x] Independent controls expose direct clickable labels and full touch targets.
- [x] Controlled progressive and HLS playback, scrolling, pagination, and screen lock/unlock are verified.
- [x] Local font, original illustration, source drawings, attribution and package hashes are inventoried.
- [x] Clean online and offline production builds, JVM, Lint, release R8 and package inspection pass.
- [x] Full connected Android regression passed with all 171 previous and four new regular cases.
- [ ] Owner approves the Last Signal visual appearance against the reference.
- [ ] Owner reviews the measured emulator frame-time tradeoff.
