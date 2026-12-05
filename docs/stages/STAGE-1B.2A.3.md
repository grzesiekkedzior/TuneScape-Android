# Stage 1B.2A.3 — Verified dependency integration

## Executive summary

**Status: BLOCKED.** The evaluation started from clean commit `51e4168196bcce70da131632d0e44f130dfad6a9` on `feature/architecture-foundation`. The candidate resolved the three approved versions, built all requested packages, and passed the existing tests. Two cold starts with Google Play Services enabled showed roughly 3 MB received and 22–23 kB sent under the app UID. The startup traffic gate remains open because the source and destination of that traffic were not established. The candidate declarations were rolled back and the audit evidence retained. API 24 runtime and an independent F-Droid build remain **NOT VERIFIED**.

## Verified toolchain

The local approved Eclipse Temurin launcher and the active build daemon both reported `25.0.5.1+2-LTS`. The verified Wrapper JAR and Gradle distribution were 9.9.3. The application compiler resolved to `kotlin-compiler-embeddable:2.4.21` on `kotlinCompilerClasspath`. The root buildscript still selected KGP 2.4.21 and both Kotlin compilation tasks received Compose compiler 2.4.21. Classpath comparisons confirmed the Stage 1B.2A.2 build tools. AGP 9.5.3, bundled D8/R8 9.5.29, Compose BOM 2026.02.01, Java/Kotlin target 11 and SDK 24/37/37 were preserved. The application ID is `io.github.grzesiekkedzior.tunescape`. [Previous toolchain verification](STAGE-1B.2A.2.md) · [Execution evidence](../audits/stage-1b2a3/validation.txt)

## Approved dependencies and resolved graphs

| Declaration | Selected runtime components |
|---|---|
| `com.squareup.okhttp3:okhttp:5.5.1` | `okhttp-android:5.5.1` AAR, `okio-jvm:3.18.1` JAR, AndroidX Startup 1.2.0 and AndroidX Annotation JVM 1.10.0. |
| `org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0` | JSON JVM and Core JVM 1.13.0, with BOM 1.13.0. The future decoder uses the tree API. |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0` | Android and Core JVM 1.9.0, already selected at baseline. The new direct request leaves their versions intact. |

Gradle selected the OkHttp Android runtime variant for debug, release and AGP's debug host unit-test classpath. Okio, Serialization and Annotation selected Kotlin/JVM variants. OkHttp's standalone JVM variant is published but absent from these app classpaths. The Android instrumentation APK's own runtime graph adjusts six shared selections. It runs with the debug app containing OkHttp and JSON. JUnit 4.13.2, Kotlin stdlib 2.4.21 and AndroidX Tracing 1.2.0 kept their baseline selections. There were no removed modules or forced selections. [Actual variant and artifact rows](../audits/stage-1b2a3/selected-variants.tsv) · [Complete before/after graphs](../audits/stage-1b2a3/dependency-graphs.txt)

| Graph | Module additions | Version changes |
|---|---|---|
| Debug, release and host unit test | OkHttp root and Android 5.5.1, Okio root and JVM 3.18.1, Serialization JSON root and JVM 1.13.0 | Annotation root and JVM 1.9.1 → 1.10.0, Startup 1.1.1 → 1.2.0, Serialization Core root/JVM and BOM 1.7.3 → 1.13.0 |
| Android instrumentation | None in the test APK's own runtime classpath | The same six version changes |

The root multiplatform modules route resolution to platform binaries. The Serialization BOM supplies version constraints. The historical candidate release report shows the evaluated edges and selections. [Per-classpath module delta](../audits/stage-1b2a3/dependency-changes.txt) · [Candidate release tree](../audits/stage-1b2a3/candidate-releaseRuntimeClasspath.txt)

## Security review

Sources and exact versions were checked on 2026-12-05. The OSV Maven lookups returned no indexed matches for 22 queried module/version pairs. Public repository advisory pages for OkHttp, Okio, Kotlin Serialization, Coroutines and AndroidX were consulted alongside release sources. Advisory coverage varies, so applicability was assessed from the published records and code. [OSV results](../audits/stage-1b2a3/osv-results.txt) · [OkHttp advisories](https://github.com/lysine-dev/okhttp/security/advisories) · [Okio advisories](https://github.com/lysine-dev/okio/security/advisories) · [Serialization advisories](https://github.com/Kotlin/kotlinx.serialization/security/advisories) · [Coroutines advisories](https://github.com/Kotlin/kotlinx.coroutines/security/advisories) · [AndroidX advisories](https://github.com/androidx/androidx/security/advisories)

| Finding | Applicability |
|---|---|
| eMudhra incident | OkHttp 5.5.1's exact Android sources contain the certificate blocklist and the TLS connection path invokes it. The upstream release reports eight compromised intermediate certificates. The CVE identifier 2026-111943 names a separate fix in Go's `crypto/x509`. [OkHttp release notes](https://github.com/lysine-dev/okhttp/blob/main/CHANGELOG.md#version-551) · [Go vulnerability record](https://pkg.go.dev/vuln/GO-2026-6809) |
| Trailing-dot pin matching | CVE-2026-129482 concerns configured certificate pins. The release archive does not contain upstream PR #9734's normalization change. The planned client relies on default CA and hostname verification, uses no custom pins and canonicalizes mirror hostnames. Reassess the advisory if pinning enters scope. [Advisory](https://github.com/advisories/GHSA-p22c-cv6w-qc6x) · [Upstream fix](https://github.com/lysine-dev/okhttp/pull/9734) |
| Okio | 3.18.1 is above the 3.4.0 fix for CVE-2023-3635 in the 3.x line. The refreshed checks found no material applicable advisory for the selected version. [GitHub advisory](https://github.com/advisories/GHSA-w33c-445m-f8w7) · [OSV record](https://osv.dev/vulnerability/ECHO-c075-90b2-2ac9) |
| Kotlin Serialization | Exact 1.13.0 JSON JVM sources retain the tree nesting check introduced in 1.12.0. `JsonConfiguration` defaults to depth 400 and the opt-in `maxNestingDepth` setting can lower it. The 1.13.0 exception-wrapping rollback does not remove that check. The future decoder requires an explicit depth limit and a separate decoded-size limit. [Release notes](https://github.com/Kotlin/kotlinx.serialization/releases/tag/v1.13.0) · [Tagged depth setting](https://github.com/Kotlin/kotlinx.serialization/blob/v1.13.0/formats/json/commonMain/src/kotlinx/serialization/json/Json.kt) |
| Coroutines and AndroidX transitives | The checks found no material applicable advisory in Coroutines Android/Core JVM 1.9.0, Startup 1.2.0 or Annotation JVM 1.10.0. The Startup release includes a fix for provider metadata lookup in secondary processes. ProfileInstaller 1.4.0 and Tracing 1.2.0 already resolve at baseline. [Coroutines release](https://github.com/Kotlin/kotlinx.coroutines/releases/tag/1.9.0) · [Startup release](https://developer.android.com/jetpack/androidx/releases/startup) · [Annotation releases](https://developer.android.com/jetpack/androidx/releases/annotation) |

For Stage 1B.2B, use HTTPS with default CA and hostname checks, canonicalized mirror names, no custom pins or automatic API redirects, and bounded decoded response sizes and JSON depth. Application-wide cleartext remains disabled by Android's default for this target SDK. The evaluated code consists of build declarations. [Android network security configuration](https://developer.android.com/privacy-and-security/security-config)

## Artifact licensing and redistribution

The audit matched 35 files for 14 selected coordinates to official Maven Central or Google Maven content by SHA-256. It checked the eight selected JAR/AAR contents, Maven POM licenses, published sources, nested AAR classes and embedded legal entries. The POMs declare Apache-2.0. Startup and Annotation contain embedded Apache license texts. The inventories retain the original sources and attribution links for Square, Block, JetBrains, the Android Open Source Project and other credited contributors. None of the selected runtime modules introduces a proprietary SDK, analytics, tracking, advertising or a Play Services runtime dependency. [Artifact provenance](../audits/stage-1b2a3/artifacts.tsv) · [License and notice evidence](../licenses/stage-1b2a3/README.md)

The OkHttp AAR embeds the Public Suffix List database as an asset. Its exact source snapshot, MPL-2.0 text and upstream NOTICE are recorded separately. Regeneration from the tagged source matched the AAR and each application package. The Apache-2.0 components are compatible with GPLv3. The MPL-covered asset can accompany the GPL-3.0-only project under its larger-work terms. Preserve the asset's source availability, MPL notice and license terms with redistribution. [Matching asset evidence](../audits/stage-1b2a3/public-suffix.txt) · [MPL-2.0 larger works](https://www.mozilla.org/en-US/MPL/2.0/#distribution-of-a-larger-work)

## Merged manifests and Startup

Both merged app manifests gained exactly `android.permission.INTERNET` and `okhttp3.internal.platform.PlatformInitializer`. The provider stays nonexported at `io.github.grzesiekkedzior.tunescape.androidx-startup`. EmojiCompat, ProcessLifecycle and ProfileInstaller initializers were preserved. No additional permission, exported component, global cleartext flag or network-security override appeared. [Merged XML comparison](../audits/stage-1b2a3/manifest-diff.txt)

The published Startup 1.2.0 source runs discovered initializers from `InitializationProvider.onCreate` before `Application.onCreate`. The published OkHttp Android `PlatformInitializer.create` stores the context through `PlatformRegistry.applicationContext` and returns `Platform.get()`. Its dependency list is empty. Android platform selection configures logging and selects the local TLS adapter. This path does not construct an HTTP client or initiate a request. [AndroidX App Startup](https://developer.android.com/topic/libraries/app-startup) · [OkHttp Android source archive](https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp-android/5.5.1/okhttp-android-5.5.1-sources.jar)

### Cold-start network observation

The existing API 37 emulator was restarted in read-only mode for each run. The debug APK opened the greeting, and the crash log contained no startup exception. The two candidate starts with Google Play Services enabled reported, respectively, **3,012,391 received / 21,596 sent** and **3,132,093 received / 23,106 sent** bytes for the app UID. All observed bytes were also present in the tagged record `0x4006001`. Two runs with the known Stage 1B.2A.2 APK showed no traffic counters for that UID. The candidate also launched and showed the greeting with Google Play Services temporarily disabled in a separate disposable emulator session. In that run no app-UID traffic counters appeared. [Cold-start controls and counters](../audits/stage-1b2a3/cold-start-network.txt)

Android can attribute network traffic delegated to a system service to an app UID. The existing EmojiCompat initializer can request fonts from the Google Play Services FontsProvider. System logs identified that provider on both a baseline and a candidate boot. The observed condition is consistent with on-device font loading, but the counters alone cannot identify the originating socket owner, request or destination. The emulator's Ethernet capture did not expose the Wi-Fi traffic represented by the UID counters. The source review rules out a request in the OkHttp initializer's inspected path and leaves the observed runtime activity unexplained. [Android traffic attribution](https://developer.android.com/reference/android/net/TrafficStats) · [Android EmojiCompat startup behavior](https://developer.android.com/develop/ui/views/text-and-emoji/emoji2) · [Capture coverage](../audits/stage-1b2a3/capture-summary.txt)

The first candidate start reported 10.000 s and overlapped release validation. The separate repeat reported 3.799 s. Baseline controls reported 4.548 s and 4.641 s. These single emulator measurements include host and system startup variability. They do not establish a performance regression or improvement.

## Build, tests and package footprint

| Check | Candidate result |
|---|---|
| Wrapper `--version`, `clean`, `assembleDebug` | PASS. Debug APK generated. |
| `testDebugUnitTest` | PASS. 8 tests, zero failures, errors or skips. |
| `lintDebug` | PASS. Online 0 errors and 17 warnings versus the baseline's 16. The added warning is a newer Coroutines Android version suggestion triggered by the direct declaration. The existing incompatible AndroidX lifecycle Lint registry still skips the same two lifecycle checks. |
| `assembleRelease`, `bundleRelease` | PASS. Generated the optimized unsigned APK and release AAB. `minifyReleaseWithR8` ran under R8 9.5.29. |
| `connectedDebugAndroidTest` | PASS. API 37, 1 test, zero failures, errors or skips. |
| Cold launch | PASS for startup and greeting. The network observation is a separate gate below. |
| Offline build | PASS. A clean invocation generated debug and release APKs, the release AAB and unit test and Lint reports. Offline Lint had 0 errors and 12 warnings. The 940 cache file keys matched and all three hashes matched the same-host online build. |
| API 24 runtime and F-Droid | NOT VERIFIED. Only the installed API 37 emulator was available. No independent F-Droid build or verification of reproducibility ran. |

[Task, test and offline evidence](../audits/stage-1b2a3/validation.txt)

Packaging retained `libandroidx.graphics.path.so` without stripping symbols, as in Stage 1B.2A.2. Instrumentation also reproduced the existing host-side Protobuf warning about the deprecated `sun.misc.Unsafe` method. The canonical candidate validation logged no added Gradle compatibility warning.

| Package | Baseline bytes | Candidate bytes | Difference |
|---|---:|---:|---:|
| Debug APK | 11,790,292 | 12,625,894 | +835,602 (+7.09%) |
| Unsigned release APK | 856,117 | 1,424,167 | +568,050 (+66.35%) |
| Release AAB | 1,931,631 | 2,507,646 | +576,015 (+29.82%) |

DEX inspection identified 446 OkHttp, 128 Okio and 155 Serialization JSON classes by original name in debug. The release APK and AAB retained the OkHttp initializer and client, 451 OkHttp classes, 129 Okio classes and the suffix-list asset. OkHttp and Okio are outside the project's existing scoped optimization packages. The release has no JSON class definitions or JSON mappings. R8's usage report records removal of JSON classes and both releases retain obfuscated portions of Coroutines. Stage 1B.2B will make additional JSON and supporting code reachable. Measure the resulting release footprint again. [DEX and R8 evidence](../audits/stage-1b2a3/package-footprint.txt)

## F-Droid implications and remaining risks

The candidate uses trusted public Maven repositories and reviewed FLOSS artifacts. Distribution must retain the identified attribution and matching source availability. Google Play Services is absent from the Gradle graph. The existing EmojiCompat initializer can use a device-provided font service when available. Independent F-Droid build, reproducibility and API 24 startup checks remain open. The first fixed published OkHttp pinning release and the vendor compatibility gap of the approved toolchain remain documented in the previous stages. [F-Droid inclusion policy](https://f-droid.org/en/docs/Inclusion_Policy/) · [F-Droid reproducibility guidance](https://f-droid.org/en/docs/Reproducible_Builds/) · [Android EmojiCompat startup behavior](https://developer.android.com/develop/ui/views/text-and-emoji/emoji2)

## Acceptance, rollback and Stage 1B.2B

The candidate results are recorded below. The branch now uses the Stage 1B.2A.2 dependency configuration. All four resolved runtime graphs and both merged manifests match the pre-change baseline. The restored branch also passed an offline debug build, all eight unit tests, release optimization and AAB generation. [Current release inventory](../dependencies-release.txt) · [Rollback evidence](../audits/stage-1b2a3/rollback.txt)

| Criterion | Status |
|---|---|
| Approved versions resolved | PASS for the candidate |
| Selected Android and JVM variants verified | PASS |
| Advisory and source security review | PASS for the intended client design |
| Artifact-level FLOSS licensing verified | PASS |
| GPL-3.0-only compatibility established | PASS |
| Required license texts and notices preserved | PASS |
| No proprietary runtime dependencies | PASS |
| No advertising, tracking or analytics SDKs added | PASS |
| No mandatory Google Play Services | PASS for the graph and observed greeting |
| Manifest changes verified and acceptable | PASS for the XML delta |
| Absence of unexpected network activity at startup | BLOCKED |
| Debug build | PASS |
| Release build | PASS |
| AAB generation | PASS |
| Existing unit tests | PASS |
| Existing instrumented test | PASS |
| No new Lint errors | PASS |
| App cold launch and greeting | PASS |
| Offline build | PASS |
| Validated toolchain preserved | PASS |
| Scope limited to dependency evaluation and documentation | PASS |
| API 24 runtime | NOT VERIFIED |
| Independent F-Droid build | NOT VERIFIED |

Defer Stage 1B.2B until the network behavior can be attributed and the owner has reviewed the result. A focused follow-up can observe the font-provider path and app traffic on the same APK. Any change to EmojiCompat or the Startup configuration, or selection of an alternative library version, requires separate approval. Retain the approved toolchain for the investigation.
