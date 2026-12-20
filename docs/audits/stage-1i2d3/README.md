# Stage 1I.2D.3 audit — Odyssey

## Accepted baseline and visual authority

The clean working tree at `15762ec` on `feature/architecture-foundation` contained
295 passing JVM cases, 175 regular Android cases, 15 opt-ins and nine production
themes with ten effective palettes. The owner-approved
[12-Theme-Odyssey.png](../../design/references/12-Theme-Odyssey.png), SHA-256
`4de7166b01ce134bcfff0db83556d41b61c7cafe1119c6cfb5e3a9e2f1c3c34b`, was inspected
and remains unchanged.

## Final visual specification

| Semantic color | Hex |
|---|---|
| Background | `#090C12` |
| Raised panel / header / Mini Player | `#151C28` |
| Navigation base | `#101823` |
| Normal text and wordmark | `#E6F0FC` |
| Secondary text | `#A1B4C9` |
| Divider and ordinary technical outline | `#597A8D` |
| Hover / selected station | `#1B2935` / `#1C3444` |
| Active station metadata | `#B5CCDB` |
| Active tab, action, signal and focused ink | `#8CE5FF` |
| Selected tab ink and indicator | `#091820` |
| Selected navigation surface / outline | `#1C3B4D` / `#8CE5FF` |
| Mini / inactive navigation metadata | `#B8CCDD` |
| Play button role / primary glyph | `#366577` / `#A0EEFF` |
| Primary transport decorative surface | `#151C28` |
| Disabled / disabled on accent | `#8497AA` / `#E6F0FC` |
| Pressed ink / selected text background | `#E6F0FC` / `#27465A` |
| Error text | `#FF9FA6` |

Original starting background, panel, text and accent values are retained. Secondary
ink and ordinary technical outlines are lightened to satisfy contrast on the dark panel.
The selected control uses dark ink on the bright icy cyan surface. Existing Compose
ripple, focus semantics and system bar appearance remain shared.

The 31 sp uppercase Orbitron wordmark, geometric headings, category controls,
navigation, station titles and prominent playback status supply the retro-space identity.
Ordinary descriptions, technical metadata and long live titles use the platform sans-serif.
The original station names and spoken labels retain Unicode text. The display font is
loaded from unmodified local static files using asynchronous resource loading. Android
fallback handles scripts outside the font cmap. Font scaling and the existing scrollable
Now Playing detail region preserve accessible long content.

The shared geometry adds a cached inset stroke to chamfered panels. Odyssey's frames use
1 dp ordinary strokes, 2 dp primary transport and expanded artwork frames, 4 dp station-row
separation and 5–9 dp cuts. The central 76 dp playback target has a cyan outlined
circle, with smaller circular Favorite and Stop frames. Existing independent touch targets
and station gesture processing are retained. No shader, background texture, animated
background or per-frame path allocation is required. The waveform draws centered cyan bars
using the accepted lifecycle and animation-scale gate in both players.

The [asset inventory](../../design/assets/odyssey/README.md) records the generated original,
runtime WebP, exact pinned font files and packaged notices. The optional expanded fallback
is used only when artwork is enabled and genuine station artwork is unavailable.

## Native evidence and direct reference comparison

The native screenshots use the existing controlled catalog fixtures and original
station tower graphics on the API 37 emulator at 1080 × 2400 pixels, 420 dpi.
The player captures are driven by a controlled MP3 stream with rendered output.

| Surface | Native capture |
|---|---|
| Popular stations | [01 Popular](screenshots/01-popular.png) |
| Countries | [02 Countries](screenshots/02-countries.png) |
| Country station results | [03 Country results](screenshots/03-country-results.png) |
| Genres | [04 Genres](screenshots/04-genres.png) |
| Subgenres | [04b Subgenres](screenshots/04b-subgenres.png) |
| All Tags | [04c All Tags](screenshots/04c-all-tags.png) |
| Tag station results | [04d Tag results](screenshots/04d-tag-results.png) |
| Search | [05 Search](screenshots/05-search.png) |
| Favorites | [06 Favorites](screenshots/06-favorites.png) |
| Mini Player / playing | [07 Playing](screenshots/07-mini-playing.png) |
| Mini Player / paused | [08 Paused](screenshots/08-mini-paused.png) |
| Now Playing / original fixture station logo | [09 Fixture logo](screenshots/09-now-playing-fixture.png) |
| Now Playing / Odyssey fallback | [10 Odyssey fallback](screenshots/10-now-playing-fallback.png) |
| Now Playing / artwork disabled | [10b Initials](screenshots/10b-artwork-disabled.png) |
| Settings | [11 Settings](screenshots/11-settings.png) |
| Theme chooser | [12 Theme chooser](screenshots/12-theme-chooser.png) |
| Directory HTTP 503 | [13 Error](screenshots/13-error.png) |
| Font scale 1.4 | [14 Large font](screenshots/14-large-font.png) |
| Landscape | [15 Landscape](screenshots/15-landscape.png) |

The reference and native Discover/player captures were compared side by side.

| Approved reference feature | Native implementation |
|---|---|
| Wide geometric wordmark and signal | Uppercase local Orbitron with original cyan bar icon inside a chamfered header |
| Angular search, tabs and row plates | Thin native cyan or blue-gray strokes, individual chamfered row frames and selected cyan category surface |
| Station names and compact technical descriptions | Geometric station titles, readable platform metadata and genuine station artwork or initials |
| Framed Mini Player and narrow cyan waveform | Existing independent 48 dp controls, cyan frame, expansion chevron and centered activity bars |
| Space receiver within square artwork frame | Original bounded 512 × 512 receiver illustration with cyan geometry |
| Prominent central circular control and side actions | 76 dp cyan transport target with circular Favorite and Stop frames |
| LIVE badge and technical information | Framed actual playback status, real catalog/decoder/ICY metadata and existing scrollable detail region |
| Angular bottom navigation | Shared navigation structure, chamfered cyan frame, selected dark teal plate and geometric labels |

Intentional native adjustments retain the established Compact Professional layout and
Android system insets. The tabs have small gaps rather than interlocking polygons.
Station names retain their recorded casing and existing tags, codecs and bitrates.
Now Playing includes its existing independently accessible back header and anchors
the transport row while surplus space and details adapt to the viewport. The full
player displays the actual status string LIVE RADIO and the active route is reflected
in bottom navigation. The illustration is original and the station name is displayed
as separate accessible text. The mockup's sample station identities and simulated data
are replaced by controlled fixture records with genuine rendered playback evidence.

The screenshot review identified a Mini Player span family inheritance issue and an
error frame with insufficient internal margin. The local span now explicitly uses
platform sans-serif for the long live title. Odyssey's state panel includes an 8 dp
content inset to keep text, indicators and actions away from the border.

### Compatibility with all previously accepted themes

The accepted Last Signal production and test APKs were reinstalled and the
existing opt-in visual stress case was run with fixed animation scales, passing
27 selections in 53.249 s. All 38 freshly captured historical surfaces matched
the app-content pixels in the previously accepted
[legacy screenshots](../stage-1i2d4/legacy-themes/). Four additional native
Last Signal surfaces are saved in [legacy-baseline/last_signal](legacy-baseline/last_signal/).
The [historical comparison](baseline-historical-comparison.txt) records zero
content pixel differences for each of the 38 earlier captures.

The same opt-in case then passed on the final Odyssey APK in 58.392 s. It
completed 30 selections across all ten theme choices while continuing the
original controlled stream. All 42 comparison pairs have zero differing
application-content pixels, including Last Signal, System light and dark,
and the historical Obsidian landscape and enlarged-font states.
The [comparison inventory](visual-comparison.tsv) includes dimensions, full-image
difference counts, content differences and SHA-256 values for both sides. The
new unchanged-theme captures are in [legacy-themes](legacy-themes/). For the
content comparison, 80 native pixels at each top and bottom edge were excluded
to account for system status/gesture bars and changing system time.

The stress case retained one engine, one active stream, one connection,
two catalog requests, two artwork requests and one storage handle throughout
all 30 changes, Activity recreation and the orientation and font changes.
Rendered output increased from 377 to 2,148. PSS ranged between 160,073 and
170,831 KiB across five samples and ended at 168,810 KiB. File descriptors
changed from 205 to 191, with a peak of 208; threads started and ended at 51
with a peak of 52. The test verifies unchanged Favorites storage, equal
catalog and artwork requests, unchanged playback revision, notification continuity,
no app-attributed main-looper disk I/O, and session cleanup after Stop.

## Build, package and licensing evidence

The final clean offline build passed in 1m 53s, and the independent final clean
online build passed in 2m 32s. Both executed `assembleDebug`,
`assembleDebugAndroidTest`, `testDebugUnitTest`, `lintDebug`, `assembleRelease`
and `bundleRelease` with exit code 0. Both JVM XML inventories contain 296 passes,
zero failures, zero errors and zero skips. All 295 baseline case identities are
present and one Odyssey visual-role and contrast case is added.

Offline Lint reports the same 16 historical warnings (3 CheckResult, 1
RedundantLabel, 2 GradleDependency, 1 InsecureBaseConfiguration, 7 UnusedResources,
2 UseKtx). Online Lint reports the same 24 warning inventory as the accepted Last
Signal online build, including the version-availability warnings. Both have zero
errors. No warning suppression, toolchain or dependency version adjustment was applied.

All 21 resolved dependency graph files are byte-identical to the accepted baseline.
The Debug and Release merged manifests are also byte-identical. The dependency
audit exited 0. R8 produced a 44,356,513-byte mapping containing OdysseyTheme.

| Output | Accepted Last Signal (bytes) | Odyssey (bytes) | Delta |
|---|---:|---:|---:|
| Debug APK | 17,251,015 | 17,356,393 | +105,378 |
| Release unsigned APK | 4,544,699 | 4,633,371 | +88,672 |
| Release AAB | 7,664,265 | 7,754,800 | +90,535 |

Each final offline artifact is byte-identical to its online counterpart. ZIP
integrity checks passed for all six packages. Every original native library and
packaged license or notice entry retains its previous CRC and size. The only added
license entries are Orbitron's original OFL, AUTHORS and CONTRIBUTORS. All six
new local resource/notice hashes match their exact source binaries in Debug,
minified Release and the AAB. The project still uses GPL-3.0-only with the
unmodified bundled fonts under their original OFL 1.1 terms. The package inspection
also confirms that the Android test HLS fixtures remain absent from production archives.

See [build-validation.txt](build-validation.txt) for actual counts, artifact hashes,
package entry paths, manifest and dependency comparisons, and the source asset hashes.

## Android regression and performance evidence

### Focused device executions

The final Debug APK (SHA-256 recorded in the build audit) and Android test APK
were installed on the API 37 emulator. All eight final focused invocations passed.

| Focused case | Time | Result |
|---|---:|---|
| Native Odyssey evidence, catalog, transport and both artwork paths | 30.814 s | Pass |
| Mini and full waveform through real keyguard lock/unlock | 28.574 s | Pass |
| Progressive/HLS audio, theme changes and station flings | 21.171 s | Pass |
| Pagination, selection and Stop retirement | 14.060 s | Pass |
| International labels and independent large-font controls | 5.148 s | Pass |
| Durable rapid theme changes and shared state ownership | 29.047 s | Pass |
| Persistent theme and Favorites seed | 3.803 s | Pass |
| Persistent theme and Favorites restore in new process | 3.296 s | Pass |

The keyguard test observed four locked/woken cycles during continuing playback
and a fifth while paused. Each returned to the foreground with the expected
playback state. The accepted test also exercises Home, activity recreation and
the transport lifecycle. Both the progressive and HLS fixture streams rendered
output while changing themes and scrolling; the original owner/selection and
expected network requests were verified.

The final settings stress case applied 34 selections, with one settings owner,
one active writer and one maximum queued write. It recorded one playback engine,
one active stream, one connection, one storage handle, one catalog request and two
artwork requests before and after the changes. Rendered output increased from
397 to 986. PSS fell from 164,197 to 161,801 KiB, file descriptors changed from
204 to 205, and threads remained at 52. Favorites identity and bytes, stream revision,
artwork admission, and actual continued playback are asserted by the test.
The host-controlled restart verified Odyssey with one saved favorite under distinct
process IDs 8631 and 8700. The isolated test preference was freshly seeded.
The [theme device evidence](theme-device-evidence.txt) records the focused and
visual-stress case events, keyguard observations and sampled resource counters.

The initial focused suite before the two visual refinements completed all eight
invocations. During the second, intermediate suite, the settings stress case
timed out while awaiting the initial live title in Dark, before theme switching,
while the host was compiling Release. The seven other intermediate invocations
passed. The final focused case was repeated after builds finished and passed
without changing its assertions. All attempts are retained in the Android case
inventory, including the intermediate timeout.

### Equivalent-frame performance comparison

The final production and test APKs completed both opt-in StationScroll
measurements on the same API 37 emulator at 60 Hz. Dark was measured first,
followed by Odyssey, with the same 200-station list and controlled live stream.
Each artwork setting and interaction mode received three vertical and three
turning gestures with the Mini Player active. All 48 gestures moved the list,
no FrameMetrics samples were dropped, no unintended playback actions occurred
and the original stream and engine continued through every sample.
See [frame-runs.tsv](frame-runs.tsv), [frame-summary.tsv](frame-summary.tsv)
and [resources.tsv](resources.tsv) for raw durations and grouped evidence.

| Pooled frame measure | Dark | Odyssey |
|---|---:|---:|
| Gestures / moved | 24 / 24 | 24 / 24 |
| Frames / janky frames | 1,092 / 483 | 1,022 / 515 |
| Janky frame percentage | 44.23% | 50.39% |
| P50 duration | 50.668 ms | 50.502 ms |
| P95 duration | 68.407 ms | 68.092 ms |
| P99 duration | 84.887 ms | 84.773 ms |
| Total process CPU | 38,305 ms | 36,520 ms |
| Total wall duration | 37,177 ms | 36,932 ms |
| PSS range (four scenario-end samples) | 161,915–182,524 KiB | 162,250–185,575 KiB |

| Artwork | Interaction | Gesture | Jank % Dark / Odyssey | P95 ms Dark / Odyssey | P99 ms Dark / Odyssey |
|---|---|---|---:|---:|---:|
| Disabled | Play button only | Turning | 47.97 / 63.06 | 67.688 / 67.836 | 68.493 / 83.975 |
| Disabled | Play button only | Vertical | 47.20 / 67.59 | 68.324 / 83.958 | 81.383 / 84.773 |
| Enabled | Play button only | Turning | 43.61 / 42.75 | 68.007 / 67.940 | 68.553 / 68.047 |
| Enabled | Play button only | Vertical | 45.38 / 55.65 | 68.235 / 67.459 | 82.682 / 67.846 |
| Disabled | Entire row | Turning | 39.22 / 44.93 | 67.191 / 67.920 | 69.036 / 83.946 |
| Disabled | Entire row | Vertical | 37.50 / 53.38 | 68.946 / 84.209 | 117.058 / 119.249 |
| Enabled | Entire row | Turning | 46.38 / 42.25 | 81.664 / 68.227 | 133.950 / 84.410 |
| Enabled | Entire row | Vertical | 48.55 / 40.97 | 68.407 / 67.958 | 69.283 / 68.587 |

| Artwork | Mode | CPU ms Dark / Odyssey | PSS KiB Dark / Odyssey |
|---|---|---:|---:|
| Disabled | Play button only | 9,426 / 9,238 | 161,915 / 162,250 |
| Disabled | Entire row | 9,822 / 9,198 | 172,273 / 170,471 |
| Enabled | Play button only | 9,348 / 8,533 | 168,106 / 185,575 |
| Enabled | Entire row | 9,709 / 9,551 | 182,524 / 176,349 |

Whole-process native heap samples spanned 20,967,680–27,137,280 bytes for Dark
and 21,593,936–28,942,912 bytes for Odyssey. Java heap samples spanned
22,663,456–35,598,704 and 22,159,648–38,269,440 bytes respectively. These
include the shared playback engine, platform font/cache, Android runtime and
artwork, with garbage-collection variation. Thread counts were 54–58 for both.
Artwork admission peaked at four requests with artwork enabled, and no active
artwork workers remained after the scenarios. Disabled artwork produced zero
artwork requests. Both themes retained one playback owner, one request and one
active call. Rendered output increased throughout each scenario.

**Owner performance review requested.** Odyssey's pooled jank percentage was
6.16 percentage points higher than Dark in this run. The largest scenario-level
increase was 20.39 points for vertical gestures with artwork disabled and only
the playback button active. Pooled P95 was 0.315 ms lower, P99 was 0.114 ms lower,
and measured process CPU was about 4.7% lower. PSS ranges were comparable,
with the Odyssey peak 3,051 KiB higher. The previous Last Signal observation
was a 24.48-point jank increase and a 34.143 ms P95 increase against its own
Dark run. The current comparison uses a fresh Dark measurement, so those
historical results are contextual. Native static frames avoid texture work
and the measurements establish preserved scrolling and bounded resources.
Owner physical-device review should evaluate the remaining jank differences
on the intended hardware.

### Full connected Android regression

The full `connectedDebugAndroidTest` invocation on the final APK took 17m 54s
and exited 1. Its XML contains 195 cases, 178 passes, 16 expected opt-in skips,
one failure and zero errors. The sole failure was the existing
`CatalogPlaybackAndroidTest.nowPlayingShowsControlledLiveMetadataAndReturnsToTheOriginAfterStop`.
The UI wait timed out at line 919 while awaiting the stream-address rejection
message after the previous station had been stopped.

After the interrupted session, the first targeted-test attempt could not start
because the emulator was absent. The existing API 37 emulator was restarted
and the final APKs reinstalled. A targeted `connectedDebugAndroidTest` invocation
ran the exact failed case with its original assertions. It passed in 24.521 s
(Gradle exit 0 in 1m 34s). The timeout did not recur; its underlying cause remains
unconfirmed. The production Debug and Android test APK hashes after the retry
match the independently validated final online and offline artifacts.

| Android inventory | Full invocation | Targeted retry | Combined final case results |
|---|---:|---:|---:|
| Cases executed or classified | 195 | 1 | 195 unique |
| Passing regular cases | 178 | 1 | 179 |
| Failed regular cases | 1 | 0 | 0 |
| Errors | 0 | 0 | 0 |
| Expected opt-in skips | 16 | 0 | 16 |

All 175 accepted regular Android case identities are present. Four new
regular cases cover Odyssey waveform lock/unlock, progressive and HLS
playback/theme switching, pagination and independent large-font accessibility.
One new opt-in covers full native Odyssey visual evidence, bringing the
opt-in inventory to 16. The relevant opt-in cases were also executed explicitly
as recorded above, including the visual stress and distinct-process persistence
cases and both StationScroll runner probes. The remaining opt-ins retain their
regular-suite exclusion.

The [Android case inventory](android-results.tsv) records all 195 unique case
identities and individual outcomes, including the original full invocation, the
targeted retry and focused/opt-in attempts. The [run summary](android-run-summary.txt)
records the XML hashes and exact final APK hashes. The technical regression
result is based on the full invocation plus the passing targeted retry.
There was no single failure-free full invocation in this stage.

## Technical verdict and residual limitations

The ten choices and eleven effective palettes, native UI evidence, playback and
settings ownership, legacy theme compatibility, licensing, package integrity and
all regular case results satisfy the technical scope. The intermediate UI timeout
and the initial full-suite failure are documented above. Performance measurement
is limited to the controlled emulator configuration. Odyssey's increased jank
percentage requires owner review on the target physical hardware. The Orbitron
font has limited Polish accented-glyph coverage, so Android's normal fallback
provides the remaining glyphs. The large-font and international-label Android
case passed. Owner visual and physical-device acceptance remain pending.

The complete change inventory and safe rollback procedure are in
[STAGE-1I.2D.3.md](../../stages/STAGE-1I.2D.3.md).
