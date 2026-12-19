# Stage 1I.2D.4 audit — Last Signal

## Baseline and visual authority

The implementation started from the clean accepted commit `11e71f8` on
`feature/architecture-foundation`. Stage 1I.2D.1 established 294 JVM cases, 171
regular Android cases, 14 opt-ins, eight theme choices and nine effective palettes.
The owner provided [13-Theme-Last-Signal.png](../../design/references/13-Theme-Last-Signal.png)
(SHA-256 `0204a6b161bb6e9763c2856f81adcd4c7e2e9774f0a00f28abbd898d3ff13d14`).
The reference was inspected and remains an unchanged design document.

## Final visual specification

| Semantic color | Hex |
|---|---|
| Background | `#141612` |
| Raised plate / header / Mini Player | `#292D23` |
| Navigation base | `#1E2119` |
| Normal text and wordmark | `#D9C69E` |
| Secondary text | `#B4B694` |
| Divider and ordinary frame | `#77775C` |
| Hover / selected station | `#36392D` / `#34382A` |
| Active station metadata | `#C1C1A0` |
| Active tab, action, signal and focus | `#E3AC56` |
| Selected tab ink and indicator | `#191B13` |
| Selected navigation surface / outline | `#47382A` / `#B78050` |
| Mini / inactive navigation metadata | `#C4B994` |
| Play button role / primary glyph | `#6D7053` / `#F4E0B8` |
| Industrial control surface / Favorite surface | `#363B2B` / `#20231B` |
| Disabled / disabled on accent | `#96967E` / `#F0E0BD` |
| Pressed ink / selected text background | `#F9E5BB` / `#4A4430` |
| Error text | `#FFA38B` |

Last Signal uses the shared theme registry and a single immutable visual specification.
The new semantic role defaults preserve all existing palettes. The local Black Ops One
stencil font supplies the 38 sp uppercase wordmark, headings, category labels, prominent
player title and navigation. The complementary platform sans-serif provides bold 17 sp
station titles and readable metadata. The baseline font-size scaling and long-name
layout are retained. Accessible labels retain their original case when display labels
are uppercase. Native fallback supports Unicode scripts outside the local font's cmap.

The original 24-unit icon outlines are parsed lazily and cached. The antenna Discover
symbol, gear, angular heart, play, pause, stop, search, back, forward, chevron and header
signal use the shared icon component. Interactive bounds and callbacks are shared, with
inset industrial decoration applied inside the small touch target. The central 82 dp
transport has a chamfered reinforced frame, dual copper edging and rivets. The regular
playback and Favorite geometry retains the 48 dp target. Focus uses a clear contrasting
border and native ripple indication and disabled ink.

The deterministic metal texture uses cached native paths, a restrained gradient, edge
scratches and patina, rivets and three small warning marks in the header. Each treatment
has a bounded 12-size prepared drawing cache. One drawing has at most 460 grain marks,
55 edge segments, 55 patina marks, four rivets and three header warning marks.
No texture bitmap or animated noise is allocated. The shared waveform phase and
lifecycle gate drive a bottom-aligned amber bar meter in both players.

The local 512 × 512 receiver artwork uses one background-decoded bounded bitmap when
first needed, and preserves a real station logo if it is available. The ThemeSpecification
changes neither the catalog nor playback or Favorites ownership.

## Native evidence and direct reference comparison

The following captures are unedited native Android screenshots from the same API 37
emulator, 1080 × 2400 pixels, 420 dpi, controlled catalog and original broadcast-tower
fixture artwork. An actual controlled MP3 stream rendered during the playback captures.
The expanded local receiver is the original generated illustration, with its source and
license recorded in the [asset inventory](../../design/assets/last-signal/README.md).

| Required surface | Native capture |
|---|---|
| Discover / Popular | [01 Popular](screenshots/01-popular.png) |
| Countries | [02 Countries](screenshots/02-countries.png) |
| Country station results | [03 Country results](screenshots/03-country-results.png) |
| Genres | [04 Genres](screenshots/04-genres.png) |
| Subgenres | [04b Subgenres](screenshots/04b-subgenres.png) |
| Search | [05 Search](screenshots/05-search.png) |
| Favorites | [06 Favorites](screenshots/06-favorites.png) |
| Mini Player playing | [07 Playing](screenshots/07-mini-playing.png) |
| Mini Player paused | [08 Paused](screenshots/08-mini-paused.png) |
| Expanded player / station artwork | [09 Fixture logo](screenshots/09-now-playing-fixture.png) |
| Expanded player / original illustration | [10 Receiver fallback](screenshots/10-now-playing-fallback.png) |
| Artwork preference disabled | [10b Initials](screenshots/10b-artwork-disabled.png) |
| Settings | [11 Settings](screenshots/11-settings.png) |
| Theme chooser | [12 Theme chooser](screenshots/12-theme-chooser.png) |
| Controlled HTTP 503 catalog error | [13 Error](screenshots/13-error.png) |
| 140% enlarged system font | [14 Large font](screenshots/14-large-font.png) |
| Landscape | [15 Landscape](screenshots/15-landscape.png) |

The [owner's reference](../../design/references/13-Theme-Last-Signal.png) and
[native Mini Player](screenshots/07-mini-playing.png) both use the prominent stencil
wordmark, angular amber signal, olive/charcoal panels, metallic chamfers and rivets,
amber selected tab, framed independent controls and industrial three-destination navigation.
The [native expanded player](screenshots/10-now-playing-fallback.png) echoes the original
receiver in an industrial bunker, the copper artwork frame, stencil title, vertically
oriented amber signal bars and the reinforced central transport.

Intentional visual adjustments preserve the production interface and its real information.

- Native status/navigation bars and actual Android insets replace the illustrative phone frame.
- The production application preserves the labeled Popular section, station tags, actual
  playback status, real catalog/decoder/ICY metadata, and established navigation origin.
  The reference's illustrative station logos and track are replaced by original controlled
  fixtures. No diagnostic values, fictional frequencies, or simulated progress are introduced.
- Black Ops One is the approved freely licensed stencil family. The title and tab glyphs
  consequently have its actual stencil proportions. A readable sans-serif is used for
  row names and smaller labels, including actual Polish and Japanese fixture text.
- The shared Now Playing detail header retains its preceding Back control and title.
  The artwork has an adaptive maximum of 304 dp; the transport controls remain independently
  actionable and anchored. Longer details scroll in the existing viewport. The compact
  landscape form retains the accepted artwork, details and transport arrangement.
- The lighter sand and olive text, restrained static grain and brighter accessible amber
  selection provide readable content on a small phone. The reference's heavy photographic
  rust and dirt have a simplified deterministic native surface treatment, keeping its
  industrial borders, scratches, patina and rivets while limiting graphics work.

The initial capture attempt stalled on global UI idleness while the animated expanded
player was rendering. Another attempt reached the real player and successfully stopped
but the test then expected one engine after deliberately releasing it and starting a new
session. The final test uses bounded screenshot capture and switches to the second
station while preserving the original engine. All 17 captures first completed on the
third execution (38.342 s). A later repetition exposed that the test helper waited for
theme confirmation rather than artwork confirmation. The test now waits for
`pendingArtwork == null` and the desired committed setting. After the subsequent
accessibility correction, the 17 captures and both artwork paths passed on the actual
final APK in 33.779 s. The final configuration captures temporarily use a static
animation phase and the original animation setting is restored.
Normal-motion lock/unlock and waveform rendering have their independent tests.

## Legacy theme comparison and continuity

The final opt-in theme stress case passed in 57.594 s, completing 27 selections (three passes
over all nine choices) and an additional return to Obsidian for the historical viewport
captures. The same controlled audio, metadata, Favorites, artwork and resolution were used
as in Stage 1I.2D.1. The existing 38 before/after content crops (top and bottom 80 system
pixels excluded) are pixel-identical. The app retained exactly one engine, one stream
connection, two catalog requests, two artwork requests, unchanged Favorites ordering and
database bytes, no application-attributed main-looper disk I/O, and continuous rendered
output. All 38 actual new captures are in [legacy-themes](legacy-themes/) with
[the numerical pixel comparison](visual-comparison.tsv).

| Sample | Selections | Rendered output buffers | PSS KiB | Threads | FDs |
|---|---:|---:|---:|---:|---:|
| Before | 0 | 377 | 158,776 | 51 | 203 |
| Cycle 1 | 9 | 1,314 | 167,807 | 52 | 209 |
| Cycle 2 | 18 | 1,614 | 172,186 | 53 | 212 |
| Cycle 3 | 27 | 1,877 | 168,522 | 53 | 204 |
| After orientation and font changes | 27 | 2,040 | 167,185 | 53 | 192 |

The PSS values are whole-process observations including the playback engine, UI,
platform fonts and screenshot activity. They do not isolate an individual object.
The [theme-switch sample ledger](theme-switch-samples.tsv) retains the final
visual run and the durable-settings stress samples.

## Licensing

The original Black Ops One v1.003 file and immutable release record resolve the disputed
2022 metadata by using the earlier Sorkin Type Co distribution. The name table identifies
OFL 1.1 and contains the corresponding reserved names and copyright information, preserved
with the historical OFL file, metadata and FONTLOG. The actual TTF contains all Polish
accented lower- and uppercase letters. The full font package notices are included in
Android assets. See the [third-party license inventory](../../../THIRD_PARTY_LICENSES.md),
[asset inventory](../../design/assets/last-signal/README.md), and
[SIL OFL mobile app guidance](https://openfontlicense.org/ofl-faq/).

The application remains GPL-3.0-only. The implementation uses original project icon and
texture drawings, original generated radio artwork and existing Android/Compose APIs.
No proprietary game graphic, external runtime font request, dependency, build plugin
or permission was introduced. No comprehensive trademark clearance is claimed.

## Performance and regression

### Build, dependency and package validation

The final independent clean online build passed in 2m 25s and the final clean offline build
passed in 2m 56s. Both executed Debug assembly, Android test APK assembly,
`testDebugUnitTest`, `lintDebug`, release assembly, R8 and `bundleRelease`.
All 294 baseline JVM cases are present and 295 cases passed. The new case verifies
the distinct, dark Last Signal visual specification, bounded fallback eligibility
and semantic contrast. The first clean offline invocation also passed but added
one `LocalContextResourcesRead` warning in the new fallback. Using Compose
`LocalResources.current` corrected the warning. The test-only preference-wait
correction and the subsequent production accessibility correction were verified
before the final clean build pair.

The initial development JVM run reported five failures. Eager initialization
of the icon path table invoked an Android graphics stub in pure JVM theme
tests, and the settings round-trip check still expected the old inventory
count. Path parsing is now lazy, and the storage test asserts the complete
ordered inventory plus its final System selection. The final clean builds
retain all 294 baseline cases and pass the new case without suppressions.

The final offline Lint inventory contains the same 16 historical warnings
(`UnusedResources` 7, `CheckResult` 3, `GradleDependency` 2,
`UseKtx` 2, `RedundantLabel` 1 and `InsecureBaseConfiguration` 1).
The online inventory has the same 24 warnings as the baseline, including version
availability checks. No new warning or suppression was introduced by the theme.
Existing build configuration findings and dependency upgrade suggestions remain
subject to the previously accepted security and toolchain policy.

All 21 resolved dependency reports are identical to the accepted baseline.
The final merged debug and release manifests are byte-identical to their
accepted counterparts. Release R8 completes, and the optimized package retains
the exact font, fallback artwork and three OFL attribution assets. The existing
native and license entries remain intact. The binary inspection and SHA-256
results are in [build-validation.txt](build-validation.txt).

| Production package | Accepted bytes | Stage 1I.2D.4 bytes (online and offline) | Increase |
|---|---:|---:|---:|
| Debug APK | 17,138,280 | 17,251,015 | 112,735 (0.66%) |
| Unsigned release APK | 4,414,957 | 4,544,699 | 129,742 (2.94%) |
| Release AAB | 7,513,841 | 7,664,265 | 150,424 (2.00%) |

The final offline and online production APKs and AAB are byte-identical.

### Focused playback and persistence

The dedicated Last Signal progressive/HLS switching and station-fling test passed
in 20.182 s. The large-font test passed in 7.498 s, preserving independent 48 dp
touch targets and Unicode station and stream-title labels at 165% font scale
in the narrower fixture. Initial strict Play-control cases then identified an
accessibility defect in the inset icon frame. The description had the correct
48 dp bounds but appeared on a separate non-clickable node. The correction moves
the decoration into the same shared actionable layout, keeping the inset visual
frame and full outer touch area. The strengthened large-font test passed in
6.937 s and verified direct enabled clickable labels in both player views.
The pagination test passed in 16.006 s, preserving the original active stream
until the explicitly selected next station and canceling the pending switch on Stop.
The focused waveform test passed in 36.387 s, including four wake events during
real progressive audio and one while paused. Every wake observed the keyguard
locked and then an unlocked focused foreground Activity. The test verifies
continued decoder output while the display is off, resumed drawing after unlock,
station switch, Home/return, recreation and Stop.
The paired wake and unlock observations are recorded in
[waveform-lifecycle.tsv](waveform-lifecycle.tsv).

The durable-settings stress case completed 33 selections
with a single settings owner and one write in flight, one active engine,
one stream connection and unchanged catalog, artwork and Favorites ownership.
The before/after process-restart cases persisted the Last Signal identity and
one saved favorite in their own test storage, with distinct PIDs 6131 and 6199
and no automatic playback at restoration. Restoration was repeated after installation
of the final APK and passed in 5.539 s.

### Equivalent-frame performance comparison

The final production and test APKs completed both opt-in StationScroll
measurements on the same API 37 emulator at 60 Hz. Each theme used the same
200-station fixture with a controlled live stream and an active Mini Player.
Each artwork setting and interaction mode received three vertical and three
turning gestures. All 48 gestures moved the list, no FrameMetrics samples were
dropped, no unintended playback actions occurred and the original audio
connection and engine continued through every sample. The detailed frame
durations, grouped percentiles and resource observations are in
[frame-runs.tsv](frame-runs.tsv), [frame-summary.tsv](frame-summary.tsv) and
[resources.tsv](resources.tsv).

| Pooled frame measure | Dark | Last Signal |
|---|---:|---:|
| Gestures / moved | 24 / 24 | 24 / 24 |
| Frames / janky frames | 1,000 / 528 | 854 / 660 |
| Janky frame percentage | 52.80% | 77.28% |
| P50 duration | 50.174 ms | 52.578 ms |
| P95 duration | 84.298 ms | 118.441 ms |
| P99 duration | 123.041 ms | 185.086 ms |
| Total process CPU | 44,933 ms | 50,381 ms |
| Total wall duration | 39,034 ms | 42,761 ms |
| PSS range (four scenario-end samples) | 163,067–182,026 KiB | 165,418–181,375 KiB |

| Artwork | Interaction | Gesture | Jank % Dark / Last Signal | P95 ms Dark / Last Signal | P99 ms Dark / Last Signal |
|---|---|---|---:|---:|---:|
| Disabled | Play button only | Turning | 51.20 / 77.08 | 67.921 / 101.214 | 69.411 / 105.942 |
| Disabled | Play button only | Vertical | 68.37 / 85.56 | 68.979 / 135.813 | 84.582 / 252.172 |
| Enabled | Play button only | Turning | 53.45 / 77.14 | 68.322 / 118.246 | 68.519 / 121.157 |
| Enabled | Play button only | Vertical | 41.48 / 79.41 | 68.803 / 84.521 | 85.468 / 84.883 |
| Disabled | Entire row | Turning | 44.14 / 69.17 | 69.124 / 101.897 | 81.192 / 118.364 |
| Disabled | Entire row | Vertical | 45.26 / 76.52 | 69.572 / 127.893 | 118.689 / 143.147 |
| Enabled | Entire row | Turning | 62.07 / 76.72 | 134.679 / 118.207 | 336.936 / 132.219 |
| Enabled | Entire row | Vertical | 63.28 / 79.09 | 118.235 / 185.086 | 145.024 / 271.608 |

| Artwork | Mode | CPU ms Dark / Last Signal | PSS KiB Dark / Last Signal |
|---|---|---:|---:|
| Disabled | Play button only | 10,148 / 13,321 | 163,067 / 170,367 |
| Disabled | Entire row | 10,655 / 11,754 | 172,887 / 165,418 |
| Enabled | Play button only | 10,334 / 10,653 | 169,296 / 181,375 |
| Enabled | Entire row | 13,796 / 14,653 | 182,026 / 180,064 |

The whole-process native heap samples spanned 21,513,744–27,109,376 bytes for
Dark and 23,009,424–29,469,344 bytes for Last Signal. Java heap samples spanned
23,773,472–35,471,760 and 21,209,424–32,363,104 bytes respectively. These include the
shared player, platform font/cache, Android runtime and artwork and vary with
garbage collection. The per-resource bounds are recorded in the
[asset inventory](../../design/assets/last-signal/README.md): no texture bitmap,
at most 12 cached static geometries per treatment, one 75,224-byte local font,
and at most one 1,048,576-byte decoded fallback pixel buffer. Native font
and path object allocation cannot be isolated by these process-level samples.

**Owner performance review required.** The measured emulator jank percentage
increased by 24.48 percentage points and pooled P95 increased by 34.143 ms.
This is a material frame-time tradeoff with the approved industrial frame and
texture appearance. The process CPU total increased by about 12.1%, while PSS
remained within a comparable range. The measurements confirm functional scrolling
and bounded resource usage. The emulator cannot establish ordinary-phone
smoothness, so a physical-device measurement would clarify the impact.
Owner review of this specific tradeoff is requested.

### Full connected Android regression

The final successful invocation executed
`connectedDebugAndroidTest` against the final Debug and Android test APKs on the
API 37 emulator. Gradle completed in 18m 45s with exit code 0.
The XML report contains 190 cases, 175 passes, 15 expected opt-in skips,
zero failures and zero errors. All 171 accepted regular Android cases are
preserved. Four new regular cases cover Last Signal lock/unlock, progressive
and HLS switching, pagination and independent large-font accessibility.
The new native-evidence case is an opt-in.

The first connected invocation after the interrupted session exited 1
before executing cases because the emulator was offline. The emulator was
restarted using the existing AVD and the entire invocation was repeated after
Android reported completed boot. The successful run included the complete
security, catalog, Favorites, storage, progressive-format, HLS, MediaSession,
gesture, artwork, settings, waveform and UI regression suites. A few
historical search/navigation cases took unusually long, then completed
successfully without changing animation settings or test assertions.

The [per-case Android ledger](android-results.tsv) retains all 185 baseline
case identities, the five additions, connected outcomes and focused attempts.
The focused failures during development are retained in that ledger alongside
the final passing executions. The relevant opt-in cases executed separately
are the final 27-selection visual stress test, the 17-capture Last Signal
scenario, and the isolated settings/Favorites process seed and restoration
checks. Both StationScroll runner probes also passed. The other opt-in cases
remain skipped in the regular connected workflow.

## Assessment and limitations

The implementation and final build, security/regression, packaging,
dependency and licensing checks passed. The required images and evidence are
available for owner visual examination. The measured emulator frame-time
tradeoff remains an explicit owner review item. No physical phone was
connected for this stage. Texture and font native memory are reported through
bounded resource design and process-level measurements; direct per-resource
native allocation attribution was unavailable.

The test emulator was stopped after the evidence was saved. Its original
animation setting and lock-screen setting had been restored, with font scale
1.0 at the end of validation.

The owner may restore the previous appearance through Settings. A future
source rollback can revert the isolated stage changes once committed. An older
build treats the new stored ID through its existing unsupported-identifier
handling; no Favorites, artwork-cache or playback storage schema changed.
The [stage file inventory](changed-files.txt) lists the final working-tree
changes. No Git commit, push, merge, rebase or tag was performed.
