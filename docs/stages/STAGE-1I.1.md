# Stage 1I.1 — Desktop themes and Compose design system

## Starting point and provenance

Android started with a clean `feature/architecture-foundation` worktree at the accepted Stage 1H commit `2b3ce57c5d5903315c14956cb8764501fb66bd77`. Stage 1H passed 251 JVM and 108 Android regular tests and the owner accepted all 12 manual cases. The public Desktop `master` tip was verified before extraction at `f830258063643e1d1bcf312e8d6adceb6a3cb560`. The audit traces the actual programmatic shell colors, selected base QSS, shared rules and playing row delegate. [Stage 1H](STAGE-1H.md) · [Source and semantic mapping](../audits/stage-1i1/theme-mapping.md)

## Implementation

Settings exposes System, Dark, Classic, Cyberpunk, Nordic, Graphite, Ivory, and Obsidian in Desktop order. `ThemeId` gives each choice its Desktop identifier and localized label. The default is Dark. An accessible Theme row expands to radio choices, shows the current selection, and collapses after selection. The Appearance row shows the effective light/dark mode separately. The Activity retains the selected theme in its `ThemeSelectionViewModel` across configuration recreation. A fresh process starts with Dark. Durable preference storage belongs to Stage 1I.2.

`ThemePalettes` resolves the selected identity into immutable semantic colors. `TuneScapeTheme` provides the colors, Material 3 scheme, text selection and content ink. System uses Android's night configuration and the audited Desktop System blends with documented Android inputs. The app enables edge-to-edge once and updates the compatible status and navigation icon appearance when the effective palette changes. API 24–25 use a dark navigation scrim for their white navigation icons. The launch window uses the default Dark background.

The app shell, search, station list, artwork fallback, menus and browse controls, empty/loading/error states, Favorites, Mini Player, Now Playing and Settings share the semantic roles. Desktop shell roles and playing fills carry through. Where a role needs contrast adjustment, the source value and resulting value are in the audit. Station assets keep their pixels. Genre and initials tiles retain their stable identities and use a contrasting foreground. The old Modern Dark palette remains in the historical references. Station rows, navigation structure, typography, screen spacing and Now Playing positioning keep their approved geometry. [Color inventory and comparison](../audits/stage-1i1/theme-mapping.md) · [Design specification](../design/UI-DESIGN-SPECIFICATION.md)

Theme selection has no route or playback intent. Existing ViewModels, the retained media session, artwork store and SQLite repository keep their original ownership. Theme changes have no network or data-writing path. The bundled color values and theme order are derived from the GPL v3 Desktop source. Android stays GPL-3.0-only and the port uses its existing libraries and assets. [Provenance and attribution](../audits/stage-1i1/theme-mapping.md#license-and-provenance)

## Runtime and visual verification

The production Activity tests confirmed all eight accessible radio selections, both System appearances, and system-bar icon mode. A live light-to-dark Android configuration change updated System. Fixed themes kept their palette across the Android night change. The light-theme Search test exercised loading, successful empty results and HTTP 503. During controlled playback, separate switches covered Connecting, Paused and Reconnecting after HTTP 503. The selection revision and playback owner remained stable. ICY titles reached the Mini Player and Now Playing.

The API 37 stress attempt made 24 selections in three complete cycles and navigated among Settings, Discover, Favorites and Now Playing. It exercised both System appearances, Activity recreation, landscape and font scale 1.35. The run lasted 45.682 s. It retained one authority, one active audio connection and one SQLite handle. Rendered buffers advanced from 378 to 1,573. The two catalog calls and two artwork requests remained stable after warm-up. The favorite order and database bytes stayed identical. The scoped StrictMode listener found zero theme-attributed main-looper disk violations. The startup StrictMode opt-in passed separately. The final Stop removed the playback notification and closed the stream. [Focused attempts](../audits/stage-1i1/focused-attempts.tsv) · [Resource samples](../audits/stage-1i1/resources.tsv)

The 42 native screenshots cover Discover, Favorites, Now Playing and Settings in every effective palette, plus representative loading, empty and error states, landscape and larger text. The visual comparison retained the accepted Now Playing artwork position, transport placement and bottom navigation geometry. The compact landscape view keeps its earlier shorter metadata presentation. [Screenshot index and Dark comparison](../audits/stage-1i1/README.md)

## Builds and package inspection

Clean Debug assembly, JVM, Lint, unsigned Release APK and Release AAB all completed in online and offline modes with the pinned Temurin 25.0.5.1+2 environment. The two JVM runs passed all 255 cases, including all 251 Stage 1H cases. Final Lint has zero errors and the same warning identifiers and counts as the clean Stage 1H builds. It reported 22 warnings online and 14 offline. [Build task results](../audits/stage-1i1/build.tsv) · [Test counts](../audits/stage-1i1/test-counts.tsv) · [Lint diagnostics](../audits/stage-1i1/lint.tsv)

The final `connectedDebugAndroidTest` passed all 111 regular cases on API 37 in 6m 50s, including all 108 Stage 1H Android cases. That run skipped 11 opt-ins. Theme stress and the earlier startup StrictMode probe passed in separate opt-in runs. Interim attempts record test-driver corrections, an unavailable initial emulator and the Lint cleanup. [Connected regression attempts](../audits/stage-1i1/regression-attempts.tsv) · [Individual Android cases](../audits/stage-1i1/android-tests.tsv) · [Focused history](../audits/stage-1i1/focused-attempts.tsv)

Both modes produced byte-identical app packages. Debug APK is 16,789,614 bytes (+20,416), unsigned Release APK is 4,195,174 (+20,424), and Release AAB is 7,155,714 (+22,937) compared with Stage 1H. R8 9.5.29 reports minimum API 24. DEX inspection located the production theme and SQLite code and excluded test fixtures, tones and compiler-shaded Guava. All 21 exported dependency reports, four merged manifests, license and notice entries, raster assets and native libraries matched the baseline. This stage added zero dependencies, plugins or permissions. [Packages](../audits/stage-1i1/package-sizes.tsv) · [Resolved graphs](../audits/stage-1i1/dependency-graphs.tsv) · [Merged manifests](../audits/stage-1i1/merged-manifests.tsv)

## Owner verification

1. Start playback from a catalog station, then open Settings and expand Theme. Choose each theme and confirm the reported choice and appearance. Favorite a station and confirm its heart after navigating between Discover, Search, Favorites and Now Playing.
2. With System selected, change Android's light/dark setting. Repeat with Classic or Obsidian selected to verify that fixed themes keep their palette. Check the system icons, landscape layout and enlarged text.
3. During playback, switch themes, open Now Playing and confirm its original positioning and the continuing ICY title. Recreate the Activity or rotate and verify the current theme and selected station. Stop and verify notification cleanup.

## Rollback

Preserve the Stage 1I.1 diff and new evidence before rolling back. Reverse the listed Stage 1I.1 changes against `2b3ce57c5d5903315c14956cb8764501fb66bd77`. Retain the application data directory and the Stage 1H database and sidecars under `no_backup`. Preserve the historical design references, Stage 1H favorites, Stage 1G playback and metadata, existing secure network paths and any overlapping owner work. Rebuild and run the Stage 1H regression suite from the restored source.

## Release boundaries

The historical API 24–27 BitmapFactory path, older Android versions, physical audio, Bluetooth, unplugged Doze and vendor hardware suspend still require their existing release checks. The recorded HWUI ANR, compiler-shaded Guava, public Radio Browser availability, AAC row automation and earlier Kotlin FIR Lint findings retain their previous dispositions. [Stage 1H release requirements](STAGE-1H.md#remaining-release-requirements)

## Stage verdict

**PASS.** The Desktop source audit, final builds, carried-forward regression suite, controlled playback checks and native captures meet the Stage 1I.1 criteria on the available emulator. Stage 1I.2 can follow owner review for durable preferences.
