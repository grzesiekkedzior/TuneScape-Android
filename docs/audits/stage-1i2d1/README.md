# Stage 1I.2D.1 audit

## Owner reference mapping

The four original PNGs were inspected. They remain documentation assets. The two-screen references establish the terminal, space-age and industrial visual requirements for upcoming stages. Amber shares the Phosphor architecture and palette-independent visual roles.

| Reference | SHA-256 |
|---|---|
| [10-Mini-Player-Enhanced.png](../../design/references/10-Mini-Player-Enhanced.png) | `aa4d6a25b6d2acaaf66bc74eee3a47e0ce94a4cd7f6ab47e7f97184d57b66a62` |
| [11-Theme-Phosphor.png](../../design/references/11-Theme-Phosphor.png) | `765a058286263edeffb07279b11aa545ce033d8b1a434428bf62339e72ffc2d7` |
| [12-Theme-Odyssey.png](../../design/references/12-Theme-Odyssey.png) | `4de7166b01ce134bcfff0db83556d41b61c7cafe1119c6cfb5e3a9e2f1c3c34b` |
| [13-Theme-Last-Signal.png](../../design/references/13-Theme-Last-Signal.png) | `0204a6b161bb6e9763c2856f81adcd4c7e2e9774f0a00f28abbd898d3ff13d14` |

The baseline is the clean accepted commit `78d6991`, with 293 JVM and 170 regular Android cases plus 14 opt-ins. Earlier Stage 1I.1, 1I.2, 1I.2B, 1I.2C, 1I.3 and 1I.4A.3 reports, the README, architecture documentation and UI design specification informed the scope. A separate roadmap file was absent from the repository. The latest owner instruction authorizes the next stage on the accepted commit.

## Visual roles and component integration

| Roles | Consumers |
|---|---|
| Screen, header, section and detail frame | App shell, top wordmark, section headings and nested detail / Now Playing header |
| Search, pill, directory row and directory index | Search input, Discover categories, tags and subgenres, country and tag rows, country index preview |
| Station row, artwork, large artwork and genre tile | Shared Discover/Search/Favorites station item, small and expanded logo/fallback, genre tile |
| Icon, playback, primary playback, Stop and Favorite button | Existing `IconAction` shared transport, favorites and generic action controls |
| Navigation and item, Mini Player, Now Playing frame | Existing navigation and player layouts |
| Settings row, theme option and state panel | Appearance and interaction options, artwork settings, loading, empty and error states, pagination footer |

The role-specific frames use the existing semantic fill and ink values. Static textures are optional draw callbacks with bounded shape clipping and no frame clock or I/O. Future texture or illustration implementations can use original vector drawing or a bounded local bitmap prepared off the main thread. Fallback artwork is decorative and uses the existing tile's accessibility boundary. The theme can substitute local icon paths without modifying accessibility labels or callbacks. Font and shape customization is independent of the existing viewport dimensions and touch targets. Material shapes and native interaction states remain available for the components that already use Material 3.

The phase supplied to waveform drawing is produced by the same Stage 1I.2C lifecycle implementation. No theme-specific coroutine, visibility policy or audio signal capture is needed. Default drawings use the previous bar counts, amplitudes, color roles and frame pacing. The `StationTapSlop` gesture node and its native click paths remain intact.

## Licensing and future asset provenance

All three font candidates have SIL Open Font License 1.1 source records in the Google Fonts distribution. These were checked as documentation only. The actual font binaries and their license texts will need to be selected and inventoried in the stage that bundles them. External font files retain the OFL and their applicable attribution, including reserved font name restrictions. The application remains GPL-3.0-only.

| Candidate | Verified license and source location | Required future follow-up |
|---|---|---|
| VT323 | [OFL record](https://github.com/google/fonts/blob/main/ofl/vt323/OFL.txt), [metadata](https://github.com/google/fonts/blob/main/ofl/vt323/METADATA.pb), [source project](https://github.com/phoikoi/VT323), source revision `9bd4b3f69887fd960d51d07602db60a28a789145` | Inventory exact binary and notice from the 2011 VT323 project authors. Verify actual glyph coverage, including Polish text. |
| Orbitron | [OFL record](https://github.com/google/fonts/blob/main/ofl/orbitron/OFL.txt), [metadata](https://github.com/google/fonts/blob/main/ofl/orbitron/METADATA.pb), [variable-font source](https://github.com/googlefonts/orbitron-vf), source revision `f16482824e0ce4d008dee59b9b632e9ce9663359` | Respect the reserved name Orbitron and the 2018 project-author notice. Its listed Latin subset does not establish full international coverage. Test platform fallback and Polish characters before distribution. |
| Black Ops One | [OFL record](https://github.com/google/fonts/blob/main/ofl/blackopsone/OFL.txt), [metadata](https://github.com/google/fonts/blob/main/ofl/blackopsone/METADATA.pb), [source project](https://github.com/SorkinType/Black-Ops), source revision `c955bed3517ad3d8606a8b0105d27538309fb70d` | The OFL file identifies the 2022 Black-Ops project authors, while distribution metadata uses the unrelated PinyonScript project name. Reconcile the binary metadata, copyright notice and source before inclusion. |

The exact pinned upstream license URLs were unavailable in the web verification session. The distribution OFL files, metadata and source repository license declarations were accessible. No candidate font is bundled by this stage. No final legal clearance of the proposed theme names is asserted.

For subsequent asset integration, retain an inventory with one row per resource. These are the fields to complete against the actual artifact before admitting it to the APK.

| Asset category | Source path/URL and revision | Creator / rights and license record | Resource and SHA-256 | Modification history |
|---|---|---|---|---|
| Font files | Exact upstream source and binary origin | OFL file, copyright and reserved names | Future font resource, size and digest | Original or documented changes |
| License text and copyright notices | Pinned upstream notice | Applicable font or asset owner | Notice path and digest | Record any formatting-only changes |
| Original icon paths / sources | TuneScape source revision | Author and GPL-compatible license | Editable source and compiled resource digest | Initial creation and revisions |
| Generated illustrations | Original prompt/source and generation record | Authoring and provenance record | Local resource and digest | Generation and subsequent edits |
| Original textures | Author and source file | Applicable permissive or project license | Local resource, dimensions and digest | Creation/processing record |

Reference PNGs are owner-provided design evidence and are not runtime resources. Final font glyph fallback, artwork and texture loading must be validated in their resource integration stage. No third-party game assets, logos or proprietary resources are planned here.

## Native visual comparison

The existing controlled theme-stress fixture captured Discover (including Mini Player), Favorites, Now Playing and Settings for all nine effective palettes, plus landscape and large-font Now Playing. The stage captured 38 pairs on the same API 37 emulator, with the same station fixtures, rendered continuous audio, metadata, Favorites, resolution and font configuration. System animation scales were zero for the final paired captures and restored afterward. The waveform retained its deterministic static phase because this setting disables animation. Live waveform behavior is checked separately by the regular Mini Player and Now Playing lifecycle tests.

The initial 36 portrait pairs had exactly equal app-content pixels. Two initial viewport-change screenshots caught compositor rotation transitions, which produced substantial visual mismatch. The same opt-in was strengthened to wait for the full player and a settled compositor after a configuration change. It was executed with the same instrumentation APK against both production APKs. All 38 final pairs have zero differing pixels in the application-content crop (the 80-pixel top and bottom system-bar regions are excluded). Full-frame differences are at most 1,095 pixels in the excluded regions, including the clock. The native captures are unedited. The production layouts, system font styling, palette, component boundaries and static waveform are visually equivalent under these measured conditions. The regular configuration and system-bar tests complement this comparison.

| Effective appearance | Before | After |
|---|---|---|
| System light | [Discover](screenshots/baseline/system-light/01-discover.png) | [Discover](screenshots/updated/system-light/01-discover.png) |
| System dark | [Discover](screenshots/baseline/system-dark/01-discover.png) | [Discover](screenshots/updated/system-dark/01-discover.png) |
| Dark | [Discover](screenshots/baseline/dark/01-discover.png) | [Discover](screenshots/updated/dark/01-discover.png) |
| Classic | [Discover](screenshots/baseline/classic/01-discover.png) | [Discover](screenshots/updated/classic/01-discover.png) |
| Cyberpunk | [Discover](screenshots/baseline/cyberpunk/01-discover.png) | [Discover](screenshots/updated/cyberpunk/01-discover.png) |
| Nordic | [Discover](screenshots/baseline/nordic/01-discover.png) | [Discover](screenshots/updated/nordic/01-discover.png) |
| Graphite | [Discover](screenshots/baseline/graphite/01-discover.png) | [Discover](screenshots/updated/graphite/01-discover.png) |
| Ivory | [Discover](screenshots/baseline/ivory/01-discover.png) | [Discover](screenshots/updated/ivory/01-discover.png) |
| Obsidian | [Discover](screenshots/baseline/obsidian/01-discover.png) | [Discover](screenshots/updated/obsidian/01-discover.png) |
| Landscape | [Now Playing](screenshots/baseline/states/landscape-now-playing.png) | [Now Playing](screenshots/updated/states/landscape-now-playing.png) |
| 135% font scale | [Now Playing](screenshots/baseline/states/large-font-now-playing.png) | [Now Playing](screenshots/updated/states/large-font-now-playing.png) |

Additional paired Favorites, Now Playing and Settings captures for every palette are indexed in [visual-comparison.tsv](visual-comparison.tsv).

## Performance and ownership observations

The existing StationScroll probe used a 200-station list with artwork disabled, a controlled live progressive stream, one playback owner, and an animated Mini Player. Each paired attempt contains three turning and three vertical swipes per interaction mode. All 36 swipes in each revision across the three attempts moved the list, with no dropped FrameMetrics samples. The initial comparison showed substantial emulator variability, including a cold baseline. A repeat overlapped the visual file comparison, and the final pair ran updated first and baseline second without concurrent builds or image comparison. The following table reports the final pair. [Android FrameMetrics](https://developer.android.com/reference/android/view/FrameMetrics)

| Interaction | Path | Jank % before → after | p50 ms | p95 ms | p99 ms | Row commits before → after |
|---|---|---:|---:|---:|---:|---:|
| Play button only | Turning | 66.67 → 64.49 | 41.16 → 39.00 | 68.88 → 68.35 | 84.71 → 69.10 | 42 → 42 |
| Play button only | Vertical | 70.59 → 63.72 | 50.72 → 51.51 | 70.47 → 84.76 | 84.95 → 100.73 | 45 → 53 |
| Whole row | Turning | 64.55 → 51.15 | 42.34 → 48.83 | 67.48 → 68.45 | 68.68 → 71.80 | 44 → 51 |
| Whole row | Vertical | 64.04 → 46.62 | 47.72 → 51.13 | 68.51 → 69.84 | 118.57 → 117.90 | 45 → 55 |

| Interaction | CPU ms before → after | Wall ms before → after | PSS KiB before → after | Threads before → after | FDs before → after |
|---|---:|---:|---:|---:|---:|
| Play button only | 10,143 → 10,559 | 9,634 → 9,561 | 163,475 → 163,680 | 54 → 55 | 206 → 209 |
| Whole row | 9,638 → 10,771 | 9,558 → 9,502 | 174,750 → 175,794 | 54 → 55 | 206 → 208 |

The final pair has lower missed-deadline fractions. The Play-button-only vertical p95 rose by about 14 ms and the process CPU rose by about 4% (Play button only) and 12% (Whole row). Row commits count instrumented rows entering or updating in the viewport, and are affected by the distance scrolled. These software-rendered Debug samples have limited applicability to device-wide frame pacing and energy use. The gesture correction remained effective throughout. The standard visual specification is shared and the component draw phase remains local. Physical-device long-session performance is still an owner verification item.

The final 24-selection stress runs took 49.478 s before and 50.173 s after, including navigation, captures, configuration changes and Stop. The second and third eight-selection cycles (without the palette captures) took 6.561 and 6.069 s before and 6.692 and 6.398 s after. Both retained one engine, one active stream, one request, two catalog calls, two artwork requests, one SQLite handle, the selection revision, Favorites order and bytes, and observed advancing rendered audio. Final PSS was 164,875 → 164,949 KiB and no theme-attributed main-looper disk I/O was observed.

All measured attempts are recorded in [initial frames](frame-runs-initial.tsv), [initial aggregate](frame-summary-initial.tsv), [initial resources](resources-initial.tsv), [repeat frames](frame-runs-repeat.tsv), [repeat aggregate](frame-summary-repeat.tsv), [repeat resources](resources-repeat.tsv), [final frames](frame-runs.tsv), [final aggregate](frame-summary.tsv), [final resources](resources.tsv), and [theme switching samples](theme-switch-samples.tsv).

## Focused regression

`ThemePalettesTest.specificationsReuseApprovedVisualRolesAndOnlySystemChangesWithNightMode` verifies cached specification identity, stable colors and visuals, System configuration behavior and matching system-bar and waveform ink. `MiniPlayerAndroidTest.customVisualRolesReachSharedComponentsWithoutChangingTransportOrExpansion` uses a test-only specification with a changed font role, chamfer, outline, static decoration, fallback, icon path and waveform draw function. The actual native panel is inspected for the custom pixels and geometry. Independent transport and the accessible expansion action are invoked on the same components. The fixture uses no new asset file. The four focused Mini Player methods passed together in 37.014 s.

Both repeat theme stress runs passed, including repeated selection, the Favorites/database invariants, configuration recreation and actual audio output. The original Stage 1I.2C lifecycle and gesture tests remain in the regular suite.

## Build and package audit

The clean offline command sequence (`clean` followed by `assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug assembleRelease bundleRelease`) succeeded, with all 294 JVM cases and the complete 293-case baseline. The independent clean online invocation generated Debug, Android test APK, Release APK/AAB, R8 and Lint results. It exited 1 because the existing `CatalogSocketCancellationTest.cachedDiscoveryExpiresAndEmptyOrTimedOutDiscoveryNeverConnects` reported a discovery failure during the 160 ms fixture deadline under concurrent execution. A separate complete online JVM run without a competing build or connected test passed all 294 cases (28 s). The first result is retained in the audit. No test assertion or catalog code was changed.

The clean offline and online package hashes match exactly. The Debug APK used for the visual and performance measurements and the APK installed by the connected Gradle task also have the same digest (`7da877d6ee681bdb06293a5a9ee07350f3554219aba522c373697a2547901806`). Lint completed in both modes with zero errors and the same warning inventories as the accepted baseline (16 offline and 24 online). The separate `:app:auditResolved` completed and all 21 baseline dependency graph and artifact inventory files are byte-identical. Merged Debug and Release manifests and `aapt2 dump permissions` results are identical to the accepted baseline.

| Package | Stage 1I.2C lifecycle baseline (bytes) | Stage 1I.2D.1 (bytes) | Difference (bytes) |
|---|---:|---:|---:|
| Debug APK | 17,089,128 | 17,138,280 | +49,152 |
| Unsigned Release APK | 4,398,565 | 4,414,957 | +16,392 |
| Release AAB | 7,489,974 | 7,513,841 | +23,867 |

ZIP checks passed for the three artifacts. Native library and license/notice entries match. Release service descriptor names changed under R8, and mapping inspection confirms that both original service identities and implementations are unchanged (`CoroutineExceptionHandler` with `AndroidExceptionPreHandler`, and `AndroidDispatcherFactory`). The mapping contains the new Compose theme implementation. No font files, textures or special-theme resources appear in the APK. The reference images remain in the documentation. The version control metadata reflects the committed Stage 1I.2C starting revision. No toolchain or dependency version, manifest permission, application ID or third-party license inventory changed. See [build-validation.txt](build-validation.txt).

## Connected regression attempts

The first full Android invocation ran concurrently with the clean build audit. It ended prematurely after 69 XML entries, including the synthetic runner failure. Android reported `ForegroundServiceDidNotStartInTimeException` in the existing explicit-play case immediately following the station-fling case. The serial full repeat on the same APK passed both station-fling and explicit-play cases. The original process crash remains recorded. Production playback code and service configuration are identical to the accepted baseline.

During the serial repeat, the existing Favorites playback case stopped making progress for over two minutes while the foreground Now Playing screen remained visible with active audio. Temporarily setting the isolated emulator's animation scale to zero allowed the previously stalled case to complete, after which the original default setting was immediately restored. The behavior was consistent with the historical global-main-queue-idleness issue in `ActivityScenario.recreate()` while a waveform runs. The test-only correction reuses the established recreation helper from `CatalogPlaybackAndroidTest` and waits for a new resumed Activity with a bounded timeout. The previous Favorites assertion sequence remains intact. The helper is shared by the affected test cases.

Later the existing Discover Popular recreation case similarly waited with a visible loading spinner. Temporary suspension of animations allowed it to complete. Its original assertions and source were retained, and the original animation setting was immediately restored. The serial full Gradle invocation then finished successfully in 15m 21s with 185 discovered cases, 171 regular passes, 14 expected opt-in skips and zero failures or errors. The two diagnostic interruptions are retained in this report.

The final instrumentation APK and Lint were rebuilt after extracting the recreation helper. The final incremental Lint report shows zero errors and the same 24 warnings from the previous online inventory. On the same production APK and with normal animation enabled, the Favorites case passed in 11.146 s, the unchanged Discover Popular case passed in 8.674 s, and the Now Playing metadata/recreation case passed in 25.394 s. These isolated reruns complete normal-motion verification of the cases affected by the temporary diagnostics.

The strict Stage 1I.2C unlock regression also passed on the final APK in 31.929 s. Its log confirmed all five locked-to-unlocked, resumed and focused transitions, including the paused cycle, while the existing playback and waveform assertions held. The emulator's previous lockscreen and animator-duration settings were restored. The final per-case inventory contains all 170 baseline regular cases, one new regular case, and the 14 baseline expected opt-in skips, with 171 regular passes and zero unresolved cases. The theme-stress opt-in was exercised separately. [Android case inventory](android-results.tsv)

## Limitations and owner verification

The upcoming themes require their individual approved production definitions, font family integration and local artwork/texture provenance checks. Validate Polish and multilingual glyphs, font scale, contrast, TalkBack, device-specific system bars, fallback and native playback gestures when those definitions are introduced. The current stage's captures and performance evidence come from the API 37 software-rendered emulator. Physical-device visual and sustained frame-pacing acceptance remain open. Historical physical audio, Bluetooth, unplugged Doze, vendor suspend and older platform release checks remain in force.

## Safe rollback

Preserve the Stage 1I.2D.1 diff and its audit files. Compare the changed-file inventory with `78d6991` and reverse only this stage's source and documentation changes after reviewing overlapping owner work. Retain all owner reference PNGs and earlier stage evidence. The theme ID and data formats are unchanged, so the existing private settings, Favorites database, cache and app data remain compatible. Rebuild and rerun the previous theme, waveform lifecycle, gesture and playback regressions using the same application identity and signing configuration.

The complete stage [changed-file inventory](changed-files.txt) includes the source, test, visual comparison and validation deliverables. The four approved design references remain byte-identical.
