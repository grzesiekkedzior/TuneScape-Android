# Stage 1I.2D.2 — Phosphor and Amber

## Scope and accepted baseline

The starting point is commit `8381365` on `feature/architecture-foundation`.
The owner accepted the Odyssey implementation following physical-device use.
The baseline contains 296 JVM passes, 179 confirmed regular Android passes,
16 Android opt-ins, ten theme choices and eleven effective palettes.

Phosphor and Amber append the stable dark identities `phosphor` and `amber`
after Odyssey. They complete the approved special-theme order, with twelve
production choices and thirteen effective palettes including both System
appearances. The existing settings repository, default Dark appearance,
preference identifiers, confirmation/rollback and unsupported-value behavior
continue to own theme selection.

## Shared design

`TerminalTheme` supplies one immutable `ThemeVisuals` instance and two separate
semantic palettes from the owner-approved
[Phosphor reference](../design/references/11-Theme-Phosphor.png).
The shared native Compose visual roles contain VT323 display and metadata
typography, rectangular frames, reverse-video selected controls, original
terminal icons, localized static header scanlines, monochrome initials and one tintable
receiver drawing. Both waveform styles use the existing decorative phase
and lifecycle gate. The original screen and artwork owners, catalog,
Favorites, playback and gesture logic remain shared.

The terminal activity drawing uses a stepped full trace and lower Mini
Player bars. The receiver uses two static prepared path drawings and applies
the current phosphor ink. Genuine station logos retain their original
pixels, and the disabled-artwork path renders stable initials. The
[shared asset provenance](../design/assets/terminal/README.md) records the
unchanged locally bundled font and notices and original source drawings.

## Build and focused validation

The final clean offline and online builds passed (1m 54s and 2m 53s), with all 297
JVM cases passing and the 296 accepted baseline identities preserved.
Lint, R8, both APKs and AAB packaging passed. All 21 dependency graphs,
both manifests and original native/notice entries match the accepted
baseline. Each final online and offline production output and Android test
APK has the same hash.

Both final native screenshot cases and all 15 focused Android invocations
passed after one targeted retry of the Phosphor screenshot case. These include real screen-off/unlock, progressive/HLS playback,
pagination, large-font international labels, 36 rapid theme selections
and distinct-process restoration for each theme. The 38 native captures
are available in the [stage audit](../audits/stage-1i2d2/README.md).

The 36-selection visual stress case passed. All 46 comparison pairs across
the ten previously accepted themes and historical viewport states have zero
content pixel differences. A paused playback diagnostic in the initial
performance probe compared a generation-local decoder counter before and
after asynchronous release. The test-only probe now awaits the retired
decoder and verifies actual absence of output and new calls in the settled
paused state. The clean builds after that test-only correction retained
the original production APK hashes. A controlled scanline diagnostic then
showed material P95 and jank improvements when the full-area screen and
Mini Player stripe paths were removed. The final production visual reduces
the effect to the small static headers. The audit preserves the original
visual evidence, full-area measurements, and diagnostic samples separately.
The final clean builds after this rendering correction passed.
The final visual stress retained all 46 legacy content comparisons.
Both terminal themes completed all native and focused device cases,
including the separately repeated Phosphor native-evidence case.
All 144 final scrolling gestures moved the list, with no dropped
FrameMetrics samples and complete paused decoder/source cleanup. The
final Phosphor and Amber pooled P95 values during playback were 67.952
and 67.850 ms, compared with Dark's 83.144 ms. Pooled jank and CPU
were lower in both playing and paused states. The audit records
the original rendering-cost experiment and residual scenario variation.
The final full `connectedDebugAndroidTest` invocation passed in 27m 53s
with 187 regular passes, 18 opt-in skips and no failures or errors across
205 cases. All 179 accepted regular Android cases are preserved. Two
historical animated-loading UI-driver waits required brief emulator-only
animator-scale recovery, followed by immediate restoration of the original
setting. All four cases that overlapped the interventions passed in
individual normal-motion reruns. The [case inventory](../audits/stage-1i2d2/android-results.tsv)
and [recovery record](../audits/stage-1i2d2/connected-infrastructure-recovery.txt)
distinguish the full invocation, separate attempts, and opt-ins.

Technical validation passed. The two terminal themes and their shared
architecture are implemented. The residual emulator frame-pacing variation,
the localized scanline treatment and final native visual coverage remain
subject to owner visual and physical-device acceptance.

## Changed-file inventory

| Area | Source and resource changes |
|---|---|
| Registration | `model/ThemeId.kt`, `ui/theme/Theme.kt`, `ui/theme/ThemePalettes.kt`, `ui/settings/SettingsScreen.kt`, `res/values/ui_strings.xml` |
| Shared design | New `ui/theme/TerminalTheme.kt`, `ui/theme/VisualStyle.kt` |
| Existing Compose roles | `ui/components/DiscoveryComponents.kt`, `ui/nowplaying/PlayerScreens.kt` |
| Local runtime assets | `res/font/vt323_regular.ttf`, `assets/licenses/vt323/{OFL,AUTHOR,CONTRIBUTORS}.txt` |
| JVM coverage | `ui/theme/ThemePalettesTest.kt` |
| Android coverage | `playback/CatalogPlaybackAndroidTest.kt`, `playback/ThemeAndroidTest.kt`, `ui/MiniPlayerAndroidTest.kt`, `ui/StationScrollProbe.kt` |
| Project documentation | `docs/ARCHITECTURE.md`, `THIRD_PARTY_LICENSES.md`, this stage document |
| Asset provenance | `docs/design/assets/terminal/README.md` |
| Audit | `docs/audits/stage-1i2d2/` native screenshots, comparison, case results and resource inventories |

Production paths are relative to the app's `src/main` source roots. The
test paths are relative to the corresponding `test` or `androidTest` source
roots. The original owner reference remains in its accepted location.

## Rollback and next step

Select Dark or any previously accepted theme through Settings to change the
appearance. For a future source rollback, revert only this stage after an
owner-authorized commit. Older builds use the established Dark fallback for
unsupported theme identities. Theme selection introduces no storage migration.

Owner visual and physical-device acceptance remain separate from technical
validation. Later responsive-layout stages require their own authorization.

## Owner acceptance checklist

- Compare the native Phosphor Popular, Mini Player and expanded receiver captures
  with the approved reference.
- Compare Amber against the same geometry, hierarchy, typography and icons.
- Review the localized header scanlines against the archived full-area
  CRT appearance and the measured rendering-cost improvement.
- Review Polish and international station names, long metadata, both orientation
  states and enlarged font on the target device.
- Switch between both terminal themes and the previous choices, restart the
  application and confirm preference restoration.
- Exercise artwork enabled/disabled, both station interaction modes, independent
  Favorites and playback controls, pagination, Pause, Resume, Stop and repeated
  screen-off/unlock.
- Review physical-device scrolling, frame pacing and the comparative emulator
  results.
