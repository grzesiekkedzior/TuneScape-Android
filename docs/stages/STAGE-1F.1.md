# Stage 1F.1 — Approved native UI foundation

## Baseline and scope

**Technical verdict: PASS for the Stage 1F.1 validation scope.**

**Visual acceptance: PENDING OWNER REVIEW.**

The initial branch was `feature/architecture-foundation` at `6df0d9fa0f2574271832faf507db153490c239f0`. That commit contains Stage 1E. The only initial working-tree additions were the owner-provided files in `docs/design/references/`. All ten PNGs were inspected before implementation and preserved byte-for-byte.

The Activity displays the Compose shell with an empty production directory and favorites list. It creates a navigation ViewModel and displays the brand, search, categories, content, and persistent navigation with real Android insets. Player state is optional and its visual components accept explicit data and event callbacks. The production shell provides no selected station. It does not construct catalog or playback clients during startup. The existing transport, playback lifecycle and background service remain in their corresponding layers.

## Design and navigation

The design uses Android system typography, approved semantic color roles, a compact hierarchy and original local outline icons. It uses two-column genre tiles, local stations' initials, country flag characters from the system, native input, shared station rows, empty/loading/error views and separate Mini Player and Now Playing actions. Now Playing provides tags and live information without time or queue controls. Settings displays the approved informational values. The dark theme uses a static Material 3 color scheme.

An Activity-scoped ViewModel publishes `NavigationState` as a read-only StateFlow. It owns the primary destination, Discover category, text queries and nested destinations for country, genre, tags and Now Playing. Compose collects this state with the Android lifecycle and forwards navigation actions. The data used to inspect populated UI is compiled from `src/debug` and instrumentation sources. The production entry point receives empty content. The debug search and filters only narrow supplied fixture lists. Catalog requests, paging, real classification, playback binding, persistence and work on subsequent stages were deferred.

[Design specification](../design/UI-DESIGN-SPECIFICATION.md) · [Visual audit and screenshots](../audits/stage-1f1/README.md)

## Accessibility and compatibility

Controls use 48 dp minimum targets with smaller visible icons. Decorative initials and flags do not duplicate labels. Selected tabs, chips and station state have explicit Compose semantics. Transport actions have separate labels and a disconnected state. Row titles can wrap twice while metadata ellipsizes. Content scrolls under the fixed search controls or beneath the section header. Screen width is capped at 560 dp on wider viewports. The UI uses real Android status and navigation bars and adjusts for system and IME edges.

Contrast ratios calculated for the approved colors include primary text on the background at 15.70:1, secondary station text on the background at 6.34:1, Mini Player secondary text at 6.03:1, selected filter text at 5.88:1, and Jazz tile text at 5.06:1. These measurements describe the chosen token pairs.

The API 37 emulator supplied gesture and three-button navigation. The observed keyboard kept navigation visible above the IME. Landscape used a side system inset and capped the width of the reading column. A 365 dp portrait viewport and 1.4× font scaling were captured. UI automation checked labeled actions, selected state, long station names, absent bitrate and real Back behavior. A physical TalkBack session and older runtime versions remain outside these measurements. [Screenshot evidence](../audits/stage-1f1/README.md)

The initial Compose-rule execution reproduced an Espresso 3.5.1 compatibility failure on API 37. The runner received `NoSuchMethodException` while looking up `InputManager.getInstance` by reflection. The UI suite uses ActivityScenario and Android UiAutomation accessibility nodes and input events against the same implementation. This preserves the existing dependencies and exercises the native accessibility surface.

The isolated UI run passed, while an initial full Android run applied the Jazz filter and rendered the expected station but did not expose a selected state to the assertion. The filter chips use single-choice radio-button semantics, and the test refreshes accessibility nodes and reads the API 36+ checked-state value before checking selection. Clickable station tags retain ordinary button semantics.

## Build, artifact and privacy verification

Gradle completed the required clean, debug, JVM, Lint, release APK and AAB tasks. The final online artifacts were regenerated after the accessibility correction. The final offline build started from a clean isolated checkout. JVM execution passed all 183 cases in each build. Lint reported 0 errors, 21 online warnings and 14 offline warnings, matching Stage 1E. The initial Lint run also reported `ModifierParameter` on a new header. Reordering the modifier corrected the finding. Android tests use the legacy accessibility checked-state accessor only on API 35 and older.

`connectedDebugAndroidTest` passed on API 37 with 74 successful cases, zero failures or errors and one capture-only case skipped by design. All 69 Stage 1E Android cases are among the successful cases. The five new UI behavior cases cover the real shell and recreation, country and local search results, genre and tag navigation with Back, long and incomplete station rows, and Mini Player callbacks and Now Playing. The skipped case passed separately with the visual capture flag and generated the controlled fixture screenshots. The full regression exercises the existing playback and network security paths.

All 21 dependency and artifact exports match Stage 1E, and debug/release merged manifests match byte-for-byte. The release archives retain the same native libraries and include the Compose shell and private playback service. Their DEX contains none of the checked debug fixture, test, fake hostname, MockWebServer or Google Play Services markers. R8 9.5.29 declares minimum API 24.

| Artifact | Stage 1E online | Stage 1F.1 online | Stage 1F.1 offline |
| --- | ---: | ---: | ---: |
| Debug APK | 16,294,563 B | 16,654,386 B | 16,501,119 B |
| Unsigned release APK | 3,427,434 B | 3,949,890 B | 3,949,890 B |
| Release AAB | 5,619,643 B | 6,912,568 B | 6,912,498 B |

Online and offline debug APK entries have matching CRCs despite differing archive sizes. The only differing release entry is AGP's version-control metadata in each package. The R8 mappings are byte-identical.

The final debug APK was cold-launched on API 37. The observed screen was Discover/Popular. During the 30.0-second window the app's UID received and transmitted zero bytes, and the playback service was absent. The production theme uses the system font. The prior Startup EmojiCompat opt-out and Media3 platform diagnostics setting carry forward. [Startup sample](../audits/stage-1f1/startup.tsv)

[Build log results](../audits/stage-1f1/build.tsv) · [Test counts](../audits/stage-1f1/test-counts.tsv) · [Lint diagnostics](../audits/stage-1f1/lint.tsv) · [Dependency graphs](../audits/stage-1f1/dependency-graphs.tsv) · [Merged manifests](../audits/stage-1f1/merged-manifests.tsv) · [Package sizes](../audits/stage-1f1/package-sizes.tsv) · [Package inspection and R8](../audits/stage-1f1/package-inspection.tsv)

## Licensing and rollback

Production dependency declarations, SDK versions, permission declarations and external assets are unchanged. Stage 1F.1 uses original outline icon paths and system typography and emoji. No third-party artwork or station logo was added. GPL-3.0-only licensing and the existing third-party inventory carry forward.

Review `git diff` and preserve later or unrelated changes before rollback. Save the Stage 1F.1 delta including the new files, restore only the modified stage files from the starting SHA, then remove only the Stage 1F.1 additions in the inventory. Keep all owner references under `docs/design/references/` and the existing Stage 1E evidence. Revalidate the restored build and playback regression. [Complete file inventory](../audits/stage-1f1/files.tsv)

## Remaining work

Owner visual acceptance is **PENDING OWNER REVIEW**. Stage 1F.2 can proceed after review of this native implementation. The prior physical-device, minimum-API and Kotlin embedded Guava findings remain open independently of this UI stage.
