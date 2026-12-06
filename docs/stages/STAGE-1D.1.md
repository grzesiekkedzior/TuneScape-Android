# Stage 1D.1 — Media3 audit and stream security architecture

Audit date: 2026-12-06. Branch: `feature/architecture-foundation`. Stage 1C baseline: `e4f6f6292196900610ff49850611529d1ab4c0fb` with a clean worktree. The experimental build, test sources, generated audio, certificate material and binaries remain outside the tracked project.

## Recommendation

Evaluate the first playback implementation with **AndroidX Media3 1.11.1**, `media3-exoplayer` and `media3-datasource-okhttp`, all from Google Maven. **Reject the default resolved graph.** It selects vulnerable Guava `33.3.1-android`. Use a documented Gradle constraint on `33.7.2-android` for the candidate, review its related dependency selections and obtain owner approval before any production integration. Use direct progressive HTTPS streams, an explicitly bounded MP3/ADTS extractor set and a dedicated streaming client. Defer HLS, station-link playlists and background playback. Catalog acceptance and playback permission are separate decisions.

## Baseline and version selection

The isolated build used the Stage 1C configuration with Kotlin/KGP and the Compose compiler at 2.4.21, Gradle and Wrapper 9.9.3, Eclipse Temurin 25.0.5.1+2, AGP 9.5.3, D8/R8 9.5.29, Compose BOM 2026.02.01, Gson 2.15.0, OkHttp 5.5.1, Okio 3.18.1, Coroutines 1.9.0, AndroidX Startup 1.2.0 and transitive Kotlin Serialization Core 1.7.3. Application JVM target is 11, minimum SDK 24, compile and target SDK 37. Application ID is `io.github.grzesiekkedzior.tunescape` and the project remains GPL-3.0-only.

Preparation covered the repository instructions, README, third-party notices, architecture and prior Stage 1A–1C decisions. The inspected domain contract keeps catalog operations and station URL selection independent from playback. The existing `validatedCatalogUrl` is a syntax baseline, and the Radio Browser API client and its local TLS fixtures informed the streaming work. The baseline consent and font/Startup configuration are the source of truth for startup comparisons. [Architecture](../ARCHITECTURE.md) · [Stage 1C](STAGE-1C.md)

The AndroidX release index, Google Maven metadata and the upstream source tag agree on 1.11.1 as the latest stable version on the audit date. It shipped September 10, 2026, following 1.11.0 on August 5 and the earlier 1.10.1 stable line. 1.11.1 is the maintenance release on the current stable line, whose exact integrated graph is assessed here. The earlier stable line would require a separate graph, security and playback audit. The 1.12.0 prerelease line was excluded. Known issue reports include progressive seek/retry behavior, audio-only HLS transport-stream startup and preload behavior. Keep the MVP at the live edge and omit preload, seeking and HLS. The standard platform-decoder and dedicated OkHttp route avoids an external codec dependency. [AndroidX release notes](https://developer.android.com/jetpack/androidx/releases/media3) · [Google Maven metadata](https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer/maven-metadata.xml) · [1.11.1 source](https://github.com/androidx/media/tree/1.11.1) · [Progressive issue](https://github.com/androidx/media/issues/3440) · [HLS issue](https://github.com/androidx/media/issues/2583) · [Preload issue](https://github.com/androidx/media/issues/3445)

### Modules and exact proposed catalog

| Artifact | Decision |
| --- | --- |
| `media3-exoplayer` | Direct. Provides the player, progressive media source and framework decoder integration. |
| `media3-datasource-okhttp` | Direct. Injects the audited streaming Call.Factory. |
| `media3-common`, `media3-datasource` | Transitive. Supply common contracts and data-source primitives. |
| `media3-extractor`, `media3-container`, `media3-decoder`, `media3-database` | Transitive. Includes the existing MP3 and ADTS extractors. No separate progressive extractor artifact required. |
| `media3-session` | Stage 1D.3 only. Audit its complete selected graph and service manifest before adding it. |
| `media3-exoplayer-hls` | Optional and deferred. Audit its complete graph and every nested fetch before adding it. |
| UI, DASH, advertising/IMA, Cast, DRM extensions, FFmpeg and external codecs | Excluded. |

```toml
[versions]
media3 = "1.11.1"
guava = "33.7.2-android"

[libraries]
androidx-media3-exoplayer = { module = "androidx.media3:media3-exoplayer", version.ref = "media3" }
androidx-media3-datasource-okhttp = { module = "androidx.media3:media3-datasource-okhttp", version.ref = "media3" }
guava = { module = "com.google.guava:guava", version.ref = "guava" }
```

Declare the two Media3 aliases as `implementation` and place `implementation(libs.guava) { because("CVE-2026-102554") }` inside `constraints`. This is a declared candidate selection, without forcing a version or excluding artifacts. Check the resolved graph on every affected classpath before accepting it.

## Radio compatibility

“Documented” covers the pipeline or codec profile. The runtime result applies to the installed API 37 emulator. Device codecs, operating-system updates and the origin server still determine end-to-end playback. [Media3 formats](https://developer.android.com/media/media3/exoplayer/supported-formats) · [Android media formats](https://developer.android.com/media/platform/supported-formats)

| Format or protocol | Media3 path and module | Decoder | Metadata | Executable scope | MVP |
| --- | --- | --- | --- | --- | --- |
| Progressive MP3 | Progressive over HTTP(S), `Mp3Extractor` | Platform MP3 | ICY headers/title, optional ID3 | Decoded and rendered on API 37 | Include via HTTPS |
| AAC-LC | Progressive ADTS, `AdtsExtractor` | Platform AAC-LC | ICY when transported, optional ID3 | Decoded and rendered on API 37 | Include via HTTPS |
| Generic AAC, HE-AAC | ADTS for compatible framing and profile, extractor and platform renderer | Platform HE-AAC v1/v2 and correct profile signaling | ICY when transported | HE-AAC and other AAC framing unexecuted | Allow through the ADTS path with a codec failure on unsupported combinations |
| Ogg Vorbis / Ogg Opus | Ogg extractor in `media3-extractor` | Platform Vorbis / Opus | Container comments and transport metadata are separate | Unexecuted | Defer |
| FLAC | FLAC extractor in `media3-extractor` | Platform FLAC, device limits apply | Container metadata, ICY if transported | Unexecuted | Defer, keep native extension excluded |
| Progressive transport, Icecast, SHOUTcast-compatible | `ProgressiveMediaSource` over standard HTTP response framing. The server name does not select the decoder | From payload | ICY headers and interleaving when provided | Controlled standard HTTPS and interleaved title verified. Legacy nonstandard ICY status lines and public servers unexecuted | Include standard HTTPS responses only |
| HLS audio | `media3-exoplayer-hls`, master/media manifests, TS or fMP4 and supported audio samples | From selected rendition | Timed metadata through its own HLS path, ICY parity unverified | Unexecuted | Defer |
| M3U / PLS and station-link M3U8 | Separate application resolver required. Treat HLS M3U8 as HLS by content and context | From selected child | Playlist entry text is a hint, current title comes from playback | Unexecuted | Defer |
| Unknown or misleading Content-Type | Progressive extractors sniff bytes. Keep the audio-only allowlist and reject unrecognized content | From successfully identified payload | ICY may independently identify transport metadata | MP3 verified with application/octet-stream. Non-media advertised as audio/mpeg was rejected | Include supported payloads |

API 24 remains a runtime gap. The Android table lists MP3, AAC LC/HE, Vorbis, Opus decoding and FLAC with profile, framing and format qualifications. Test real API 24 MediaCodec behavior, sample rate/channel limits, TLS/provider behavior and Android cleartext enforcement before claiming that device coverage. API 37 uses the emulator's codecs. Physical hardware decoders, Bluetooth routes and audio focus can behave differently.

## Dependency, integrity, licensing and security

The default graph adds eight Media3 modules, ExifInterface 1.3.6, Guava 33.3.1-android and failureaccess 1.0.2. Its Guava dependency replaces the independent `listenablefuture:1.0` selection with the empty compatibility shim `9999.0-empty-to-avoid-conflict-with-guava` on affected classpaths. The patched candidate selects Guava 33.7.2-android and failureaccess 1.0.3 and upgrades JSpecify 1.0.0 to 1.0.1 where selected. ExifInterface is runtime-only in the app and JVM test configurations. On Android test runtime the changed selections are the shim and JSpecify, with Media3 supplied by the tested app. The 21 exports include artifact comparisons for app, JVM and Android test compile/runtime plus root/app buildscript, Kotlin and Compose compiler plugin graphs. Buildscript/compiler exports are byte-identical to Stage 1C. Existing Kotlin, coroutines, OkHttp, Okio, Startup and Serialization selections are preserved. [Graph changes](../audits/stage-1d1/graphs.tsv)

The exact Media3 AARs declare minimum API 23 and compile SDK 36. They contain class-file major 52, corresponding to Java 8. Guava Android also uses major 52. Failureaccess and JSpecify include module descriptor class-file major 53 alongside Java 8 implementation classes. The Java/Kotlin JVM target 11, compile SDK 37 and AGP 9.5.3 process these inputs. Relevant runtime surfaces include Android MediaCodec/AudioTrack and guarded platform APIs in Media3 `Util` and `NetworkTypeObserver`. The candidate needed no new core-library desugaring dependency and existing D8 processing was used. Successful D8, R8 and API 37 execution establish the measured compatibility cases. [AAR and bytecode evidence](../audits/stage-1d1/bytecode.tsv) · [AndroidX stable min SDK history](https://developer.android.com/jetpack/androidx/releases/media3#1.9.0)

Each added or changed coordinate, plus the two deferred Media3 artifacts as artifact-only previews, has publisher URL, POM licensing evidence, available binary, source and metadata hashes and publisher integrity comparison in the integrity inventory. The classpath artifact checks tie downloaded binaries to Gradle's selections. Upstream Media3 uses the matching GitHub tag. AndroidX ExifInterface provenance is its Google Maven source artifact and AndroidX release documentation. Guava/failureaccess and JSpecify provenance is their published Maven coordinates, source archives and tagged or release metadata. The compatibility shim contains no classes and has no published source JAR. The archive review records bundled files and source attributions. [Artifact integrity](../audits/stage-1d1/integrity.tsv) · [ExifInterface releases](https://developer.android.com/jetpack/androidx/releases/exifinterface) · [Guava releases](https://github.com/google/guava/releases) · [JSpecify releases](https://github.com/jspecify/jspecify/releases)

The audited artifacts are FLOSS, with Apache-2.0 publisher metadata and corroborating source and archive evidence. Preserve applicable upstream copyright and attribution and Apache license texts with later distribution. The Apache 2.0 license is compatible with GPLv3. No new native codec binaries, FFmpeg, proprietary runtime blobs, third-party crypto provider, Play Services, paid service, advertising, telemetry or analytics SDK appeared in the candidate. Media3 supplies Java/Kotlin media parsers and local event listeners. Android supplies platform codecs and system TLS. Separate code-license compatibility from codec patent, jurisdiction, distribution-channel and F-Droid build obligations. Prepare the version-specific notices and reproducible public source build before distributing a production integration. [License evidence](../licenses/stage-1d1/README.md) · [Apache Software Foundation GPL compatibility](https://www.apache.org/licenses/GPL-compatibility.html) · [F-Droid inclusion policy](https://f-droid.org/en/docs/Inclusion_Policy/)

**CVE-2026-102554** affects the naturally resolved Guava via Java native deserialization memory exhaustion. The published advisory lists the patched version and OSV independently matched the old coordinate. Java object deserialization and the proposed MP3, ADTS and ICY parsing paths are separate. The audit makes no whole-app reachability assumption and treats the natural graph as blocked. The patched selection had no reported match in the observed OSV queries. The other inspected coordinates and AndroidX Media security page yielded no identified applicable advisory at review time. Registry coverage is incomplete and is only one part of release acceptance. Android's November 2026 bulletin separately addresses a platform media codec CVE-2026-58933. Device patch levels remain outside the app's dependency graph. [Guava advisory](https://github.com/google/guava/security/advisories/GHSA-xxph-c9ww-hj94) · [Fixed Guava release](https://github.com/google/guava/releases/tag/v33.7.2) · [AndroidX Media advisories](https://github.com/androidx/media/security/advisories) · [Android security bulletin](https://source.android.com/docs/security/bulletin/2026/2026-11-01/) · [OSV results](../audits/stage-1d1/osv.tsv)

Untrusted audio remains input to parsers and device codecs. Restrict on-wire formats and suppress unneeded artwork and in-band ID3 processing where extractor flags allow. Preserve ICY titles through the metadata path. Treat malformed audio, malformed or oversized auxiliary resources and policy violations as bounded terminal failures. Enforce limits and cancellation before optional resource parsing and avoid logging query strings, raw stream URLs or untrusted metadata. Metadata and timeout policies below mitigate selected denial-of-service paths. OS security updates remain necessary for device codec vulnerabilities.

## Stream networking and transport

| Property | Media3 DefaultHttpDataSource | Media3 OkHttpDataSource with a dedicated OkHttp client |
| --- | --- | --- |
| TLS | Platform HTTPS connection and normal identity checks | Keep Android trust, hostname verification, SNI and TLS policy. Fixture trust was local to the test client |
| Redirects | Built-in same/cross-protocol behavior, options around protocol changes | Disable automatic redirects and add a single audited, bounded redirect policy before the data source receives a response |
| Timeout control | Connect/read settings | Connect/read/write settings, inactivity and an explicit application preparation deadline. Bound DNS separately |
| DNS and actual route | Uses platform lookup and platform routing with insufficient injected route control for this boundary | Inject validating `Dns`, direct proxy policy and a guarded actual socket connect. Maintain original logical origin |
| Pooling and proxies | Platform connection management | Dedicated pool, explicit `Proxy.NO_PROXY`, HTTP/1.1 initially and deterministic retirement on session/network changes |
| ICY and HLS | Progressive ICY above transport. Can supply a data source to HLS | Same. Any future HLS fetch uses the same policy for its entire child-resource graph |
| Cancellation | Close/interrupt around the platform connection | Media3 adapter cancels its pending enqueue call when the open wait is interrupted. Also track owned calls and cancel explicitly during an active body read or teardown |
| Cost | Smaller adapter configuration | Extra policy code plus one already audited HTTP client, with testable DNS, socket, redirect and cancellation boundaries |

Select the dedicated OkHttp variant. Share audited version pins with the catalog while keeping separate client settings, resource ownership, pool, call registry and deadlines. Disable cookie persistence, authentication, sensitive-header forwarding, automatic retries, application proxy selection and raw-IP URL rewriting. Use a short application product User-Agent without stable identifiers and send ICY negotiation only where applicable. Log only sanitized finite outcomes. [Media3 network stacks](https://developer.android.com/media/media3/exoplayer/network-stacks) · [Pinned adapter source](https://github.com/androidx/media/blob/1.11.1/libraries/datasource_okhttp/src/main/java/androidx/media3/datasource/okhttp/OkHttpDataSource.java)

**Policy A, HTTPS only, is the MVP.** HTTP-only stations can appear in the catalog and receive a clear unavailable-to-play result. The lost station fraction was not measured. Avoid guessing an upgraded endpoint. Policy B could permit a maintained set of named hosts via an explicitly approved static Android network-security configuration, with new review of downgrade and privacy risks. Policy C could allow a user choice only within such a preapproved host set. A user preference cannot dynamically extend the Android platform policy to arbitrary catalog hosts. API 24–27 require an application scheme check because the target-dependent platform default does not establish a uniform guarantee across old OS versions. On current Android, target 37 benefits from the platform cleartext default, with the same application enforcement. No raw-socket cleartext workaround or global opt-in. Cleartext discloses listening activity and lets on-path parties replace audio and metadata. Reassess Google Play declarations and F-Droid privacy disclosures if a named exception policy is ever approved. [Android network security configuration](https://developer.android.com/privacy-and-security/security-config) · [F-Droid inclusion policy](https://f-droid.org/en/docs/Inclusion_Policy/)

## Destination, DNS and proxy policy

Validate the original URL before OkHttp canonicalizes it, using the existing catalog URL validation as a syntax baseline with playback-specific restrictions. Require HTTPS, port 443, a valid DNS hostname or canonical permitted literal, and no credentials, whitespace, controls, backslashes, IPv6 scope identifiers or alternate numeric IPv4 forms. Strip an ordinary fragment before networking. Reject localhost, single-label DNS names and local-use suffixes including `.localhost`, `.local`, `.internal`, `.home.arpa` and `.lan`. Parse and classify address bytes and normalize IPv4-mapped IPv6 before applying IPv4 rules. Reject unspecified, loopback, private/unique-local, link-local, multicast, broadcast, CGNAT, reserved and special-purpose address space. Use IANA IPv4 special-purpose entries as a conservative deny list with the multicast/reserved blocks and provider utility exclusions, and restrict IPv6 initially to currently allocated global-unicast `2000::/3` space with IANA special-purpose, documentation and transition ranges removed. Conservatively denied exceptions can make some otherwise reachable stations unavailable. Keep a versioned reviewed range table with boundary tests. [IPv4 registry](https://www.iana.org/assignments/iana-ipv4-special-registry) · [IPv6 registry](https://www.iana.org/assignments/iana-ipv6-special-registry) · [RFC 6761 special-use DNS names](https://www.rfc-editor.org/rfc/rfc6761)

Resolve within the same OkHttp call route and reject empty, over-budget or mixed public/prohibited answers as a whole. A separate preflight lookup would leave a check-to-connect gap. Independently validate the concrete resolved socket address before every new `connect()`, reject unresolved destinations and preserve the original hostname for HTTPS identity. Keep direct connections only. Exclude application proxies, avoid HTTP/2 coalescing by limiting the MVP to HTTP/1.1 and bound and retire the dedicated pool when stream ownership or the active network changes. Close or discard older routes after policy changes. Validate route and peer evidence in tests. Production must never contain the fixture route translation. Socket checks enforce the selected IP in the app process. Transparent OS/VPN routing or network-side NAT beyond that socket boundary needs separate platform controls and cannot be inferred from this experiment. Reject or re-evaluate atypical routing environments if the required boundary cannot be demonstrated.

## Redirect and resource policies

Handle redirects for the stream client in one layer before a response body reaches Media3. For each eligible 301/302/303/307/308, close the previous body, bound and validate Location, resolve relative paths against the previous validated URL, run the original URL and route policy again, and record normalized URLs for cycle detection. Allow three redirects within the shared startup deadline, including cross-host HTTPS only after revalidation. Count each hop because radio aliases and CDN handoff commonly need a small chain. Reject HTTP starting URLs, HTTPS downgrade, HTTP-to-HTTP, unsupported schemes, userinfo, malformed locations and prohibited addresses. HTTP-to-HTTPS would only be reachable under approved policy B/C following full HTTP-hop validation. Rebuild safe request headers on cross-host handoff. Do not copy cookies, authorization, referrers or other origin-specific headers.

The MVP opens direct audio only. Optional ordinary M3U/M3U8 station lists and PLS should use a separate finite resolver with 64 KiB decoded bytes, at most 32 entries, depth one, normalized cycle detection and a fixed startup/cancellation budget. Resolve relative children against their validated response URL and allow HTTPS only. Fail closed on malformed or overflowing documents and select a bounded number of candidates.

HLS is a separate adaptive transport. A future HLS master must apply the same URL, DNS, socket and redirect policy to media manifests, segments, initialization resources and keys. Initial review limits are 256 KiB decoded and 512 entries per playlist, bounded nesting and live refresh/retry concurrency, 16 MiB per segment or initialization resource subject to profile measurements, and a 16-byte AES-128 key only after explicit feature approval. Bound decompression and each resource deadline. Reject unsupported schemes, DRM or encryption modes outside the accepted profile, loops and policy errors. Cancel the entire resource group on generation removal. Reassess include/variant selection, LL-HLS and playlist growth with controlled network tests before approving this extension.

## Stream lifetime and reconnect

| Phase | Initial proposed limit |
| --- | --- |
| DNS | 3 s, at most two resolver workers and bounded queue. Discard late completions and prevent a stuck resolver from creating unbounded work |
| TCP connect | 5 s per connection, within the shared preparation deadline |
| TLS and response headers | 6 s combined within startup, with explicit phase watchdog and cancellation |
| Initial playback advancing | 12 s from the accepted Play command, across DNS, redirects, TLS, response and extractor preparation |
| Read inactivity after startup | 10 s of no progress, independent of total lifetime |
| Reconnect | Up to three consecutive attempts after a recoverable failure, at 1, 2 and 4 s with a 4 s cap. Reset only after 60 s of stable advancing playback |
| Buffer | Target approximately 1–2 MiB with backpressure, a 1 s minimum and 8 s maximum buffered duration, start at 750 ms and rebuffer at 1.5 s. Validate allocation bounds and renderer overhead on devices |
| Metadata and ancillary work | ICY payload up to 4,080 bytes per block, display up to 256 Unicode code points, one active stream generation and explicitly bounded DNS/optional auxiliary work |

Use a preparation watchdog and an inactivity timeout, without a total-byte or total-lifetime cutoff for continuous audio. Integrate with Media3 load-error handling so only one layer performs retries. Reconnect for transient I/O failure or unexpected EOF. Never retry TLS identity, destination policy, unsupported format, or parse failures automatically. Do not retry on Pause, Stop, release or supersession. Delay limits balance startup and dead-station feedback against temporarily poor connections. Bounded short buffers and attempts limit memory, cellular data and battery use. A Wi-Fi transition may reprepare via a new pool within the same retry allowance. Validate timing on a delayed controlled server and with network changes before release.

## Metadata and playback state

Consume `Player.Listener.onMetadata` entries for in-band `IcyInfo` and read supported `IcyHeaders` separately. Media3 understands interleaved blocks and upstream decoder handling uses UTF-8 with ISO-8859-1 fallback. Retain the selected domain station ID and station name separately from nullable current track display text. Missing or malformed metadata is ignorable, with station name as display fallback. Strip unsafe control and bidi formatting characters, cap display length by code point and retain unsplit text when artist/title separation has no reliable signal. Clear current track on Stop, user Pause and station change. Accept metadata only for the active load generation. No artwork or other lookup. [Pinned ICY decoder](https://github.com/androidx/media/blob/1.11.1/libraries/extractor/src/main/java/androidx/media3/extractor/metadata/icy/IcyDecoder.java)

Use one immutable `PlaybackState` snapshot exposed as `StateFlow`, with selected station, playback phase, user play intent, suppression reason and nullable bounded metadata. Use a sealed phase for `Idle`, `Connecting`, `Buffering`, `Playing`, `Paused`, `Stopping` and `Error`. Keep playback operation identity inside the owner. Derive a snapshot from Media3 events on its application looper, where command serialization and grouped `onEvents` reads avoid inconsistent combinations. `STATE_IDLE` can mean pre-prepare, released/cleared or failure, so preserve the owner phase and typed error. `STATE_BUFFERING` maps to Connecting until playback first advances, then to Buffering. `STATE_READY` with actual `isPlaying` becomes Playing. A false `playWhenReady` or suppression needs its own intent/reason evaluation. A player error takes precedence over the subsequent Idle callback. `STATE_ENDED` is unexpected EOF for live radio and uses the finite reconnect budget.

Use one player and at most one active operation. On accepted Play, allocate a monotonically increasing generation, validate the URL, prepare one uniquely identified MediaItem, and start scoped call, retry and deadline tracking. Bind media IDs, timeline/load events and analytics EventTime to that generation before updating state. Reject any event if attribution cannot be established. On A→B→A, the two A operations have different generations even with identical station UUIDs. Invalidate the old generation before canceling its calls and issuing a new prepare. Repeated Play for the same active operation is idempotent and repeated Stop is safe. Stop while connecting/buffering cancels and clears the item; Pause while connecting cancels and retains the selection. Play of a new station while paused starts a new operation. Stale errors, metadata and transitions cannot publish. Release invalidates the owner, unregisters listeners, cancels work and releases the player and connection resources on their owner thread.

User Pause disconnects and Resume creates a fresh live operation for the selected station. Retaining the paused connection wastes data and may accumulate lag and stale metadata. Bounded pause buffering adds semantics and resource costs that are unnecessary for the first implementation. No time shift or recording.

## Audio focus and Stage 1D.3 service

Stage 1D.2 uses one foreground application playback owner with `USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`, Media3-managed audio focus and audio-becoming-noisy handling. Keep user pause intent separate from transient focus loss. Allow platform ducking, suppress for transient losses such as incoming calls, and end automatic recovery on permanent focus loss, noisy route disconnection or user pause/stop. A brief bounded transient interruption can retain the stream, with disconnect on timeout. Model speaker/Bluetooth changes through Android routing and let the platform select the route. Target 37 inherits the target-35+ requirement to be on top or own a foreground service when requesting focus. Stage 1D.2 does not promise screen-off, task removal or persistent background playback. Set `WAKE_MODE_NONE` explicitly. The exact 1.11.1 source also initializes the builder in that mode. Use no battery-opt-out prompt or permanent wake lock. [Android audio focus](https://developer.android.com/media/optimize/audio-focus) · [Pinned player builder](https://github.com/androidx/media/blob/1.11.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/ExoPlayer.java)

Stage 1D.3 moves the single owner, ExoPlayer and MediaSession into a `MediaSessionService`. An application `PlaybackController` keeps `RadioStation` IDs in its interface and makes Media3 details local to the service/adapter. The UI binds a lifecycle-scoped MediaController and observes the service's authoritative state. The service publishes a system media notification with authorized transport controls for lock screen and Bluetooth media buttons. On Android 13+, media-session notifications get the system exemption described in the notification guidance. Add only the approved media playback foreground-service type, `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`; start only on a user-initiated path/lawful system control. Decide service export explicitly. Begin non-exported for the app connection and verify platform controls delivered through the session. If a discoverable exported service is required, review it first. Allow internal station selection only from verified application identity, authorize trusted system controller transport commands narrowly via verified UID/package and `ControllerInfo.isTrusted`, and reject remote URL/queue injection, custom commands and arbitrary items. Read-only connect information is a separate privilege.

Opening the UI alone never starts playback. Task removal may retain user-started, ongoing foreground playback; otherwise stop and release. Recreation or process death starts idle without boot-time playback. Later resumption is an explicit user/system command and revalidates the station using the same policy. Release the session, player, notifications and calls on destroyed or inactive paths. Decide any wake mode only after screen-off/Wi-Fi measurement, scope it to an active session and avoid battery-optimization exemptions. [Media3 background playback](https://developer.android.com/media/media3/session/background-playback) · [Controller trust API](https://developer.android.com/reference/androidx/media3/session/MediaSession.ControllerInfo) · [Foreground service type](https://developer.android.com/develop/background-work/services/fgs/service-types#media) · [Notification permissions](https://developer.android.com/develop/ui/compose/notifications/notification-permission)

## Implementation plan and owner decisions

**Stage 1D.2.** Approve the exact artifact and graph candidate first. Establish `playback` for a domain-facing `PlaybackController`, immutable playback state and single Media3 adapter, with stream policy and ownership under `playback.stream`. Leave catalog repositories and domain entities unchanged. Implement and test original URL validation, byte-range checks, direct verified DNS and real socket enforcement, manual redirect handling, Call ownership, phase watchdogs, bounded retry/buffering and generation-tagged ICY. Run deterministic JVM tests for policy and state transitions, then Android HTTPS fixture tests for actual routes, cancellation while opening and reading, A→B→A callbacks and malformed MP3/ADTS. Verify build, minimized packages, startup privacy and exact resolved dependencies before integrating.

**Stage 1D.3.** Reaudit `media3-session` at the selected version, its graph and merged components. Move the owner into the service, bind through MediaController, enforce command authorization, add only the approved service declaration and permissions, and verify notification/lock-screen/headset controls, foreground promotion, task removal, process recreation and cleanup on API 37 and a physical device.

**Owner decisions.** Approve the exact two Media3 declarations, the Guava constraint and associated graph changes, and decide whether to retain or explicitly remove the transitive `ACCESS_NETWORK_STATE` and `WAKE_LOCK` declarations after current runtime needs are verified. Approve Stage 1D.3's service permissions/export and controller contract separately. Cleartext exceptions, optional codecs, HLS and playlist resolution, additional emulator images, independent distribution build work and codec distribution decisions are outside the approved production scope of this stage.

## Runtime, build and acceptance results

### Isolated playback and network experiments

Two eight-second synthetic tones were generated locally for MP3 and AAC-LC ADTS. Their SHA-256 digests are `547af3ddb059b75c2dc80041076213fc0e030bdb302f11f52fc2c455ff10ef30` (MP3) and `4db859e0bba4206701c4ff6af7bd7cc8b7bcaf2f52394e4fc558843fcaa2c538` (AAC). The HTTPS fixture used generated certificate material trusted by its own OkHttp client. A synthetic public address passed both policy checks before the fixture socket translated only that address to the local listener. The routing translation, certificate material and audio are outside the application source. No public station probe was made because controlled fixtures were sufficient for these reproducible checks.

The API 37 suite verified player construction, preparation and initial buffering. The same player decoded MP3 with a generic content type, negotiated ICY, published the interleaved title, paused, resumed, switched to AAC-LC, stopped and released. The recorded decoder names were `c2.android.mp3.decoder` and `c2.android.aac.decoder`. Position advanced to 249 ms for MP3, 379 ms after resume, and 190 ms after switching to AAC. The audio sink reported three advancing callbacks and the decoder counters recorded 36 rendered output buffers. The player volume was muted and the evidence measures decoder/output activity on the emulator. The prototype's pause used Media3 pause/resume and the future user Pause disconnect policy remains a Stage 1D.2 requirement. A malformed body produced the unsupported-container error. A refused local endpoint produced the expected network connection failure in 18 ms, under the 5 s assertion. Stop during preparation canceled the outstanding fixture call, observed the call failure event, returned to Idle and made no second request. The test did not simulate every stall phase or test production retry behavior. [Renderer evidence](../audits/stage-1d1/renderer.txt) · [Test cases](../audits/stage-1d1/prototype-cases.tsv)

| Network experiment | Actual result |
| --- | --- |
| Synthetic allowed route and TLS | PASS. Request reached the owned TLS fixture and its SNI matched the logical hostname. |
| Scope/address classification | PASS. Loopback, private IPv4, local IPv6, IPv4-mapped IPv6 and representative reserved ranges were rejected. A public IPv6 literal passed classification without a socket connection. |
| Mixed DNS | PASS. No additional connection or request occurred. |
| Actual resolved destination guard | PASS. An injected resolver supplied a private address. The socket guard saw it and rejected it before dialing. |
| DNS change after prior connection | PASS. After test pool eviction, a fresh lookup returning loopback failed without a second route. |
| Redirect handling | PASS. Relative and revalidated cross-host HTTPS succeeded. Private, credential-bearing and downgrade targets failed before any subsequent destination received a request. |
| Redirect bounds | PASS. A cycle was rejected and three redirects were permitted before a longer chain failed. |
| Active call cancellation and connection failure | PASS. Stop canceled an outstanding call waiting for the response, and an unavailable controlled endpoint failed inside the asserted bound. |

Production DNS scheduling, post-header body cancellation, route changes and stale callbacks still need their own tests. The seven boundary tests and three playback tests exercise feasibility within the stated fixture scope.

### Build and package feasibility

All requested tasks ran with `--no-build-cache` in the isolated candidate. `assembleDebug` passed in 14 s, `testDebugUnitTest` in 30 s, `lintDebug` in 33 s, `assembleRelease` in 1 min, `bundleRelease` in 4 s and `connectedDebugAndroidTest` in 27 s. All 151 JVM tests passed. All 49 Android tests passed, including 39 Stage 1C tests and 10 new isolated tests. The first Android attempt ran the baseline and boundary tests but did not execute the playback class because Kotlin inferred non-void signatures for two expression-bodied JUnit methods. After explicitly returning `Unit`, a repeat passed, and the final candidate reran the complete suite. No baseline cases were removed. The Lint task passed with zero errors and **21 warnings**. The baseline's 20 warnings were preserved. One additional `ObsoleteLintCustomCheck` reports incompatible Kotlin PSI APIs in the existing AndroidX Lifecycle runtime lint registry and skips `UnsafeLifecycleWhenUsage` and `RepeatOnLifecycleWrongUsage`. A separate earlier lint rerun reproduced the warning. No suppression or version change was used. This is a lint coverage regression to resolve or explicitly accept before production approval. [Task evidence](../audits/stage-1d1/build.tsv) · [Test counts](../audits/stage-1d1/test-counts.tsv) · [Lint counts](../audits/stage-1d1/lint.tsv)

D8 generated the debug DEX. The release ran `minifyReleaseWithR8`, whose mapping reports compiler R8 9.5.29 and minimum API 24. A diagnostic-only Activity branch made ExoPlayer and the progressive MP3/ADTS/OkHttp prepare and play chain reachable during shrinking. It used a DNS that rejects every request and was disabled in measured cold launches. Actual decoded output was verified separately through the instrumented HTTPS fixture. DEX inspection identified Media3, Guava and ExifInterface classes in the candidate and the Media3 player/adapter in shrunk outputs. Test infrastructure, test code, tones and trust keys were absent from the debug and release packages. The only native entries were the unchanged AndroidX Graphics Path binaries from Stage 1C. Package deltas reflect reachable diagnostic code and shrinker behavior and are not an equal-work benchmark. [Package evidence](../audits/stage-1d1/packages.tsv) · [R8 mapping confirmed in both DEX outputs](../audits/stage-1d1/r8-path.tsv)

| Package | Stage 1C bytes | Candidate bytes | Delta |
| --- | ---: | ---: | ---: |
| Debug APK | 12,675,126 | 15,521,235 | +2,846,109 |
| Unsigned release APK | 1,555,327 | 2,918,598 | +1,363,271 |
| Release AAB | 2,645,245 | 4,791,226 | +2,145,981 |

### Startup privacy and manifest

Compared against the Stage 1C debug/release merged manifests, the candidate added `ACCESS_NETWORK_STATE` from Media3 Common/ExoPlayer and `WAKE_LOCK` from ExoPlayer. App ID, SDK, application attributes, service/provider declarations and Startup initializer metadata matched the baseline. Existing initialization includes the Lifecycle, OkHttp and ProfileInstaller initializers. The new artifacts contribute no initialized provider or service in the selected graph. The selected engine uses packaged parsers and device codecs without a codec/resource download path observed on startup. [Manifest comparison](../audits/stage-1d1/manifest.tsv)

Cold-launch run A11 verified the Compose greeting without initialization exception for 30.001 s. The app UID reported 0 B received and 0 B sent, with zero delegated-tag bytes, zero font-provider queries and zero app-to-Play Services Binder transactions across 37 app trace markers. The device Wi-Fi capture contained 34,294 IPv4 TCP/UDP packets and no Radio Browser DNS/SNI matches. It included one device-level font-related TLS candidate, with no app attribution. No automatic stream or catalog connection and no unexplained app-attributed traffic were observed. The Stage 1C method measures time-bounded UID network accounting, Wi-Fi DNS/TLS capture, app-process Perfetto markers, Binder calls and UI/launch checks. Device-wide or Play Services traffic in a capture is insufficient for app attribution. The initial prototype and idle control are retained as supporting evidence. Playback tests began after the observation window. These observations cover the tested emulator and startup path. [Startup evidence](../audits/stage-1d1/startup.tsv)

### Acceptance criteria

All dispositions below apply to the audit and isolated patched candidate. The natural dependency graph remains blocked by the Guava advisory. Production integration requires the owner decisions above and a disposition for the skipped lint checks.

| Criterion | Status | Scope |
| --- | --- | --- |
| Exact stable Media3 version identified | PASS | 1.11.1, official release index, Maven metadata and tag. |
| Minimal module selection justified | PASS | Two direct modules. |
| Radio stream compatibility assessed | PASS | Matrix includes documented and executable coverage. |
| Security advisory review completed | PASS | Default Guava rejected, patched graph scanned. |
| Artifact integrity verified | PASS | Publisher checksums and resolved binary matching where available. |
| FLOSS licensing verified | PASS | Exact artifacts and source/copyright evidence. |
| GPL-3.0-only compatibility established | PASS | Audited code licenses. |
| No proprietary runtime dependencies | PASS | Audited candidate and archive review. |
| No mandatory Google Play Services | PASS | Dependency and manifest review. |
| Dependency graph impact documented | PASS | 21 export comparisons. |
| Android compatibility assessed | PASS | AAR, bytecode, D8/R8 and API 37, with runtime gaps below. |
| Stream networking architecture selected | PASS | Dedicated OkHttp data source. |
| HTTP compatibility policy proposed | PASS | HTTPS-only MVP. |
| Private-network destination policy proposed | PASS | Byte-based dual-stack classification. |
| DNS rebinding protection designed | PASS | Resolution bound to routing and a pre-connect socket guard. |
| Actual destination enforcement feasibility verified | PASS | Controlled pre-connect checks and no real prohibited connection. |
| Redirect policy designed | PASS | Three hops and per-destination policy. |
| Playlist resource policy designed | PASS | Explicit deferral and limits. |
| Stream lifetime and timeout policy proposed | PASS | Phase/deadline table above. |
| ICY metadata support assessed | PASS | Interleaved title observed. |
| Playback state architecture designed | PASS | Single owner and mapped Media3 events. |
| Rapid station switching policy designed | PASS | Operation generations. |
| Pause and resume semantics proposed | PASS | Disconnect and resume live. |
| Audio focus and route behavior designed | PASS | Android/Media3 incident and lifecycle rules. |
| MediaSessionService architecture designed | PASS | Owner, foreground, authorization and lifecycle plan. |
| Isolated ExoPlayer playback verified | PASS | Platform decoder and advancing audio sink evidence. |
| Critical security experiments executed | PASS | Seven boundary tests and controlled failure/cancellation tests. |
| Isolated build passed | PASS | Six requested Gradle tasks. |
| Existing tests preserved | PASS | 151 JVM and 39 instrumentation baseline cases passed. |
| R8 feasibility verified | PASS | Release minification and reachable progressive call path. |
| Startup privacy assessed | PASS | Final APK cold launch, UID accounting, Wi-Fi, trace and UI. |
| Production checkout configuration unchanged | PASS | Repository additions are documentation and sanitized evidence. |
| Exact Stage 1D.2 implementation plan delivered | PASS | Catalog and architectural choices above. |
| Stage 1C warning-count parity requested for the candidate | FAIL | Zero errors, one additional warning and two skipped Lifecycle checks. |

### Separately tracked items

| Item | Status | Scope |
| --- | --- | --- |
| Actual API 24 runtime | NOT VERIFIED | No installed API 24 runtime used. |
| Physical-device audio compatibility | NOT VERIFIED | Platform route, decoder and audio focus require physical tests. |
| Independent F-Droid build | NOT VERIFIED | No external distribution build or acceptance. |
| Distribution-wide licensing review | NOT VERIFIED | Separate patent, distribution and release-specific review. |
| Live popular-station catalog access | BLOCKED | Stage 1C live discovery blocker remains open. No live retry in this stage. |
| Full production-duration catalog timeout matrix | NOT VERIFIED | Stage 1C residual work. |
| Future artwork fetching security | NOT VERIFIED | Future feature with a separate network boundary review. |
