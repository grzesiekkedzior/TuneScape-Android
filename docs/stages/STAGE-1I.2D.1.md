# Stage 1I.2D.1 — Advanced theme architecture

## Baseline and scope

The starting point is `78d6991` (`feat(ui): enhance mini player and fix waveform lifecycle`) on the clean `feature/architecture-foundation` branch. The accepted Stage 1I.2C lifecycle correction has 293 JVM passes, 170 regular Android passes and 14 Android opt-ins. The existing actual theme inventory contains eight choices, with nine effective palettes when System light and dark are counted separately. [Stage 1I.2C and lifecycle correction](STAGE-1I.2C.md)

This foundation extends the existing Compose design system. The existing application still exposes only System, Dark, Classic, Cyberpunk, Nordic, Graphite, Ivory and Obsidian. Phosphor, Amber, Odyssey and Last Signal are future implementation contracts. No font files, textures, illustrations, final special-theme icons or new runtime dependencies are introduced.

## Architecture

Previously `ThemePalettes` supplied semantic colors and `UiType` and `Metrics` held common typography and dimensional values. Custom components selected rounded shapes and built their frames and icon strokes inline. The waveform appearance was embedded in its lifecycle composable.

`ThemeSpecification` now combines `TuneScapeColors`, `ThemeVisuals` and `SystemBarAppearance`. `ThemeSpecifications` caches one immutable specification per effective palette. The same `ThemeId` and Android night mode resolve that specification. Both semantic colors and independent visual roles are provided through Compose locals. Existing palettes share `StandardVisuals`, whose values reproduce the current styling. Material 3 receives the corresponding color scheme, typography and optional shapes. The native interaction indication remains the default unless an explicit pressed ink is supplied.

`ThemeTypography` exposes wordmark, headings, labels, station title, metadata, playback status, codec/bitrate and artwork initials roles as Compose `TextStyle` values. A future specification may select local font families and weights per role. System font scaling and normal Compose text layout remain active. `Metrics` continues to own the shared viewport spacing and minimum touch dimensions.

`SurfaceStyle` and `ComponentStyles` describe each visual frame with reusable Compose `Shape`, optional outline thickness and optional static `SurfaceTexture`. `ChamferedCornerShape` supplies a bounded symmetric cut-corner outline in addition to the existing rounded and rectangular Compose shapes. Shared surface decoration draws within its outline using a cached draw path when a texture is supplied. Standard surfaces with no texture or frame add no decoration work. The separate semantic foregrounds for selected controls, station text and navigation support reverse-color selection. Existing focus, disabled, error and pressed feedback remain native or under the corresponding semantic colors.

`IconStyle` supplies stroke width, cap, join and an optional immutable provider of local 24-unit icon outlines. `IconAction` selects the corresponding button frame by role, while the existing click and accessibility logic keeps the same target dimensions. `ArtworkStyle` can supply decorative local fallback content in the established artwork tile. The existing network artwork store and its policy remain independent. `GenreStyle` controls the swatch blend and decorative ring. Both waveform canvases receive a `WaveformStyle` containing a normalized-phase drawing and semantic ink. The common lifecycle gate, reduced-motion handling, draw-phase state and frame cadence remain the Stage 1I.2C implementation.

## Future use

| Theme | Visual contract | Shared roles |
|---|---|---|
| Phosphor (`phosphor`) | Deep green terminal, pixel monospace, rectangular outlined controls, reverse selection, optional static scanlines, oscilloscope-style drawing | Local font roles, rectangular `SurfaceStyle`, selected foregrounds, `IconStyle`, static texture and waveform drawing |
| Amber (`amber`) | Same terminal design with amber ink | Reuse Phosphor visual specification and replace semantic palette |
| Odyssey (`odyssey`) | Near-black navy, icy cyan, geometric space-age type, technical chamfers and outline controls | Independent type roles, `ChamferedCornerShape`, frame widths, icon artwork and activity drawing |
| Last Signal (`last_signal`) | Olive/charcoal, sand and amber, stencil headings, industrial frames, radio-receiver fallback and meter-style drawing | Same chamfer/frame and icon roles, local fallback, bounded static texture and activity drawing |

These names and identifiers describe the planned design only. Their on-device registration, actual fonts, final icon drawings and other local assets require the respective implementation stages. The Last Signal name supersedes the earlier Wasteland name.

The settings owner, persisted identifiers, default and unknown-value fallback, confirmation and rollback semantics are untouched. Visual choices drive only UI composition and system bar appearance. No data migration is needed.

## Validation and technical verdict

**PASS for the shared foundation and emulator-based regression coverage.** The visual comparison retained all 38 application-content screenshot pairs pixel-for-pixel, including all nine effective palettes, landscape and enlarged font scale. The full regular JVM inventory passed all 294 cases offline and in the independent online repeat. The serial full connected invocation completed 185 cases with 171 regular passes and 14 expected opt-ins skipped. An initial foreground-service process failure and two animation-related test-driver stalls were retained in the audit. The affected cases passed in final, separate executions with normal motion, and the strict five-cycle lock/unlock waveform check passed as well. The final Android test APK and Lint succeeded after the test recreation helper was shared.

The clean builds generated Debug, unsigned Release and AAB packages and passed R8, Lint and package inspection. The online and offline production output hashes match. The resolved dependency reports, merged manifests, APK permissions, native libraries and packaged license entries match the accepted Stage 1I.2C baseline. The package sizes increased by 49,152 bytes for Debug APK, 16,392 bytes for unsigned Release APK and 23,867 bytes for AAB. All three are free of newly introduced font files and special-theme assets.

All 36 measured scrolling gestures per revision advanced the list. The final paired run recorded lower missed-deadline fractions, increased process CPU of approximately 4% in Play button only mode and 12% in Whole row mode, and a 14 ms increase in p95 for Play button only vertical swipes. Other final p95 values were close to the baseline. The 24-selection theme runs retained one active audio owner and connection, the catalog and artwork request counts and the Favorites data. The finite emulator measurements warrant physical-device review of sustained frame pacing and CPU use.

The three OFL-1.1 font candidate records and future resource provenance requirements are documented in the audit. In particular, Black Ops One has a metadata/notice discrepancy to reconcile before inclusion. Physical-device visual and performance verification and owner acceptance remain pending. Stage 1I.2D.2 follows separate authorization.

See the [audit](../audits/stage-1i2d1/README.md) for visual evidence, provenance, measurements, validation and rollback.
