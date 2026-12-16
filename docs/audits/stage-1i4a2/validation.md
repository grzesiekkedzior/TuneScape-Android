# Validation and resource evidence

The Stage 1I.3 acceptance report is the historical full regression baseline. Stage 1I.4A.1 reran its 276 JVM and 39 selected Android cases. Stage 1I.4A.2 keeps the 134 earlier regular Android cases and 14 opt-ins in the suite. All new audio files are test assets. The graph and manifest comparisons use the accepted Stage 1I.3 build evidence.

## Builds and packaging

| Check | Result |
|---|---|
| Clean and Debug assembly | Passed online and offline with the build cache disabled |
| JVM regression | 283 passed online and 283 passed offline, with zero failures or skips |
| Lint | Zero errors, 22 online warnings and 14 offline warnings, matching Stage 1I.3 counts |
| Unsigned Release APK and Release AAB | Both assembled online and offline |
| R8 | The clean offline Release build ran `minifyReleaseWithR8` successfully |
| Gradle dependency resolution | 21 graph and artifact inventory files matched Stage 1I.3 byte for byte |
| Android manifests | The merged Debug and Release manifests matched the accepted build byte for byte. `aapt2 dump permissions` produced identical output for both unsigned Release APKs. |
| Package contents | ZIP integrity passed. All four existing native-library entries and five license or notice entries matched the accepted archive inventories. Test fixtures appear only in the instrumentation APK. |

The first online Lint invocation reported four Media3 opt-in annotation errors in the new extractor factory. The factory now scopes the existing Media3 opt-in to a Kotlin object. Corrected online and clean offline Lint invocations passed. The project still uses the approved Gradle, JDK, AGP, Kotlin, Media3, OkHttp and Android SDK versions.

| Package | Stage 1I.3 bytes | Stage 1I.4A.2 online bytes | Stage 1I.4A.2 offline bytes | Online change |
|---|---:|---:|---:|---:|
| Debug APK | 16903384 | 16924420 | 16924420 | +21036 |
| Unsigned Release APK | 4278273 | 4299337 | 4299337 | +21064 |
| Release AAB | 7271532 | 7282194 | 7282126 | +10662 |

Both Debug APKs have SHA-256 `7915a0fb4f6db79c02595318c351840f4991e523359d67a97832d203dd476305`. The two Release archives each differ from their offline counterpart only in the version-control metadata entry. The root build has Git metadata available. The clean offline source copy has no Git directory. Remaining entry lengths and CRCs, including DEX, match for each variant.

## Playback observations

The initial focused Android run passed 11 cases. The expanded run passed 15 cases including both HE-AAC fixtures, the measured MP3-versus-ADTS search and ICY variants. The earlier redacted [decoder trace](decoder-evidence.txt) records both Media3 input buffers and rendered output. The [public trace](public-evidence.txt) separately records the controlled comparison via a verified single DNS answer and the ordinary Android DNS recheck after the correction.

The first full Android invocation ran 163 tests on API 37. It recorded 147 passes, two timeouts in `CatalogPlaybackAndroidTest` and 14 opt-in skips. The secure playback, MediaSession and new progressive-format groups passed 17, 13 and 15 cases respectively. The controlled MP3 cases reported 27 rendered buffers each over HTTP and HTTPS and AAC-LC reported 30 each. Both advances were measured through real player positions. Security coverage includes TLS hostname and trust rejection, HTTPS downgrade, URL and public-address filtering, cancellation during DNS and TLS, deadlines, service ownership and rejection of obsolete callbacks.

The artwork case passed on the next isolated run. The rejected-station case timed out again at its existing text assertion and passed once the driver refreshed the accessibility tree during that assertion. The next full run passed both cases, then stalled while recreating Now Playing. The instrumentation thread stack contained `ActivityScenario.recreate → getCurrentActivityState → Instrumentation.waitForIdleSync` while the main thread continued drawing. That invocation was stopped on the isolated AVD. The test now waits for the replacement Activity's `RESUMED` callback with a bounded timeout. It still performs an actual Android recreation and asserts the existing playback and navigation behavior.

The final source passed the corrected Now Playing case in isolation and in the next connected invocation. That connected invocation completed 77 cases, including four opt-ins. It then stopped progressing at the MediaSession repeated-bind case. We stopped it on the test AVD and ran the remaining 86 cases in independent class invocations using the same Debug and Android test APKs. The repeated-bind case passed in its MediaSession class invocation. One pagination case timed out locating the appended country row in its class invocation, then passed in an isolated replay on the same APKs. The [case-level record](android-results.tsv) verifies **149 regular cases passed**, including all 134 Stage 1I.3 cases and 15 new cases. All 14 optional cases kept their expected skipped status. The combined Gradle task did not report success in one uninterrupted invocation.

The `ColdInitialization` opt-in passed on API 37. Its StrictMode listener checked application-attributed main-looper disk and network work during cold initialization. Existing connected security regressions independently cover the catalog's main-thread behavior, guarded public-address checks, redirects, TLS, cancellation and ownership. The original Stage 1I.3 animation synchronization finding stays open. No emulator animation setting was changed to run the connected regression.

### Stress on API 37

The dedicated stress opt-in ran 30 switches, 30 Play/Stop cycles, 20 Pause/Resume cycles, 20 preparation cancellations, six controlled transient DNS failures and five malformed responses. It verified one engine, at most one observed active call in the snapshots, an actual decoder during each codec scenario, no active calls on Stop and no DNS workers after release. The fastest startup was 311 ms, median 414 ms, and slowest 3,336 ms including a two-failure DNS recovery. Maximum observed preparation cancellation was 16 ms. The reachability baseline and the four new container/codec cases each advanced more than 3 s. Chaining a five-second Ogg Vorbis logical stream and another Opus logical stream yielded Vorbis output and then an end/reconnect transition, with no second Opus decoder observed. Chained playback is unverified.

| Sample | Decoder | Media rendered | PSS KiB | Threads | FDs | Process CPU ms |
|---|---|---:|---:|---:|---:|---:|
| Before playback | — | — | 136981 | 35 | 144 | 7733 |
| MP3 baseline | `c2.android.mp3.decoder` | 3203 ms, 145 buffers | 147584 | 53 | 183 | 9520 |
| Ogg Vorbis | `c2.android.vorbis.decoder` | 3172 ms, 175 buffers | 142851 | 54 | 187 | 10307 |
| Ogg Opus | `c2.android.opus.decoder` | 3287 ms, 193 buffers | 144200 | 56 | 191 | 11406 |
| Native FLAC | `c2.android.flac.decoder` | 3120 ms, 38 buffers | 143454 | 54 | 191 | 12003 |
| Ogg FLAC | `c2.android.flac.decoder` | 3157 ms, 38 buffers | 145282 | 56 | 191 | 12558 |
| Idle after stress | — | — | 150422 | 65 | 334 | 37177 |
| Released before fixture disposal | — | — | 148492 | 49 | 310 | 37687 |

CPU readings are cumulative within one process and include the Activity and fixture server. The finite controlled responses can finish transferring while a decoder still plays buffered samples. The zero-call codec rows reflect this. Pipes and sockets were elevated in the snapshot taken before the test's MockWebServer closed. These samples verify retirement of the app owner, decoder, known calls and DNS workers. Longer-run process descriptor and memory behavior remains outside this finite observation. [Raw metrics and decoder output](resource-evidence.txt)

The December 15 repeat passed the same stress workload. Startup was 285 ms minimum and 317 ms median, with a 3,282 ms maximum including controlled DNS recovery. Maximum observed preparation cancellation was 5 ms. The two DNS workers retired, and zero active calls remained. The descriptor count fell from 351 at release to 134 after MockWebServer closed, localizing the elevated socket and pipe counts to the fixture lifetime in that run. After server shutdown the process had 47 threads and PSS of 149,888 KiB.
