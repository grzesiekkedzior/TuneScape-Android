# Stage 1I.2D.3 — Odyssey theme

## Scope and baseline

The starting point is the accepted Last Signal commit `15762ec` on
`feature/architecture-foundation`. Odyssey is the tenth production theme,
appended after Last Signal with the stable identity `odyssey`. System appearance
still resolves two palettes, giving eleven effective palettes. The default Dark
appearance, previously saved identifiers, and the settings storage format remain
the same.

The visual authority is the owner's [Odyssey reference](../design/references/12-Theme-Odyssey.png).
The implementation uses Jetpack Compose and does not embed the reference as an image.

## Architecture

- `OdysseyTheme` contains an immutable specification and palette, two local static
  Orbitron font weights, chamfered geometry, original icon paths and a cyan activity
  meter. Metadata uses the complementary platform sans-serif and names retain their
  exact Unicode identity.
- `SurfaceStyle.directOutline` lets the shared decoration modifier draw a cached
  native inset path for convex chamfered frames. Its default preserves previous
  drawing behavior. The Odyssey station-row gap and independent expanded Favorite
  and status frames are optional component roles.
- The same application-scoped settings, catalog, Favorites, artwork and playback
  owners serve each visual specification. The theme introduces no persistence,
  networking, playback, lifecycle or navigation owner.
- Both players use the existing decorative waveform phase and lifecycle gate.
  The shared drawing component receives the new centered bar drawing and the
  theme's accent color. No additional animation task or background work is introduced.
- Expanded fallback illustration is generated specifically for the project and
  decoded on the IO dispatcher into one cached local bitmap. Available station
  logos and disabled-artwork initials use the existing rendering path.

## Documentation and evidence

The [audit](../audits/stage-1i2d3/README.md) contains the final semantic palette,
native screenshots, reference comparison, compatibility checks, resource measurements
and test results. The [asset inventory](../design/assets/odyssey/README.md) records
the generated receiver, editable icon source and exact OFL typography provenance.

## Build validation

The final clean offline and online build suites passed (1m 53s and 2m 32s),
including Debug, Android test APK, JVM, Lint, minified Release APK and Release AAB.
All 296 JVM cases passed with all 295 baseline case identities preserved. Both
manifest files and all 21 dependency graphs match the accepted baseline. Package
integrity, original native libraries/notices and exact added asset hashes were
verified. Dependency, build plugin and permission additions are all zero.

All eight final focused Android invocations passed, including the native evidence
capture, real lock/unlock, progressive and HLS rendering, pagination, large-font
touch targets, 34 rapid selections, and a distinct-process preference restoration.
The 30-selection visual stress case passed. All 42 comparison pairs across the
nine previous themes and historical viewport states have zero content differences.

Both StationScroll probes passed, with all 48 gestures moving the list and zero
dropped FrameMetrics samples. Dark and Odyssey respectively recorded pooled
jank percentages of 44.23% and 50.39%, P95 durations of 68.407 and 68.092 ms,
and process CPU totals of 38,305 and 36,520 ms. Owner physical-device review
of the measured jank increase is required. The audit contains all scenario
breakdowns and memory samples.

The full connected Android regression ran all 195 cases in 17m 54s. Its
first result was 178 passes, 16 expected opt-in skips and one timing failure.
The exact historical case passed a subsequent targeted connected invocation on
byte-identical final production and test APKs. Across those reports all 179
regular cases are confirmed passing, with all 175 accepted baseline regular
identities and 16 opt-ins preserved. The audit records both attempts and the
intermediate focused timeout explicitly. A single failure-free full invocation
was not obtained.

## Technical verdict

The requested implementation and validation are complete. All unique regular
case results are passing after the targeted retry. The native reference comparison,
font and asset provenance, clean build and packaging checks are documented.
Owner visual and physical-device acceptance is pending, including review of the
observed emulator jank increase.

## Changed-file inventory

| Area | Source and resource changes |
|---|---|
| Theme registration | `model/ThemeId.kt`, `ui/theme/Theme.kt`, `ui/theme/ThemePalettes.kt`, `ui/settings/SettingsScreen.kt`, `res/values/ui_strings.xml` |
| Visual roles and Odyssey implementation | `ui/theme/VisualStyle.kt`, new `ui/theme/OdysseyTheme.kt` |
| Shared Compose rendering | `ui/components/StationComponents.kt`, `ui/components/DiscoveryComponents.kt`, `ui/navigation/TuneScapeAppShell.kt`, `ui/nowplaying/PlayerScreens.kt` |
| Runtime assets | Two `res/font/orbitron_*.ttf` files, `res/drawable-nodpi/odyssey_receiver.webp`, three original files in `assets/licenses/orbitron/` |
| JVM coverage | `ui/theme/ThemePalettesTest.kt` |
| Android coverage | `playback/CatalogPlaybackAndroidTest.kt`, `playback/ThemeAndroidTest.kt`, `ui/MiniPlayerAndroidTest.kt` |
| Project documentation | `docs/ARCHITECTURE.md`, `THIRD_PARTY_LICENSES.md`, this stage document |
| Asset source | `docs/design/assets/odyssey/` original PNG and provenance |
| Audits | `docs/audits/stage-1i2d3/` comparison, native evidence, test, build and resource inventories |

Production file paths in the table are relative to the application source roots
under `app/src/main`, and the test paths to their corresponding `test` or
`androidTest` source roots. The original owner reference remains in its accepted
location.

## Rollback and next step

Select Dark or any of the nine existing choices to change appearance without
affecting playback, Favorites or the catalog. For a source rollback, revert only
the Odyssey-specific changes and optional role extensions using the accepted
Last Signal commit `15762ec` as the comparison point. The previous settings
reader treats the newer unknown identity as the normal Dark fallback. No schema
or migration is involved.

Owner visual and physical-device acceptance remain separate from technical validation.
Phosphor and Amber remain outside this stage.

## Owner acceptance checklist

- Compare the native Discover and expanded-player captures with the approved Odyssey reference.
- Inspect the typography, cyan outlines, angular panels, icons, activity meters and fallback
  illustration on a physical Android device.
- Inspect Polish and international station names, a larger system font, narrow portrait
  and rotated landscape layouts.
- Switch Odyssey to the previous themes and back, restart the application, and confirm the
  saved selection.
- Check both station interaction preferences, independent Favorite and transport controls,
  artwork enabled and disabled, and continued playback through paging and theme switches.
- Exercise Home, screen-off, unlock, pause, resume, stop and subsequent station selection.
- Review the equivalent emulator scrolling measurements and device smoothness with the
  intended target hardware.
