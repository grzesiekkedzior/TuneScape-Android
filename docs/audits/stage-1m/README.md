# Stage 1M audit

[Design and maintenance](../../stages/STAGE-1M.md)

## Emulator evidence

API 37, existing dark palette, deterministic local playback. The compact captures
precede paragraph-based rendering. The wide capture shows the two panes during playback.

[About](about.png) · [GPL](license.png) · [Notices](notices.png) ·
[Privacy](privacy.png) · [Wide](wide.png)

## Validation

- Initial clean working tree. Offline assembleDebug, assembleRelease, testDebugUnitTest
  and lintDebug succeeded with incremental reuse. The baseline reports contained 318 JVM cases.
- Clean offline assembleDebug, assembleDebugAndroidTest, testDebugUnitTest, lintDebug,
  assembleRelease and bundleRelease succeeded. An intermediate Android test lint invocation
  crashed in the FIR builder. A clean rerun succeeded without suppressions. The final
  document layout was rebuilt incrementally offline, followed by test APK and lint after
  changing two navigation steps to system Back. JVM 320 passed, zero skipped or failed.
  Final lint reported zero errors and 18 warnings. R8 produced the release mapping.
- Direct instrumentation completed 160 passes and six assumptions outside ThemeAndroidTest
  and UI before the adaptive playback rotation stalled. The host stopped instrumentation
  after more than five minutes without a new case. Repeating the entire theme and UI group
  via connectedDebugAndroidTest completed 65 cases, 50 passed, 15 assumption skips, zero
  failures. Combined coverage before final lint and layout edits was 210 passes, 21 skips,
  zero assertion failures. Overlapping theme results are excluded. The initial run was
  interrupted, so these numbers represent split execution.
- The final focused compact About test passed with active playback, version, Back,
  document navigation, privacy, recreation and playback ownership checks. Multiple
  expanded attempts required host interruption. The last reached the privacy capture
  at 1350 × 1200, 180 dpi. The final wide recreation and playback assertion remains
  unverified. Emulator dimensions were restored. No physical device was used.
- Missing browser behavior was reviewed in code. The external service was not contacted
  by the test. The JVM check covers the fixed project origin. Separate browser failure
  injection and a full About screenshot matrix across themes remain unverified.

## Packaging and licensing

The offline releaseRuntimeClasspath reports matched. The release merged manifest
matched across the feature builds. The source manifest and dependency declarations
have no edits. SHA-256 comparisons of 23 files in each debug APK, unsigned release APK
and release AAB found no differences from source assets and generated documents.
The generated list has 90 release coordinates. Shared terms are grouped in credits.txt
and followed by module versions and full texts. Existing evidence covers AndroidX,
Media3, Kotlin derivatives, OkHttp data and font notices. Source attributions include
historical source filenames. This is a conservative pre-shrinking list. The existing
audit limitation on exhaustive artifact-level copyright verification remains open.

## Change inventory

- app/build.gradle.kts and app/src/main/assets/credits.txt
- SettingsScreen.kt, AboutScreen.kt and values/about.xml
- AboutTest.kt and ThemeAndroidTest.kt
- THIRD_PARTY_LICENSES.md, docs/ARCHITECTURE.md, docs/stages/STAGE-1M.md
- This report and its five emulator captures.
