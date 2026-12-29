# Stage 1I.4A.3 audit

## Trust boundary and budgets

Station URLs, redirect targets, response headers, playlist text, resource references and audio bytes are external inputs. The app keeps the existing HTTPS validation, public-address policy, Android DNS, redirect policy, peer validation, single attempt owner and lifecycle. HLS uses an explicit Media3 source and its own restricted data source factory wrapping this same transport. Normal Android DNS supplies candidate addresses. The transport validates all candidates before connecting and validates the connected peer. A rejected reference cannot cause a request, and HLS loaders can use only the references and ranges admitted by the playlist parser. URL extensions, MIME types and catalog flags provide no admission authority. No stream URL, credentials or body is emitted by the stage-specific diagnostics.

| Resource | Bound |
|---|---:|
| Traditional M3U or PLS body, lines and entries | 64 KiB, 512 lines, 16 entries |
| Traditional resolution | Two levels and two child requests per attempt, 128 KiB across traditional playlists |
| HLS manifest body and lines | 128 KiB and 1,024 lines |
| HLS references, descriptors and segments | 8 KiB per reference, 32 master variant or rendition descriptors combined, 512 segments |
| HLS target duration | 1–60 seconds |
| HLS admission entries | Current and previous windows for up to four final media-playlist URLs |
| HLS segment body and initialization | 4 MiB and 512 KiB respectively, after decompression |
| HLS concurrent loads | Up to three synchronous guarded loads per attempt |
| HLS request lifetime | Up to 12 seconds per manifest request and 20 seconds per media request, subject to existing attempt and per-phase budgets |
| HLS fragmented MP4 | 512 ordinary 32-bit boxes, eight nested levels and 16,384 declared samples per resource |

The bootstrap permits a body above the remaining traditional budget only if it finds an HLS directive within the bounded probe, which is at most 64 KiB. For explicit ranges, the transport requires HTTP 206 and a single exact `Content-Range`, identity encoding, and the declared byte count. Full resources require HTTP 200 without a range. Supported discontinuities are interpreted by Media3. The app admits one variant and one optional alternate audio rendition, so this release provides no adaptive variant selection. It rejects video declarations in the manifest and video tracks identified during extraction. The check for hidden or mislabeled tracks necessarily uses the already admitted and bounded media payload. HLS audio is buffered one resource at a time for validation before extraction.

## Dependency and licensing

The only newly selected component is the approved `androidx.media3:media3-exoplayer-hls:1.11.1` from Google Maven. Its AAR declares API 23 and the app continues to require API 24. The AAR SHA-256 is `bd7aeac8dc60b3ee926eddbe05e29f27dc53c81514cae3271b2edab693f34262`. The module is Apache-2.0 and adds no standalone upstream NOTICE. Preserve the existing Media3 notice and license referenced by the [third-party inventory](../../../THIRD_PARTY_LICENSES.md). Apache-2.0 can be combined with GPL-3.0 under the conditions of both licenses. [Official upstream metadata](https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer-hls/1.11.1/media3-exoplayer-hls-1.11.1.pom) · [FSF license compatibility](https://www.gnu.org/licenses/license-list.html#apache2)

The comparison of 21 resolved graph and artifact inventory files found only HLS-related additions. Existing compiler, buildscript and runtime module versions and artifact hashes matched the accepted build. HLS adds dependency edges to the existing ExoPlayer, AndroidX Annotation and Concurrent Futures modules. The resolved HLS AAR has no native library or additional permission. [Resolved release dependency tree](../../dependencies-release.txt)

The TS and fMP4 test fixtures contain a generated 523.25 Hz, 48 kHz stereo sine tone. The test HLS muxer input was 2.95 seconds and 64 kbps AAC, divided into roughly one-second segments. The fMP4 fixture has a separate initialization file. The generator was the locally available FFmpeg executable. Fixture content is project-authored and stays in the test APK. The application adds no dependency on the executable or its libraries.

## Public catalog observations

The API 37 emulator used the production catalog, exact station UUID, `PlaybackViewModel`, private MediaSession, playback engine and normal Android DNS. The diagnostic listener was muted and verified actual output counters and media position. HLS observations include the initial media playlist and multiple refreshes. The MP3-to-HLS and HLS-to-AAC selections reused one owner. These values are from the repeat on the final APKs.

| Catalog station | Decoder | Startup | Position | Output buffers | Manifest / segment loads |
|---|---|---:|---:|---:|---:|
| esRadio Madrid MP3 · `80f3ff2f-3098-4471-b8a0-7e1bdd55ea13` | `c2.android.mp3.decoder` | 2521 ms | 219 ms | 30 | Progressive |
| Onda Cero Madrid · `f689bded-29d7-41f4-866d-55e0e18591db` | `c2.android.aac.decoder` | 6381 ms | 220 ms | 260 | 4 / 1 |
| esRadio Madrid AAC+ · `08b873e3-b047-4239-9c21-f97827f87df7` | `c2.android.aac.decoder` | 1593 ms | 209 ms | 17 | Progressive |
| Onda Cero Madrid Sur | `c2.android.aac.decoder` | 4499 ms | 212 ms | 245 | 4 / 1 |
| Kral FM | `c2.android.aac.decoder` | 4076 ms | 206 ms | 273 | 4 / 1 |

All three HLS stations paused and resumed. The final Stop cleared the selected station. These are bounded observations on API 37. The broadcaster may change the stream independently of the app.

## Controlled playback and security

The focused HLS and playlist group passed 12 tests on API 37. It exercised alternate audio selection, live sequence advancement, initialization, byte ranges, cancellation, station switching, traditional playlist ordering and cycles, oversized input, child DNS rebinding, redirect loops, and the shared retry allowance. The historical progressive group checks encrypted HLS rejection without a child request. The controlled evidence uses real Media3 decoder counters and playback position. [Decoder and runtime evidence](runtime-evidence.txt)

Initial focused invocations exposed two test setup defects. The live test read finalized counters before the expected decoder lifetime transition. It now waits for live output and position movement before Pause and for new output after Resume. The rebinding test initially allowed the redirect to reuse a verified public connection. It now explicitly closes that response connection so the redirect performs a new lookup, where the fixture returns a prohibited address. The assertions require the exact permitted request count and no request to the prohibited target. The successful focused rerun includes both corrected cases.

| Controlled HLS case | Decoder | Position or buffer evidence |
|---|---|---|
| Live packed ADTS AAC | `c2.android.aac.decoder` | 175 output buffers, five media playlist reads, five segment requests |
| Default alternate audio and discontinuity | `c2.android.aac.decoder` | 3329 ms and 167 output buffers |
| Audio MPEG-TS | `c2.android.aac.decoder` | 208 ms and 37 output buffers |
| Audio fragmented MP4 with initialization | `c2.android.aac.decoder` | 206 ms and 37 output buffers |
| Exact byte range | `c2.android.aac.decoder` | 202 ms and 33 output buffers |
| M3U and PLS selecting progressive MP3 | `c2.android.mp3.decoder` | 271 ms and 36 buffers for M3U, 285 ms and 33 buffers for PLS |

## Resource and lifecycle measurements

The final HLS stress opt-in completed 30 station switches, 30 Play/Stop cycles and 20 cancellations during preparation. Median time to observed decoder output was 399 ms for HLS and 251 ms for progressive audio. The maximum measured cancellation latency was 6 ms after Stop. The fixture response listener accounted for 4,225,123 bytes, with 31 manifest and 31 segment requests. Resource counters describe the emulator process including the fixture and Android services.

| Sample | PSS KiB | Threads | FDs | Active calls | Playback owners |
|---|---:|---:|---:|---:|---:|
| Before playback | 137484 | 35 | 144 | 0 | 1 |
| Progressive audio | 147891 | 54 | 187 | 0 | 1 |
| HLS audio | 151209 | 61 | 195 | 0 | 1 |
| 10 switches | 148998 | 62 | 237 | 0 | 1 |
| 20 switches | 149416 | 64 | 251 | 0 | 1 |
| 30 switches | 147462 | 59 | 250 | 0 | 1 |
| 10 Play/Stop cycles | 146322 | 56 | 231 | 0 | 1 |
| 20 Play/Stop cycles | 145692 | 66 | 239 | 0 | 1 |
| 30 Play/Stop cycles | 148262 | 61 | 241 | 0 | 1 |
| 10 preparation cancellations | 145605 | 56 | 210 | 0 | 1 |
| 20 preparation cancellations | 146621 | 54 | 210 | 0 | 1 |
| Idle | 147501 | 54 | 210 | 0 | 1 |
| Released | 145785 | 47 | 189 | 0 | 0 |
| Fixture closed | 145897 | 46 | 186 | 0 | 0 |

Both DNS workers retired after release. Descriptors, threads and PSS fell from their measured peaks during teardown. The process finished 8413 KiB, 11 threads and 42 descriptors above the initial process sample. The finite run showed no monotonic growth across the switching, Play/Stop and cancellation intervals. Long-run resource use and device-specific power behavior remain on the physical-device checklist.

The HLS background opt-in used the real service with a controlled stream on API 37. With the Activity below the foreground state and the screen off, it verified two manifest refreshes, two new segments and 295 additional rendered buffers. That snapshot measured 146593 KiB PSS, 60 threads, 177 FDs, one active call and one playback owner. The opt-in woke the screen and issued Stop through the session. The separate `ColdInitialization` StrictMode probe completed successfully.

## Regression and build validation

The focused HLS instrumentation group and the full Gradle `connectedDebugAndroidTest` passed on API 37. The combined result includes 161 regular passes, comprising the 149 accepted cases and 12 new HLS and playlist cases. All 14 historical opt-in cases retain their expected skipped status in the default run. The separate `HlsPublicCatalog`, `HlsStress`, `HlsBackground` and `ColdInitialization` probes are outside this JUnit count. [Case-level results](android-results.tsv)

The final APK repeat ran the same cases by class. It initially recorded 160 passes, 14 expected opt-in skips and one failure. `browseWindowsKeepCountryGenreSubgenreAndExactTagCriteria` timed out while waiting for the appended country row, as previously observed in Stage 1I.4A.2. The case had passed in the combined Gradle run and passed its isolated repeat on the same final APKs in 43.864 seconds. Its test source and assertions are preserved. The final coverage comprises 161 passes and 14 expected skips, and the case-level table retains the failed invocation.

Final offline JVM regression passed 290 cases, with zero failures, errors or skips. It retained every accepted Stage 1I.4A.2 JVM case by test identifier and added seven cases. The earlier online run passed 289 cases before the additional malformed range declaration test.

The first online `lintDebug` reported an internal Kotlin analysis error in the AndroidX experimental API detector while visiting the source resolver. The result types now share a sealed class with one base URL property. The subsequent Lint checks completed with zero errors, 24 online warnings and 16 offline warnings, with all detectors active. Compared with Stage 1I.4A.2, two additional `UseKtx` warnings point to `Uri.parse` call sites in the new guarded source. The existing network configuration warning still refers to the established legacy HTTP playback policy.

The merged Debug and Release manifests and the output of `aapt2 dump permissions` match the accepted baseline. R8 retained the HLS source and obfuscated its internal playlist types. Package ZIP inspection found the same native libraries and license or notice entries. Mapping inspection resolved renamed `META-INF/services` entries to the same coroutine service types and providers. The controlled audio assets are present only in the instrumentation APK.

The final source passed the clean offline workflow with the build cache disabled. It ran `clean`, `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest`, `lintDebug`, `assembleRelease` and `bundleRelease`. Both APKs installed for the final device repeat match the corresponding clean offline artifacts byte for byte. The table compares the package outputs with the archived clean offline Stage 1I.4A.2 artifacts. The earlier published Stage 1I.4A.2 online AAB was 7,282,194 bytes because its ZIP included Git metadata. The final AAB is 196,763 bytes larger than that published artifact. [Build, graph and archive evidence](build-evidence.txt)

| Package | Stage 1I.4A.2 clean offline bytes | Stage 1I.4A.3 clean offline bytes | Difference |
|---|---:|---:|---:|
| Debug APK | 16924420 | 17089128 | +164708 |
| Unsigned Release APK | 4299337 | 4382181 | +82844 |
| Release AAB | 7282126 | 7478957 | +196831 |

## Residual compatibility limits

An HLS source can change codecs, variants, directives or its delivery policy at any time. The app deliberately selects one rendition from the bounded subset. Decoder support and output from physical audio hardware require device testing. The 12-second preparation watchdog remains applicable to HLS. The observed public startups took up to 6381 ms, so the public observations gave no reason to extend it. A slower valid source may exhaust the existing preparation and retry policy. Memory measurements cover short, repeatable workloads and screen-off intervals.

The allowed fMP4 subset uses AAC sample descriptions, explicit 32-bit box lengths and fragmented sample tables. A structurally different audio-only fMP4 stream can be rejected. `EXT` directives outside the supported allowlist also cause rejection. The project keeps the existing rules for progressive streams and catalog HTTP failures.

See the [complete changed-file inventory](changed-files.txt). The stage is confined to the playback boundary, typed playback diagnostics, build integration, tests and documentation.

## Physical-device checklist

The executed device checks used an API 37 emulator. Physical-device checks remain open for owner acceptance.

- Confirm playback and audible output on a mid-range API 24+ device and a current Android device, using Wi-Fi and mobile data.
- Select the same station UUIDs and verify progress, multiple HLS refreshes, Pause, Resume, Stop and switching in both directions.
- Verify notification controls, audio focus interruptions, background and screen-off operation, rotation, Activity recreation and consistency between Mini Player and Now Playing.
- Confirm failure messages keep station stream addresses and query parameters private. Repeat the resource measurements after prolonged live playback.

## Safe rollback

Restore the Stage 1I.4A.2 source and official dependency inventory together in a fresh checkout of `e6460a1` for reproduction. When integrating a rollback on a branch with later work, isolate the changes listed in this audit and keep any independent owner changes. Build and verify the same progressive fixtures, both esRadio UUIDs, the manifest and the dependency graph before replacing any release. This stage makes no persistent schema change.
