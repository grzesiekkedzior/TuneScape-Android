# Stage 1B.2A.4 — Startup network and privacy investigation

## Executive summary

**Privacy gate — BLOCKED.** The investigation started from clean commit `6c66326e7a8fdbddb0e17c2ce4c8c49a20fec751` on `feature/architecture-foundation`. TuneScape's existing EmojiCompat initializer made automatic font-provider calls to Google Play Services on API 37. Removing that initializer stopped the app's calls in the captured traces. Removing OkHttp's initializer left those calls in place.

The approximate 3 MB startup transfer recurred with the full candidate on a fresh AVD and with the baseline APK, which lacks `INTERNET` and OkHttp. The candidate's RX and TX byte deltas exactly match one captured UDP flow whose destination IP appeared in a DNS answer for `fonts.gstatic.com`. This, the app's Binder request and the provider download log strongly support delegated font retrieval as the cause of the recurring traffic. Socket ownership and the destinations of the two historical transfers remain unverified. The unchanged candidate still triggers the unnecessary startup request.

The original checkout retains the Stage 1B.2A.2 production configuration. All diagnostic build declarations and manifest changes were confined to isolated clones. [Prior cold-start evidence](../audits/stage-1b2a3/cold-start-network.txt) · [Experiment methodology](../audits/stage-1b2a4/method.md)

## Baseline and diagnostic matrix

The previous candidate produced two transfers billed to TuneScape, with 3,012,391 and 3,132,093 received bytes and 21,596 and 23,106 sent bytes, respectively. Android recorded tag `0x4006001` for both. The earlier baseline and Play Services disabled controls had no TuneScape UID traffic rows. The earlier Ethernet capture did not see the active Wi-Fi traffic.

The build used the verified Temurin 25.0.5.1+2 launcher and daemon, Gradle and Wrapper 9.9.3, Kotlin compiler and Compose compiler 2.4.21, AGP 9.5.3, Compose BOM 2026.02.01, JVM target 11 and SDK 24/37/37. As before, C uses OkHttp 5.5.1, Serialization JSON 1.13.0 and Coroutines Android 1.9.0. Build-tool and app runtime graphs matched the previous audit. [Toolchain verification](STAGE-1B.2A.2.md) · [Graph comparison](../audits/stage-1b2a4/graph-verification.tsv)

| Case | Difference tested |
|---|---|
| A | Historical baseline with no new networking declarations and no `INTERNET` permission. |
| B | A plus only `INTERNET`. |
| C | The exact previously evaluated dependency candidate. |
| D | C with only the `EmojiCompatInitializer` metadata removed. |
| E | C with only the `PlatformInitializer` metadata removed. |
| F | C on a disposable session intended to have Play Services disabled. Actual package and process checks determine which attempts count. |
| I | Idle emulator control without launching TuneScape. |
| D-visibility | D with the same resolved Startup 1.2.0 component declared directly to make the provider visible to Lint. |

Debug and release manifest checks confirmed that D preserves `INTERNET`, the nonexported Startup provider and its authority, OkHttp, ProcessLifecycle and ProfileInstaller. E preserves the same provider, EmojiCompat, the other existing initializers and `INTERNET`. F uses the identical C APK. [APK SHA-256 and manifest inventories](../audits/stage-1b2a4/configurations.txt)

## Controlled method and runtime evidence

The primary matrix used independent, read-only boots of the installed API 37 Play Store emulator with snapshots disabled, followed by app reinstallation and a force-stop. C4 and F4 retained the prior app UID through a replacement install. C5 and the fresh-state D comparison used a separate AVD definition based on the same installed image with no copy of the user's data. Provider caches can populate during boot, including on fresh AVD data. Each planned observation window is 30 seconds from the launch command. The idle control follows the same timing with TuneScape left unopened. [All recorded runs](../audits/stage-1b2a4/runs.tsv) · [Reproduction procedure](../audits/stage-1b2a4/method.md)

In A1, the app UID gained **3,035,562 RX / 26,882 TX bytes** under both the eBPF total and tag `0x4006001`. Its Wi-Fi capture contained a UDP/443 flow correlated with `fonts.gstatic.com` by DNS with **3,086,682 RX / 26,882 TX bytes**. The inbound difference is 51,120 bytes. In C5, the app UID gained **2,927,507 RX / 24,241 TX bytes**, exactly matching a DNS-correlated UDP/443 flow in both bytes and packet counts. The same tag accounted for the full app UID increase. [Byte and timing comparison](../audits/stage-1b2a4/correlation.txt)

| Case | Completed windows | TuneScape UID byte delta | App font-provider query in captured traces |
|---|---|---|---|
| A | A1–A3 | A1 positive. A2 and A3 zero. | App trace not collected. Google Play Services logged a query and download in A1. |
| B | B001, B2, B3 | All zero. | Present in B001 and B2. |
| C | C1–C5 | C5 positive. C1–C4 zero. | Present in C1, C2, C4 and C5. |
| D | D1–D3, D6 | All zero. | Absent in D1, D2 and D6. |
| E | E1, E2, E4 | All zero. | Present in E1 and E2. |
| F | F1–F8 | All zero. F4, F7 and F8 are the three verified disabled controls. | Absent in F4, F7 and F8. Present in F1 after Play Services reactivated. |
| I | I1 | TuneScape not launched. | Device font traffic observed. |
| D-visibility | V1 | Zero. | Absent. |

All 27 app launches returned a cold start with no app crash in the captured crash buffer. The existing greeting was verified in every configuration. Five GUI hierarchy samples missed the greeting and are marked individually in the run inventory. Two early B harness attempts and one E3 boot attempt ended before observation; their retries are recorded as B001 and E4. E2 retained app accounting and Binder evidence, but matching session IPv4 coverage could not be verified. [All recorded runs](../audits/stage-1b2a4/runs.tsv)

## Process and UID attribution

Perfetto captured the delayed EmojiCompat load, `FontProvider.query`, and typeface and metadata creation under TuneScape in the observed B, C and E runs. Binder transactions from the app's font-loading thread targeted Google Play Services. Android's provider record identifies `com.google.android.gms.fonts` as `com.google.android.gms/.fonts.provider.FontsProvider`. In C5, the Binder calls targeted `com.google.android.gms.persistent`, whose `FontLog` reported a completed download in the same startup window as the matched UDP transfer. In A1, `com.google.android.gms` logged a query and a completed download during the flow with the matching TX total. C, B and E also had runs with a successful provider request and zero app UID traffic, consistent with a cached result. D's captured app traces lacked the font query and its Binder calls. Outbound UDP socket ownership remains unresolved. [Sanitized trace observations](../audits/stage-1b2a4/attribution.txt) · [Byte and timing comparison](../audits/stage-1b2a4/correlation.txt)

Android traffic tags are caller-supplied accounting values. An app with `UPDATE_DEVICE_STATS` can assign socket traffic to another UID through `TrafficStats`. The AOSP tag definitions place `0x4006001` outside the documented system-reserved range and do not assign it a public meaning. Play Services also incurred bytes with this tag while TuneScape was idle and during D, with exact matches to separate DNS-correlated font flows. A shared tag identifies an accounting bucket. The caller that selected this tag in the historical runs remains unverified. [Socket tagging](https://developer.android.com/reference/android/net/TrafficStats) · [AOSP tag definitions](https://android.googlesource.com/platform/frameworks/base/+/372e99c6556d122edb12080b546ec4155965d5d4/packages/ConnectivityT/framework-t/src/android/net/TrafficStats.java) · [Android eBPF accounting](https://android.googlesource.com/platform/docs/source.android.com/+/e55b3193405187e091a4ac7730ef04360ec04504/en/devices/tech/datausage/ebpf-traffic-monitor.md)

## Destination analysis and privacy

Netsim Wi-Fi capture covered the active route. The capture observed `fonts.gstatic.com` in DNS and in TLS ClientHello SNI. Some TCP sessions to that host matched the Google Play Services socket UID. A matching DNS address associated observed UDP/443 traffic with the font host, but UDP flow ownership was unavailable through the shell snapshots. SNI establishes a public server name for the corresponding TCP handshake. A DNS-address match is weaker on shared infrastructure. The measurements do not identify encrypted payloads. [Sanitized destination correlation](../audits/stage-1b2a4/destinations.tsv)

The automatic Binder request is **delegated font/resource retrieval**. C5's matched transfer is consistent with that request. The idle font flow is **device/service activity**. The greeting works without the automatic font lookup on API 37, so the lookup is unnecessary for the current functionality. The investigated path provides no evidence of analytics, advertising or tracking. A remote transfer exposes ordinary connection metadata to the recipient. The original 1B.2A.3 transfer payloads and destinations remain **unknown**. [Android EmojiCompat startup](https://developer.android.com/develop/ui/views/text-and-emoji/emoji2) · [Google Fonts for Android](https://developers.google.com/fonts/docs/android) · [Downloadable fonts](https://developer.android.com/develop/ui/views/text-and-emoji/downloadable-fonts)

## Exact initialization paths

**EmojiCompat 1.4.0.** The initializer sets a manual load strategy and uses the process lifecycle to post a delayed load 500 ms after the first resume. `DefaultEmojiCompatConfig` finds a system provider for `androidx.content.action.LOAD_EMOJI_FONT` and constructs the `emojicompat-emoji-font` request. `FontRequestEmojiCompatConfig` delegates to `FontsContractCompat` from AndroidX Core 1.16.0. Core verifies the provider identity and uses a content-resolver query, then returns descriptors for the typeface. The source path does not require the caller to construct an HTTP connection. The app trace confirms the actual provider query on the Play-enabled image. [EmojiCompat sources](https://dl.google.com/dl/android/maven2/androidx/emoji2/emoji2/1.4.0/emoji2-1.4.0-sources.jar) · [AndroidX Core sources](https://dl.google.com/dl/android/maven2/androidx/core/core/1.16.0/core-1.16.0-sources.jar) · [Exact source anchors](../audits/stage-1b2a4/source-evidence.txt)

**Startup 1.2.0 and OkHttp 5.5.1.** Startup's provider discovers initializers from merged metadata before the application's `onCreate`. The OkHttp entry passes application context to its platform registry and returns the local platform instance. The registry enables Android logging and selects the TLS adapter. Its published initializer has no initializer dependencies, client construction or HTTP call. E's runtime trace retains the font query with OkHttp initialization removed. [Startup sources](https://dl.google.com/dl/android/maven2/androidx/startup/startup-runtime/1.2.0/startup-runtime-1.2.0-sources.jar) · [OkHttp Android sources](https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp-android/5.5.1/okhttp-android-5.5.1-sources.jar)

**Compose text.** Compose UI Text Android 1.10.4 invokes EmojiCompat only when it is configured and the style requests processing. With D it falls back to platform text rendering. The greeting is plain text and rendered after cold launch in D. Android system emoji coverage, particularly for newer emoji on API 24, requires a device test. [Compose UI Text sources](https://dl.google.com/dl/android/maven2/androidx/compose/ui/ui-text-android/1.10.4/ui-text-android-1.10.4-sources.jar)

**Play Services control.** The state was verified before and after the window in F4, F7 and F8. They had no active Play Services process at the end, app-to-GMS Binder trace, app font query or app UID traffic. The greeting was verified in F7 and F8. The app still scheduled the EmojiCompat load, consistent with provider discovery ending before a query when the provider is unavailable. F7 and F8 also disabled the Play Store in the disposable overlay because Play Services reactivated during F1, F5 and F6. F2 and F3 showed a disabled setup and no Play Services process at the endpoint without a final package-state sample. The current greeting works without Play Services. [Control state and app results](../audits/stage-1b2a4/runs.tsv) · [Binder trace observations](../audits/stage-1b2a4/attribution.txt)

## Minimal change and validation

Keep the EmojiCompat library and remove its automatic Startup metadata if the owner approves. D preserves the other initializers, OkHttp and the platform fallback. Its debug and release builds, AAB, eight unit tests and one instrumentation test on API 37 passed. `lintDebug` failed with one `MissingClass` error on the explicit `androidx.startup.InitializationProvider` manifest declaration. Startup 1.2.0 was present on the runtime classpath and absent on the compile classpath. D-visibility exposes that same AndroidX artifact on the compile classpath with a direct declaration. The selected components of all four runtime graphs and the merged debug and release manifests match D. The build uses no Lint suppression. All six commands specified for C passed, with zero Lint errors and 17 warnings. [Supported AndroidX manifest directive](https://developer.android.com/topic/libraries/app-startup#disable-individual) · [Actual build and test results](../audits/stage-1b2a4/validation.txt)

| Validation on API 37 / Windows | C | D | D-visibility |
|---|---|---|---|
| `assembleDebug` | PASS | PASS | PASS |
| `testDebugUnitTest` | PASS, 8/8 | PASS, 8/8 | PASS, 8/8 |
| `lintDebug` | PASS, 0 errors and 17 warnings | FAIL, 1 error and 17 warnings | PASS, 0 errors and 17 warnings |
| `assembleRelease` | PASS | PASS | PASS |
| `bundleRelease` | PASS | PASS | PASS |
| `connectedDebugAndroidTest` | PASS, 1/1 | PASS, 1/1 | PASS, 1/1 |
| Cold launch and greeting | PASS | PASS | PASS |
| API 24 runtime and newer emoji coverage | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |

On the fresh-data AVD, C5 reproduced the transfer. D6 displayed its greeting and had zero app UID bytes and no app font-provider query or app-to-GMS Binder calls in the trace. D-visibility used the same manifest as D. V1 verified its greeting, zero app UID bytes and the absence of the app font-provider path in its captured trace. Platform text rendering and the candidate's existing instrumentation test passed on API 37. The instrumentation test checks application context, and the separate startup observation checks the greeting.

## Remaining uncertainty and next stage

The Android production image lacked Perfetto's per-packet network source. The capture records packets on the active Wi-Fi interface and selected TCP socket owners were corroborated via ADB. There is no independent socket-level proof of which process owned the recurring UDP flow or set its delegated UID and tag. Stage 1B.2A.3 retained accounting and Ethernet summaries, so the new evidence cannot identify the original transfers' endpoints or payloads. The DNS correlation and provider logs substantiate font retrieval for the recurring pattern. Direct QUIC server name, application payload and host-side content were outside the measurement.

Only the existing API 37 image was available. API 24 runtime behavior and the appearance of unsupported emoji on older devices remain unverified. The fresh AVD boots use the same previously installed system image with no copied provider data. Google Play Services can fetch and cache resources during first boot, so the compared starting font-cache contents are unverified. There were no Radio Browser requests from TuneScape and no production code, dependency or license changes. The test image's Play Services installation is external to the app distribution.

Keep acceptance of the unchanged Stage 1B.2A.3 candidate and Stage 1B.2B implementation **BLOCKED**. The owner can approve a focused integration of D-visibility, followed by a privacy recheck of the resulting candidate with Wi-Fi capture, app UID accounting and Binder traces on an independently initialized Play-enabled session and a Play-disabled control. Include an API 24 startup and text-rendering check when an appropriate device is available. If material app-attributed traffic recurs after the change, establish its process and delegate with per-packet UID or socket-cookie diagnostics on an explicitly approved test environment.

## Acceptance criteria

| Criterion | Status | Evidence |
|---|---|---|
| Previous network behavior reproduced | PASS | C5 reproduced a comparable transfer under the same tag with the exact candidate APK. A1 reproduced the pattern with the baseline APK. |
| Baseline control evaluated | PASS | Three independent baseline launches. |
| INTERNET-only control evaluated | PASS | Three launches and two traces showing the same provider path without OkHttp. |
| EmojiCompat isolation evaluated | PASS | D removed only the specified metadata. Three captured app traces, including D6, showed no query. |
| OkHttp initializer isolation evaluated | PASS | E kept the app font query with OkHttp's initializer removed. |
| Google Play Services control evaluated | PASS | F4, F7 and F8 verified disabled status and zero app UID traffic. |
| Traffic attribution established | BLOCKED | Verified app-to-provider call, C5 flow-to-UID match and provider log. UDP socket ownership and exact historical attribution remain unverified. |
| Destination information established where technically possible | PASS | Observed DNS and TCP SNI. The matched UDP flow is correlated by DNS address. Original endpoints are unavailable. |
| Privacy implications determined | BLOCKED | The unnecessary delegated font request is confirmed. The unchanged candidate still triggers it and historical transfers remain incompletely attributed. |
| Proposed remediation validated | PASS | D removed the app font path. D-visibility retained that behavior and passed the full API 37 validation. API 24 remains NOT VERIFIED. |
| Existing functionality preserved | PASS | Every configuration displayed the greeting in one or more API 37 runs. |
| Build and tests passed | PASS | C and D-visibility passed all six commands. Manifest-only D failed Lint with `MissingClass`; its remaining checks passed. |
| Original project configuration preserved | PASS | Production configuration and sources match the baseline commit. Only this report and sanitized evidence are included. |

## Official sources

Reviewed on 2026-12-05 alongside the exact published source artifacts. [Source digests and line anchors](../audits/stage-1b2a4/source-evidence.txt)

- Android Developers documents socket tagging and delegated accounting. AOSP documents the system-reserved tag values and eBPF maps. [TrafficStats](https://developer.android.com/reference/android/net/TrafficStats) · [AOSP TrafficStats definitions](https://android.googlesource.com/platform/frameworks/base/+/372e99c6556d122edb12080b546ec4155965d5d4/packages/ConnectivityT/framework-t/src/android/net/TrafficStats.java) · [eBPF accounting](https://android.googlesource.com/platform/docs/source.android.com/+/e55b3193405187e091a4ac7730ef04360ec04504/en/devices/tech/datausage/ebpf-traffic-monitor.md)
- AndroidX documents initializer-specific manifest removal and downloadable emoji font support. Google Fonts documents the Android Play Services provider. [App Startup](https://developer.android.com/topic/libraries/app-startup) · [EmojiCompat](https://developer.android.com/develop/ui/views/text-and-emoji/emoji2) · [Google Fonts for Android](https://developers.google.com/fonts/docs/android)
- The Android Emulator guide documents per-radio capture. Perfetto documents Android trace collection. [Netsim Wi-Fi capture](https://developer.android.com/studio/run/emulator-networking-advanced#capture-network-packets) · [Perfetto on Android](https://perfetto.dev/docs/learning-more/android)
