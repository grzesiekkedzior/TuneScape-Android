# Stage 1K verification

The starting tree on feature/architecture-foundation was clean at a4fce0d, the service-owned Sleep Timer revision. [Stage specification](../../stages/STAGE-1K.md).

## Native UI

The Android instrumentation driver exercised MainActivity against the local repository and deterministic station snapshots. The phone and wide runs used the API 37 emulator. Each passed both history cases. The screenshots are unmodified UiAutomation frames. The wide frame shows the stationary player pane before a selection.

| View | Native frame |
| --- | --- |
| Empty history | [1080 x 2400](screenshots/empty.png) |
| Five stations, initials fallback | [1080 x 2400](screenshots/populated.png) |
| Destructive confirmation | [1080 x 2400](screenshots/confirmation.png) |
| Dual pane | [2400 x 1080](screenshots/adaptive.png) |

To reproduce, install both debug APKs and run RecentlyPlayedAndroidTest with the historyEvidence instrumentation argument set to true. Use the same class at both viewport sizes and restore the emulator size afterwards. The test writes to files/stage-1k in the debug application sandbox. Use disposable test data because this case clears local history.

## Verification coverage

- PlaybackOperationsTest drives failed starts, late events, both controller entry paths, repeated advancing callbacks, buffering, resume, network replacement and a second successful selection of the same ID after Stop.
- RecentlyPlayedAndroidTest drives competing writes, replacement with refreshed metadata, descending order, capacity, reopening, saved-source lookup, empty and populated views, cancel and confirm.
- CarLibraryAndroidTest uses the authorized browser fixture and the real service. It checks the shared history, clear while playing, pause and resume, then the existing timer expiry and Stop expectations.
- FavoritesPlaybackAndroidTest exercises source lookup through the row's Play control after favorite removal and catalog failure. It checks the shared favorite action and the result of clearing history during active playback.

## Dependency and privacy review

The Stage 1J compare-graphs.gradle collector resolved the buildscript, Kotlin and application/test configurations and external artifact inventories. [All 21 SHA-256 comparisons](dependency-graphs.tsv) match the accepted Stage 1J inputs. Columns are inventory name, baseline digest, current digest and equality. The version catalog, build scripts, wrapper, manifests and THIRD_PARTY_LICENSES.md have no diff against the baseline. This stage reuses platform SQLite, the existing record codec, coroutines, Media3 and Compose under the existing GPL-3.0-only review. Permissions and license notices are preserved.

## Manual follow-up

Exercise Android Auto projection on a head unit and verify that playback appears in the phone History tab after reconnecting. On physical hardware, check Bluetooth interruption and resume after clear, a cold launch with previous committed entries, larger font scales and TalkBack focus through confirmation. The automated browser client covers the shared service path. The native screenshots use controlled fixtures without remote station traffic.

## Build verification

Windows wrapper, JDK 25, two workers. Run clean separately, then testDebugUnitTest, lintDebug, assembleDebug, assembleDebugAndroidTest, assembleRelease and bundleRelease with --max-workers=2. The normal resolution pass finished in 3m 27s and the final --offline pass in 3m 33s. Both succeeded. The [normal JVM list](jvm-online.tsv) and [offline JVM list](jvm-offline.tsv) match on all 317 passing identifiers. All 316 baseline cases remain present. The [normal](artifacts-online.tsv) and [offline](artifacts-offline.tsv) debug, test, unsigned release, release bundle and mapping digests agree. Release shrinking ran in both builds.

Debug Lint had zero errors in each final build. Normal resolution reported 30 warnings and offline resolution reported 18. The 1J warning counts are preserved. An intermediate offline run reported one additional typography warning. The loading label now uses an ellipsis and the final offline count returned to 18.

The clean builds preceded a final instrumentation fixture adjustment. Both task sets ran again against the final source, with incremental reuse, in 1m 17s offline and 1m 43s with normal resolution. The inventories above describe these last invocations. Each JVM TSV lists class, test and outcome. Each artifact TSV lists file, byte count and SHA-256.

## Instrumentation attempts

The initial direct invocation on the API 37 AVD reached case 176 with 163 successes, 12 assumption skips and zero reported assertion failures. The host stopped that process after more than five minutes without a new result in the adaptive player test. Its final instrumentation status reflects this interruption. The first Gradle run reached FavoritesPlaybackAndroidTest and failed when the extended fixture rejected a fresh engine after Stop. The original fixture covered a single session. The second selection now resets the test owner's reference after verified Stop and shutdown. It retains the original single-owner assertions, checks the second stream request, adds the station to Favorites from History and verifies that clear keeps the favorite and live playback. The focused connected run of both FavoritesPlaybackAndroidTest cases and the adaptive rotation case passed in 59 seconds.

In the complete rerun, thread inspection during adaptive rotation showed the test driver waiting for AccessibilityNodeInfo.getChild while sampling the waveform. The case completed without any assertion or timeout modifications.

## Final Android result

The complete connectedDebugAndroidTest run on the API 37 phone AVD succeeded in 30m 11s. The [228 individual outcomes](android-results.tsv) list class, case, Stage 1J result and Stage 1K result. All 205 previously passing identifiers passed and all 21 assumptions remained opt-in. The two additional cases passed. Total: 207 passed, 21 skipped by assumption, zero failures or errors. The earlier attempts and focused retries are excluded from this total. Public catalog probes, stress and optional visual evidence cases require their respective runner flags. The run exercised local fixtures. Automated verification did not include a physical head unit or publication signing.
