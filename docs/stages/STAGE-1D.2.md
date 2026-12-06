# Stage 1D.2 — Foreground Media3 and public HTTP/HTTPS playback

## Status and scope

Baseline `e31b5a695e8fe6bfa105ba850c5984e9a9d3fb41` on `feature/architecture-foundation`, with a clean initial worktree. The accepted JDK 25.0.5.1+2, Gradle 9.9.3, AGP 9.5.3, D8/R8 9.5.29, Kotlin and Compose compiler 2.4.21, Compose BOM 2026.02.01, JVM target 11, minimum SDK 24 and compile/target SDK 37 were preserved. The application ID is unchanged.

This stage implements foreground playback and its transport boundary. The owner expressly superseded Stage 1D.1's HTTPS-only and port-443-only recommendation. The existing Compose greeting does not create an ExoPlayer or initiate playback. Catalog and domain/repository source files are unchanged. Service ownership, background playback and production UI wiring are deferred. [Historical audit](STAGE-1D.1.md)

## Dependency and license acceptance

The existing version catalog declares `androidx.media3:media3-exoplayer:1.11.1` and `androidx.media3:media3-datasource-okhttp:1.11.1`. The app uses a documented Gradle constraint on `com.google.guava:guava:33.7.2-android` for CVE-2026-102554. All 21 Gradle exports, including compile/runtime/test scopes, artifact hashes and compiler/buildscript graphs, are byte-identical to the patched Stage 1D.1 candidate. The selected graph also includes Media3 Common, Container, Database, DataSource, Decoder and Extractor 1.11.1, ExifInterface 1.3.6, FailureAccess 1.0.3, JSpecify 1.0.1 and the empty ListenableFuture compatibility shim. The runtime keeps OkHttp 5.5.1, Okio 3.18.1, Coroutines 1.9.0, Kotlin 2.4.21, Startup 1.2.0 and Serialization Core 1.7.3. [Exact graph](../audits/stage-1d2/graphs.tsv) · [Release runtime inventory](../dependencies-release.txt)

All 13 selected changed release artifacts match audited Stage 1D.1 SHA-256 values and Apache-2.0 provenance. The OSV refresh on December 6, 2026 matched the rejected Guava 33.3.1-android and returned no match for the selected additions. The official Guava advisory identifies the applicable fixed version. The AndroidX Media advisory page listed no published advisory during this review. Vulnerabilities in Android platform codecs remain dependent on device patch levels. The reviewed graph adds no proprietary runtime SDK, mandatory Play Services, advertisement, analytics, telemetry, external codec, FFmpeg or additional native library. Project code remains GPL-3.0-only. Preserve the published copyright and license terms, including the existing OkHttp Public Suffix List obligations. Independent F-Droid buildability, codec distribution and jurisdiction-specific licensing remain separate checks. [Artifact matches](../audits/stage-1d2/artifact-match.tsv) · [OSV results](../audits/stage-1d2/osv.tsv) · [Guava advisory](https://github.com/google/guava/security/advisories/GHSA-xxph-c9ww-hj94) · [Media3 advisories](https://github.com/androidx/media/security/advisories) · [Android platform bulletin](https://source.android.com/docs/security/bulletin/2026/2026-11-01/) · [Attribution and Apache-2.0](../licenses/stage-1d1/README.md)

The preserved root buildscript graph independently selects Guava 33.4.0-jre, also covered by the advisory. It is an existing build-tool selection outside the packaged player and app classpaths. Remediation of the toolchain graph requires a separate owner-approved change. The Android runtime constraint does not change it. The verified Media3 AARs declare minimum API 23 and compile SDK 36. They contain Java 8 class files, processed by the accepted JVM 11 application toolchain with compile SDK 37. [Buildscript and runtime graph comparison](../audits/stage-1d2/graphs.tsv) · [AAR and bytecode audit](../audits/stage-1d1/bytecode.tsv)

## Platform cleartext, catalog isolation and permissions

The application uses `network_security_config.xml` with base cleartext enabled, system trust anchors only and a cleartext denial for `radio-browser.info` including its subdomains. API 24 introduced domain-aware Network Security Configuration. API 37 honors this XML with target SDK 37. OkHttp's Android transport checks the selected host's platform cleartext policy when opening an HTTP route. The platform allowance applies application-wide. The separate catalog client still constructs HTTPS URLs only for validated Radio Browser mirrors, disables redirects, preserves normal TLS/hostname verification and keeps its existing bounds and client lifecycle. Controlled tests explicitly verify that an attempted catalog redirect to an enabled HTTP playback host never reaches the host and that catalog requests still succeed after playback release. [Android Network Security Configuration](https://developer.android.com/privacy-and-security/security-config)

Media3 and the foreground default-network callback use `ACCESS_NETWORK_STATE`. The manifest merger removes transitive `WAKE_LOCK` and the player explicitly uses `WAKE_MODE_NONE`. Published manifests keep the existing application ID, SDK, provider and initializer declarations. Foreground service, notification, battery and Bluetooth permissions remain outside this stage. [Manifest comparison](../audits/stage-1d2/manifest.tsv)

## Public streaming boundary

| Production component | Responsibility |
| --- | --- |
| `StreamUrlPolicy`, `PublicAddressPolicy` | Validate the original URL with the existing catalog syntax check and then apply playback destination rules. Classify literal address bytes and normalize mapped IPv6. |
| `ValidatingDns`, `GuardedSocketFactory`, `CheckedStreamSocket` | Resolve through the OkHttp connection's own DNS path. Reject an empty, mixed or prohibited answer. Independently validate the concrete resolved socket address before each connect. |
| `StreamHttpClient`, `StreamCalls`, `HeaderDeadline` | Own separate HTTP/1.1 connections, resolver workers, network calls and header-phase timers. Retire each attempt's pool and cancel its calls on replacement, Pause, Stop and release. |
| `StreamRedirectPolicy` | Revalidate every redirect target and rebuild a small radio header allowlist. |

The URL policy accepts HTTP and HTTPS and arbitrary valid public TCP ports from 1 through 65535. It rejects userinfo, malformed or ambiguous authority, raw whitespace and control characters, backslashes, IPv6 scopes, ambiguous numeric IPs and unsupported schemes. It strips ordinary fragments and preserves encoded signed query data. ASCII paths that the HTTP library would silently normalize are rejected. There is no guessed upgrade of a station URL.

IPv4 denies the reviewed special-purpose IANA table, multicast/reserved ranges and the recorded Azure virtual address. IPv6 uses global-unicast `2000::/3` with the reviewed special-purpose and transition exceptions removed. Reject loopback, private, unique/local, link-local, broadcast, multicast, carrier-grade NAT, documentation, benchmark and listed utility/metadata ranges. Reject localhost, local-use suffixes and single-label names. Parse literal IPs without DNS. DNS has two workers and no waiting queue. Cancellation discards the obsolete answer and interrupts its worker where possible. A platform resolver that ignores interruption can occupy a worker until it returns, while the two-worker limit remains enforced. [IANA IPv4 registry](https://www.iana.org/assignments/iana-ipv4-special-registry) · [IANA IPv6 registry](https://www.iana.org/assignments/iana-ipv6-special-registry)

The connector receives a checked unconnected socket. Both Socket connect overloads route through the guard, and all four connected SocketFactory overloads fail closed. Preserving the logical URL retains the HTTP Host, HTTPS SNI and standard hostname checks. `Proxy.NO_PROXY`, HTTP/1.1 and an independent pool with zero retained idle connections prevent application proxy routing, cross-attempt reuse and HTTP/2 coalescing. Pool retirement runs off the player looper because Android TLS shutdown can perform network I/O. A valid application route cannot control transparent VPN, OS or network-side NAT outside the process. Public ports can lead to HTTP services unrelated to radio. The fixed GET method and bounded sanitized headers reduce cross-protocol exposure. They cannot establish the purpose or integrity of every public service.

Redirects accept 301, 302, 303, 307 and 308. They permit three hops with cycle detection and an 8,192-character Location limit. Relative, same-host and revalidated cross-host redirects are supported. HTTP→HTTP, HTTP→HTTPS and HTTPS→HTTPS are allowed. HTTPS→HTTP fails closed, including stations whose usual secure entry point downgrades. The previous response closes before the next request. Cookies, authorization and referrer headers are dropped. OkHttp's ordinary connection/redirect retries are disabled. Non-success status responses are surfaced inside the network interceptor before OkHttp can perform status follow-ups such as 503 and 421. [Pinned OkHttp follow-up implementation](https://github.com/lysine-dev/okhttp/blob/parent-5.5.1/okhttp/src/commonJvmAndroid/kotlin/okhttp3/internal/http/RetryAndFollowUpInterceptor.kt)

The streaming client sends a short versioned TuneScape User-Agent, uses standard platform TLS and no disk cache, cookies, authentication, user identifiers or tracking. Cleartext permits eavesdropping, server impersonation and on-path substitution of audio or metadata. It reveals the requested station and path, including any query carried by the station. Application state and audit logs omit raw URLs, titles and exception messages containing those data. Future UI can use the current HTTP/HTTPS transport classification.

## Playback ownership and lifecycle

`PlaybackController` provides Play, Pause, Resume, Stop and immutable `StateFlow<PlaybackState>`. The state includes display identity, the phase, user play intent, suppression, actual transport, optional current title and typed failure. Only the owner retains the original `RadioStation` and address. The main-looper `ExoPlayerPlaybackEngine` serializes commands and owns exactly one player. `PlaybackOperations` coordinates authoritative transitions and per-attempt timers. The player uses progressive MP3 and ADTS extractors and platform decoders. AAC-LC is part of the verified profile. Compatible AAC/HE-AAC depends on framing and platform support. HLS, external station-link playlists, Ogg, FLAC, DASH, DRM and artwork remain deferred.

Each new source or retry receives a fresh MediaItem ID. Source errors and transport events are explicitly attempt-owned. Period-bearing Media3 events are matched against their timeline. Period-less source errors are attributed through the source's load policy. Renderer-period ICY attribution uses the existing Media3 metadata renderer and decoder, with publication on the main looper once the operation matches. The renderer clears pending metadata on a period replacement. The title is optional, retains meaningful Unicode, removes controls and bidi formatting and is capped at 256 code points. A catalog station name remains distinct from ICY headers and interleaved StreamTitle. Repeated titles coalesce in StateFlow. No title split, external metadata fetch or artwork lookup is used.

Play validates the source and establishes a new generation as needed. Connecting covers the initial open, Buffering covers format preparation and underruns, and Playing requires the renderer's advancing event together with Media3 reporting active playback. Pause and permanent audio or route loss invalidate the generation and disconnect while preserving selection. Resume validates and opens a fresh live source. Stop clears the selection and metadata and cancels all attempt work, including pending retries. Release stops and clears, removes player and network callbacks, releases the player and closes the pool, cancelable requests, DNS and header timer ownership. No command starts a connection after release.

Audio attributes are `USAGE_MEDIA` and `CONTENT_TYPE_MUSIC`. Media3 handles focus, ducking and becoming-noisy events. A transient suppression can retain a stream for up to five seconds, then the owner disconnects. Permanent loss and output disconnection require a new explicit action. Target SDK 37 inherits foreground focus requirements. The owner listens to default-network callbacks while playback is requested and invalidates the old route on a transition. A replacement attempt uses fresh DNS and pooling within the same retry allowance. Physical Bluetooth/audio focus and cellular/Wi-Fi transitions are still separate verification gates. [Android audio focus](https://developer.android.com/media/optimize/audio-focus)

## Timing, buffering and failures

| Policy | Limit and behavior |
| --- | --- |
| DNS | 3 seconds, two workers with no queued blocking lookups. |
| TCP | 5 seconds per connect, under the preparation deadline. |
| TLS and headers | 6 seconds per exchange, starting before TLS or when HTTP request headers are written. |
| Initial playback | 12 seconds until audio advances. The deadline covers DNS, connection, redirects, header wait and extraction. |
| Read inactivity | 10 seconds. An established stream has no total byte or lifetime deadline. |
| Consecutive retries | Three at 1, 2 and 4 seconds. Stable advancing playback for 60 seconds resets the allowance. |
| Buffer | 1.5 s minimum, 8 s maximum, 750 ms initial start and 1.5 s after a rebuffer. The approximate 2 MiB allocator target guides backpressure. |

Media3 requires minimum buffer duration to cover the rebuffer threshold. The implemented minimum is 1.5 s to retain that threshold. Allocator target bytes are not a hard memory cap. Extractor, transport, renderer and platform-codec buffers are additional memory. Runtime process-level allocation remains unmeasured.

Media3 load retries return `TIME_UNSET`. The operation retries DNS or connection failure, preparation/read timeout, unexpected EOF and eligible 500/502/503/504 responses. A short valid `Retry-After` can lengthen the 503 delay within the 4 s cap. A longer delay or 429 yields a terminal failure with bounded retry information. The operation never retries TLS, destination or redirect policy failures, invalid URLs, unsupported media or decoder errors. A stale cancellation does not publish an error. Timeouts use watchdogs and bounded waits with scheduler tolerance. They cannot interrupt all OS work at exact deadlines.

## Validation and findings

### Build, tests and playback on Android

The required online Gradle build ran with `--no-build-cache`. `clean`, `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleRelease` and `bundleRelease` passed. The final `connectedDebugAndroidTest` passed all 56 cases on API 37. These include the 39 existing cases and 17 new test methods. A clean isolated copy of the exact production sources also passed offline assembleDebug, testDebugUnitTest, lintDebug, assembleRelease and bundleRelease with `--offline --no-build-cache`. The online and offline JVM suites each passed all 170 tests, including the 151 baseline cases and 19 new cases. Build, debug D8 and release R8 evidence is retained. [Tasks and times](../audits/stage-1d2/build.tsv) · [Test counts](../audits/stage-1d2/test-counts.tsv) · [New test cases](../audits/stage-1d2/new-test-cases.tsv)

Earlier runs caught Media3's buffer-duration invariant and Android TLS shutdown I/O on the main looper. The minimum now covers the rebuffer threshold and pool retirement runs on an owned worker. The test fixture also stopped performing an incidental reverse lookup in its URL constructor. The release scenario now measures actual playback position before release and observes the network's closure afterward. The dedicated format tests independently verify decoder counters after Stop.

| Protocol and format | Actual decoder | Startup | Observed position | Rendered output buffers | ICY title |
| --- | --- | ---: | ---: | ---: | --- |
| HTTP MP3 | `c2.android.mp3.decoder` | 217 ms | 126 ms | 27 | Yes |
| HTTPS MP3 | `c2.android.mp3.decoder` | 570 ms | 128 ms | 28 | Yes |
| HTTP AAC-LC | `c2.android.aac.decoder` | 468 ms | 135 ms | 30 | No title sent |
| HTTPS AAC-LC | `c2.android.aac.decoder` | 295 ms | 123 ms | 30 | No title sent |

These emulator values are single-run observations on controlled nonstandard ports. The same suite verified HTTP→HTTPS playback, rejected HTTPS→HTTP, verified separate TLS hostname and CA failures, and confirmed one fresh request after user Resume. Actual Stop canceled response body reading, response header wait, DNS and an unfinished TLS handshake. A shortened 900 ms preparation watchdog canceled its request at 903 ms. A controlled stalled body produced `ReadInactivity`. Actual A→B→A used three Media3 media IDs and retained only current ICY metadata. The catalog TLS regression passed after playback release.

The local test fixture validated the production socket policy against a public-style synthetic address and translated it to the owned loopback service only in test sources. A test-specific trust manager used the generated fixture CA and retained hostname verification. No CA was installed globally. The MP3 and AAC-LC inputs are original generated eight-second tones, byte-identical to the assets from the Stage 1D.1 experiments. The emulator output was muted. Physical-device audible quality, screen-off behavior and all device codecs remain separate questions. [Renderer evidence](../audits/stage-1d2/renderer.txt) · [Stage 1D.1 fixture provenance](STAGE-1D.1.md)

### Public station probes

After the final deterministic Android suite passed, a separate build of the instrumentation runner used the production debug APK to attempt one published direct HTTP stream and one published direct HTTPS stream. Both remained on their original schemes at default ports, initialized an MP3 decoder and reached the production `Playing` state after 2,457 ms over HTTP and 2,240 ms over HTTPS. Both received ICY and closed the operation on Stop. The production Playing state requires an advancing audio event. The separate probe's combined check for its own advance callback and a positive final decoder buffer count was false in both samples. The deterministic fixture tests provide independent rendered-buffer evidence. Audio was muted and was not recorded. Each attempt stopped about 650 ms after entering Playing. No raw stream URLs or metadata were retained. No artwork or station click request was made. [Sanitized public observations](../audits/stage-1d2/public-streams.tsv) · [HTTP provider listening information](https://ftp.wfmu.org/mobile.shtml) · [HTTPS provider listening information](https://somafm.com/groovesalad/directstreamlinks.html)

### Lint coverage

The final online lint returned zero errors and 22 warnings. The Stage 1C archived build and a fresh online run at the Stage 1D.2 baseline both report 20 warnings, including the same Lifecycle warning. The integrated run adds `InsecureBaseConfiguration` for the owner-approved cleartext policy and `NewerVersionAvailable` for a later Guava release outside the approved pin. No checks were suppressed.

Baseline and integrated lint models identify the same Lifecycle Runtime 2.9.4 registry with SHA-256 `34bf6ea82a33bb863aaf29dc9e7969c3424e02f1497466a4e18f63a9aaa899ec`. The registry references `org.jetbrains.kotlin.asJava.elements.KtLightModifierList#getKotlinOrigin(): KtModifierList`, which is unavailable in the approved lint/Kotlin PSI environment. Variant selection, registry bytes and compiler graph comparisons and re-execution showed that the incompatibility is pre-existing. Media3 does not cause the skipped checks. No compatible registry replacement within the approved toolchain and dependency graph was established. Lint skips `UnsafeLifecycleWhenUsage` and `RepeatOnLifecycleWrongUsage`. Manual review found no corresponding Lifecycle calls in the application source. The command lifecycle has behavioral tests, with the missing static coverage still requiring owner review. [Lint findings](../audits/stage-1d2/lint.tsv) · [Registry comparison](../audits/stage-1d2/lint-registries.tsv)

### Production package footprint

| Package | Stage 1C bytes | Stage 1D.1 diagnostic bytes | Stage 1D.2 bytes |
| --- | ---: | ---: | ---: |
| Debug APK | 12,675,126 | 15,521,235 | 15,570,987 |
| Unsigned release APK | 1,555,327 | 2,918,598 | 2,951,914 |
| Release AAB | 2,645,245 | 4,791,226 | 4,830,275 |

The release minifier reports R8 9.5.29 with minimum API 24. Verified DEX output retains the production engine, transport, Media3 progressive player path and Guava address parser. The existing shrinker scope and untouched UI mean the production path is present in the package but is not instantiated on application launch. No production package contains test-server or TLS-test classes, fixture tones, test private keys, a public probe, FFmpeg or additional native library. [Package comparisons](../audits/stage-1d2/packages.tsv) · [R8 path](../audits/stage-1d2/r8-path.tsv)

Online and offline debug APKs were byte-identical. The release APK and AAB differed only in the embedded version-control metadata when comparing uncompressed entries. The offline build used an isolated source copy. [Reproducibility comparison](../audits/stage-1d2/package-reproducibility.tsv)

### Startup privacy

The final APK cold launch, run A4, showed the unchanged Compose greeting without an app exception. During 30.027 s, the app UID received and sent 0 B including zero delegated-tag bytes. The Wi-Fi observation had 15,814 IPv4 TCP/UDP packets and no Radio Browser DNS/SNI matches. The 43 app trace markers showed no app font-provider query and no app-to-Play Services Binder transaction. No stream connection, metadata request or other unexplained application-attributed traffic was observed. The earlier capture of the same APK had no attributable traffic but did not verify the greeting. The idle control captured device background traffic. The instrumentation and public probes were performed after or outside privacy windows. No Startup initializer was added. These observations apply to the observed emulator windows. [Cold-start evidence](../audits/stage-1d2/startup.tsv)

## Acceptance criteria and remaining work

| Mandatory criterion | Status | Evidence |
| --- | --- | --- |
| Media3 1.11.1 integrated | PASS | Exact version-catalog modules and runtime exports. |
| Patched Guava 33.7.2-android selected | PASS | Gradle dependency constraint and resolved binary SHA-256. |
| Vulnerable Guava selection absent | PASS | Rejected default artifact does not occur in the selected graph. |
| Expected dependency graph verified | PASS | 21 exports match the patched Stage 1D.1 candidate byte for byte. |
| FLOSS licensing maintained | PASS | Verified Apache-2.0 provenance for the selected additions. |
| GPL-3.0-only compatibility maintained | PASS | Project license and upstream attributions preserved. |
| No proprietary runtime SDKs | PASS | Selected runtime and package inspection. |
| No mandatory Google Play Services | PASS | Selected runtime has no mandatory Play Services dependency. |
| Android HTTP compatibility configured | PASS | Platform XML refers to system trust and protects Radio Browser. |
| HTTP playback actually verified on Android | PASS | MP3 and AAC-LC on the API 37 fixture. |
| HTTPS playback actually verified on Android | PASS | MP3 and AAC-LC on the API 37 fixture. |
| Nonstandard radio server ports verified | PASS | Logical URL, actual socket and HTTP Host used the fixture TCP ports. |
| MP3 playback verified | PASS | Platform MP3 decoder and advancing audio output. |
| AAC-LC playback verified | PASS | Platform AAC decoder and advancing audio output. |
| Public destination policy verified | PASS | Numeric ranges, address families, literals and DNS response tests. |
| Private-address rejection verified | PASS | Private IPv4, mapped IPv6 and local-scope coverage. |
| DNS rebinding mitigation verified | PASS | Same DNS resolves the guarded route and a new private answer fails. |
| Actual socket destination guard verified | PASS | Direct socket checks and connected overload rejection. |
| Redirect limits verified | PASS | Three permitted hops, excess and cycles rejected. |
| HTTP-to-HTTP redirect policy verified | PASS | Same-origin relative HTTP hop. |
| HTTP-to-HTTPS redirect policy verified | PASS | Actual Android playback after validated upgrade. |
| HTTPS-to-HTTPS redirect policy verified | PASS | Revalidated TLS loopback fixture on exact logical host and SNI. |
| HTTPS-to-HTTP downgrade rejected | PASS | Android rejects downgrade before any HTTP request. |
| Catalog remains HTTPS-only | PASS | Existing request builder, mirror checks and TLS-only path. |
| Catalog security regression suite passed | PASS | Existing socket suite and explicit HTTP-allowance regression. |
| Single ExoPlayer owner implemented | PASS | One ExoPlayer with main-looper ownership. |
| Immutable playback StateFlow implemented | PASS | Immutable snapshots from one state owner. |
| Play verified | PASS | Renderer and active playback observed on both schemes. |
| Pause disconnect verified | PASS | The active body closes and the attempt is retired. |
| Resume reconnect verified | PASS | A different media generation starts a fresh request. |
| Stop cancellation verified | PASS | Preparation, body cancellation, invalidated DNS and TLS negotiation. |
| A to B to A verified | PASS | Actual Media3 play and metadata events for three identified operations. |
| Stale callbacks rejected | PASS | Obsolete generations do not publish state, retry or metadata. |
| Bounded retries verified | PASS | Virtual stopwatch, 1/2/4 s, exhaustion and stable reset. |
| Initial preparation deadline verified | PASS | Virtual 12 s deadline and shortened real Android test. |
| Read inactivity handling verified | PASS | Controlled stalled body yields typed failure. |
| ICY metadata verified over HTTP | PASS | Controlled interleaved MP3 ICY. |
| ICY metadata verified over HTTPS | PASS | Controlled interleaved MP3 ICY over TLS. |
| Metadata generation ownership verified | PASS | Renderer-period tagging and switch regression. |
| Audio focus behavior implemented | PASS | Standard Media3 focus/noisy behavior and deterministic state tests. |
| Resource cleanup verified | PASS | Attempt, socket, pool, timers and foreground observer ownership verified. |
| Release verified | PASS | Android release closes a real player and its connection. |
| Existing 151 JVM tests preserved | PASS | Stage 1C JVM suite passed. |
| Existing 39 Android tests preserved | PASS | Stage 1C instrumentation suite passed. |
| New deterministic tests passed | PASS | Policy and state tests. |
| Actual Android playback tests passed | PASS | Actual engine, platform audio renderers and local controlled infrastructure. |
| Debug build passed | PASS | D8 and debug package. |
| Release build passed | PASS | Unsigned release built. |
| AAB generation passed | PASS | Release AAB generated. |
| R8 validation passed | PASS | Release minification and production path inspection. |
| Zero Lint errors | PASS | No Lint error. |
| Lint coverage regression investigated | PASS | Confirmed pre-existing Kotlin PSI incompatibility and manual source review. |
| Offline build passed | PASS | Clean offline build and JVM suite. |
| Production package isolation verified | PASS | No test-only classes, test URLs/assets or external codecs in production packages. |
| Startup privacy preserved | PASS | Final APK capture and background device control. |
| Existing domain models preserved | PASS | Domain source untouched. |
| Existing repository preserved | PASS | Catalog repository source untouched. |
| Existing production UI preserved | PASS | MainActivity and Compose source untouched. |

### Separately tracked items

| Item | Status | Scope |
| --- | --- | --- |
| Public HTTP station playback | PASS | MP3 reached Playing over HTTP. ICY and Stop closure observed. |
| Public HTTPS station playback | PASS | MP3 reached Playing over HTTPS. ICY and Stop closure observed. |
| Actual API 24 runtime | NOT VERIFIED | No installed API 24 image was used. |
| Physical-device audible playback | NOT VERIFIED | Muted emulator renderer evidence only. |
| Physical-device audio focus | NOT VERIFIED | Standard focus configuration and deterministic command state tested. |
| Physical-device network transitions | NOT VERIFIED | Lifecycle transition tested with a deterministic callback. |
| Exact buffer memory measurements | NOT VERIFIED | Configured target and allocator behavior assessed, no process allocation measurement. |
| Remaining Lint coverage exception | BLOCKED | Existing Lifecycle checks require a compatible registry/toolchain and owner review. |
| WAKE_LOCK permission disposition | PASS | Removed by manifest merger and foreground playback passed. |
| Background playback | NOT VERIFIED | Planned for Stage 1D.3. |
| MediaSessionService integration | NOT VERIFIED | Planned for Stage 1D.3. |
| HLS and additional formats | NOT VERIFIED | Deferred with playlist and nested-resource review. |
| Independent F-Droid build | NOT VERIFIED | Separate distribution test. |
| Distribution-wide licensing review | NOT VERIFIED | Selected code artifacts audited. Distribution review is separate. |
| Future artwork security | NOT VERIFIED | Deferred with artwork retrieval. |
| Live popular-station catalog access | BLOCKED | Stage 1C live discovery problem remains open. |
| Existing Gradle buildscript Guava | BLOCKED | 33.4.0-jre remains under the explicit toolchain preservation requirement. |

Stage 1D.3 should introduce MediaSessionService only after approving its resolved module, manifest and controller authorization. Move the same owner into the service, verify system controls and foreground notification behavior and retain this transport boundary. The remaining Lifecycle static-analysis exception requires owner review.
