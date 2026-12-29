# File inventory and source rollback

The starting branch was `feature/architecture-foundation` at `bee056e87476cfef6f574c47b4ee5dcac18aea35`. Its production sources matched the accepted baseline `d0e6683969d07da516a794e7104f9321ef7a0175`. The intervening commit contains only the A.1 audit.

| Modified path | Responsibility |
|---|---|
| `playback/ExoPlayerPlaybackEngine.kt` | Explicit extractor factory, audio codec labels and unsupported track handling |
| `playback/PlaybackOperations.kt` | Keep connection timeout in the approved transient retry policy |
| `playback/PlaybackSessionProtocol.kt`, `playback/PlaybackState.kt` | Allowlisted failure data and codec identities |
| `playback/stream/StreamHttpClient.kt`, `playback/stream/ValidatingDns.kt` | Public DNS fan-out admission, bounded resolver outcome enum, ICY numeric header sanitization |
| `ui/navigation/TuneScapeAppShell.kt`, `ui/nowplaying/PlayerScreens.kt`, `ui/playback/PlaybackViewModel.kt`, `res/values/ui_strings.xml` | Error status and final retry cause in the existing player surfaces, plus verified codec labels |
| `app/src/androidTest/java/io/github/grzesiekkedzior/tunescape/PlaybackTestRunner.kt` | Opt-in probes for synthetic AAC generation, public verification and stress |
| `app/src/androidTest/java/io/github/grzesiekkedzior/tunescape/playback/CatalogPlaybackAndroidTest.kt` | Refresh the accessibility viewport during the rejected-station assertion and synchronize Now Playing recreation with the replacement Activity's resumed event |
| `app/src/test/java/io/github/grzesiekkedzior/tunescape/playback/StreamBoundaryTest.kt` | Preserve the earlier timeout assertions and assert the new typed reason |
| `docs/ARCHITECTURE.md` | Record the new bounded extractor and resolver decisions |

Production Kotlin paths above are under `app/src/main/java/io/github/grzesiekkedzior/tunescape`. The resource path is under `app/src/main`.

| Added path | Responsibility |
|---|---|
| `playback/ProgressiveStreamExtractors.kt`, `playback/BoundedContainerInput.kt` | Controlled progressive sniff order, HLS rejection, bounded Ogg and FLAC inspection and delivery |
| `playback/PlaybackFailureClassifier.kt` | Map typed exception chains and Media3 codes without copying exception text |
| `app/src/test/java/io/github/grzesiekkedzior/tunescape/playback/ProgressiveFailureTest.kt` | JVM classification and resolver boundary cases |
| `app/src/androidTest/java/io/github/grzesiekkedzior/tunescape/playback/ProgressiveFormatsAndroidTest.kt` | Platform decoding and audio output, ICY and validation cases |
| `app/src/androidTest/java/io/github/grzesiekkedzior/tunescape/playback/ProgressivePublicProbe.kt`, `ProgressiveStressProbe.kt`, `SyntheticAacFixtures.kt` | Independent platform resolver comparison, finite resource verification and synthetic HE generation |
| `app/src/androidTest/assets/progressive/` | Four original Ogg/FLAC tones and two independently profiled HE-AAC ADTS fixtures |
| `docs/stages/STAGE-1I.4A.2.md`, `docs/audits/stage-1i4a2/` | Stage decision and reproducible evidence |

## Rollback

After review, use an ordinary Git revert of the A.2 implementation commit if it was committed independently. For a working tree rollback, first save the current diff and the contents of the new files, including binary fixtures. Review `git diff --name-status bee056e87476cfef6f574c47b4ee5dcac18aea35` and `git ls-files --others --exclude-standard`. Restore only the reviewed A.2 changes against that SHA and remove only the reviewed A.2 additions. Preserve other owner changes in any overlapping file. The previous A.1 report and evidence are already in the starting commit. Dependency and manifest declarations are identical, and there is no data migration. An ordinary update using an appropriately signed package can restore the prior implementation. Keep the application data directory, Favorites, preferences and artwork cache in place. No rollback operation was executed during the stage.
