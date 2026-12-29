# Stage 1B.2A.1 — Secure Toolchain Compatibility Audit

## Executive summary

Recommend **configuration B**, subject to an isolated migration build and owner approval. Target Kotlin/KGP and the Compose compiler **2.4.21**, Gradle **9.9.3**, and Eclipse Temurin **25.0.5.1+2**. Keep AGP **9.5.3**, its bundled D8/R8 **9.5.29**, Compose BOM **2026.02.01**, minSdk **24**, compileSdk and targetSdk **37**, and Java/Kotlin JVM target **11**. Then evaluate OkHttp **5.5.1**, Kotlin Serialization JSON **1.13.0**, and an explicit declaration of the existing Coroutines Android **1.9.0**.

The application compiler is currently **2.2.10**. Upgrading Kotlin addresses its build-cache advisory. The existing Gradle and installed JDK also have independent security issues. The proposed Gradle version includes public fixes, but exceeds JetBrains' fully tested Gradle ceiling for the Kotlin 2.4 line. This recommendation identifies a candidate to validate, with no claim of full vendor certification. No modernized build was run. [Kotlin advisories][kotlin-security] · [Gradle advisories][gradle-security] · [OpenJDK advisory][jdk-security] · [KGP matrix][kgp-matrix]

## Independently verified security findings

| Finding | Evidence, affected range and fix | TuneScape applicability |
|---|---|---|
| **CVE-2026-53914** | JetBrains confirms unsafe deserialization of build-cache metadata (KT-86604). NVD lists Kotlin versions below **2.4.20**. The first fixed release is **2.4.20**. The non-public issue details and vendor description do not establish which individual Gradle tasks, cache backends, or compiler paths are affected. [JetBrains advisory][kotlin-security] · [NVD][kotlin-cve] | The effective compiler is in the affected version range. Local evidence reduces the expected exposure to imported task outputs. A running build can have other Kotlin cache paths. This is a build-host issue and provides no finding about the application APK. |
| **CVE-2026-111943** | The official record is **Go `crypto/x509`** (GO-2026-6809), fixed in Go **1.26.10** and **1.27.3** on the affected branches. The underlying eMudhra intermediate CA key compromise is a cross-platform trust incident. Google distributed an Android mitigation through Play Services. OkHttp independently added its blocklist in **4.12.1** and **5.5.1**. The Go version range does not describe OkHttp. [Go vulnerability record][go-cve] · [Google incident report][google-ca] · [OkHttp changelog][okhttp-changes] · [Maintainer note][okhttp-ca] | The planned HTTPS client must protect devices without the Play Services update. Prefer an OkHttp release with the upstream mitigation and retain normal CA and hostname verification. This corrects the attribution in the previous audit while preserving the rationale for rejecting 5.1.0. |
| **CVE-2026-129482** | GitHub's advisory is **unreviewed**. Its prose names OkHttp through 5.5.1, while curated affected and patched fields are unknown. The upstream merged change normalizes a terminal dot for certificate-pin matching. The published Android and JVM 5.5.1 source archives lack that change. Maven Central lists 5.5.1 as the latest stable in this line. No fixed stable release or complete affected version range was verified. The direct NVD page was unreadable in the web view. [GitHub advisory][pin-advisory] · [Upstream fix][pin-fix] · [Published Android sources][okhttp-android-sources] · [Published JVM sources][okhttp-jvm-sources] · [Maven version metadata][okhttp-versions] | The reported behavior requires custom pins and a terminal-dot host. The planned API client uses normal platform trust and hostname verification, no custom pins, and canonicalizes discovered names. Keep those conditions. Re-evaluate the release if pinning becomes a requirement. |
| **JSON nesting and stack exhaustion** | The old tagged tree reader provides no general configurable limit for nested containers. Upstream describes the stack exhaustion condition and introduced a nesting-depth check in **1.12.0** (first stable with the fix). The 1.13.0 tag retains `maxNestingDepth` and rolls back an unrelated change to exception wrapping. No separate CVE or authenticated advisory range was verified. [1.7.3 tree reader][json-old-reader] · [Upstream change][json-fix] · [Version 1.12.0][json-112] · [Version 1.13.0][json-113] · [1.13.0 depth configuration][json-113-api] | The planned tree parser consumes untrusted mirror responses. Use the upstream limit and configure an application-level bound with deterministic tests. Keep the decoded body-size limit and sanitize exceptions. Existing Serialization Core 1.7.3 is distinct from the JSON parser. |

Two independent host risks affect the target matrix. Gradle 9.6.0 precedes public fixes for daemon/worker deserialization, a TLS repository fallback and later catalog/daemon integrity issues. Gradle's advisories identify 9.8.1 for the October fixes and 9.9.1/9.9.2 for the later fixes. Public **9.9.3** includes those fixes and is the current supported patch on the 9.9 line. Earlier-minor updates under the paid subscription are outside the recommendation. The local OpenJDK 25.0.3 predates the October updates and the November Base64 fix **CVE-2026-114938**, fixed for the 25 line in **25.0.5.1**. Temurin publishes **25.0.5.1+2**. These are build-tool risks with exposure dependent on inputs and environment. [Gradle daemon advisory][gradle-daemon] · [Gradle catalog advisory][gradle-catalog] · [Gradle TLS advisory][gradle-tls] · [Gradle releases][gradle-releases] · [CERT-EU OpenJDK advisory][jdk-security] · [Temurin eMudhra bulletin][jdk-ca] · [Temurin release][jdk-release]

## Effective compiler and current configuration

| Observation | Evidence |
|---|---|
| Application compiler is `org.jetbrains.kotlin:kotlin-compiler-embeddable:2.2.10`. | `gradlew.bat --offline --no-build-cache :app:dependencyInsight --configuration kotlinCompilerClasspath --dependency kotlin-compiler-embeddable` exited 0 and selected the runtime variant at 2.2.10. AGP 9.5.3's published Gradle runtime variant requests KGP 2.2.10. |
| AGP built-in Kotlin is active. | The Android app and Compose plugins are applied, with no separate Kotlin Android plugin or opt-out. Existing classes are under `built_in_kotlinc`. The app buildscript Compose plugin version 2.2.10, app runtime stdlib 2.2.10 and the Gradle buildscript stdlib constraint 2.3.21 describe different classpaths. [Baseline build environment][baseline-build] · [AGP built-in Kotlin][built-in] |
| Daemon runs Gradle 9.6.0 on Temurin 25.0.3+9-LTS. | An offline settings probe ran successfully. The shell's launcher and the Gradle daemon are distinct. |
| Existing Java/Kotlin target is 11. | Java compatibility is set to 11. Existing debug and release `RadioStation.class` have class-file major version 55, which verifies that class's Kotlin bytecode target. |
| AGP's bundled D8 and R8 report 9.5.29. | Queried `D8 --version` and `R8 --version` from the cached `com.android.tools.build:builder:9.5.3` JAR. Existing Stage 1B.2A ran baseline R8. [Prior stage validation](STAGE-1B.2A.md#validation-and-acceptance) |

## Compatibility analysis and proposed matrix

| Component | Current | Configuration B target and reason |
|---|---|---|
| Kotlin compiler / KGP / Compose compiler | 2.2.10 | **2.4.21** for all three. Stable patch above the Kotlin security fix, with a Kotlin 2.4 JVM stdlib security-support window through December 2027. |
| AGP and D8/R8 | 9.5.3 / 9.5.29 | **9.5.3 / 9.5.29**. Android documents API 37 support, Gradle 9.6.0 as its minimum and JDK 17 as its minimum. The bundled D8/R8 exceeds the documented 9.1.29 minimum for Kotlin 2.4 bytecode. No AGP change is established as necessary. |
| Gradle wrapper | 9.6.0 | **9.9.3** for the public Gradle security fixes. There is no verified overlap between the recommended patched public Gradle line and the fully tested KGP Gradle ranges. This combination must pass the migration build before approval. |
| Daemon and recommended launcher JDK | Temurin 25.0.3+9 daemon | **Temurin 25.0.5.1+2**, retaining major version 25. Install the FLOSS distribution and verify both launcher and daemon in the approved implementation. Gradle supports running on Java 25 from 9.1.0. |
| Compose BOM | 2026.02.01 | **2026.02.01**. The BOM aligns app libraries and excludes the compiler plugin. Keep the existing UI and test compilation baseline. |
| Java source/target and Kotlin JVM target | 11 | **11**. The daemon update does not require Java 25 class files. Assert target 11 and class-file major 55 for compilation samples. |
| Android | min 24 / compile 37 / target 37 | **24 / 37 / 37**. Keep app ID and platform configuration. Installation and execution on a real API 24 system remain an implementation gate. |
| OkHttp | Absent | **`com.squareup.okhttp3:okhttp:5.5.1`** with the correct Android variant and documented trust controls. |
| Serialization JSON | Absent, Core 1.7.3 transitive | **`org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0`** using the tree API. Keeps the 1.12.0 depth fix, reverts broad wrapping of unrelated exceptions and requests the same Kotlin stdlib version as 1.12.0. No Serialization compiler plugin needed. |
| Coroutines Android, JUnit | 1.9.0 transitive, JUnit 4.13.2 test | Declare **`org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0`** when directly used. Retain **JUnit 4.13.2**. Coroutines 1.11.0 is published and requests Core JVM 1.11.0 and stdlib 2.2.20. No security requirement identified here justifies that upgrade. MockWebServer stays deferred. |

Google's built-in Kotlin guidance says the existing top-level Compose plugin can align a newer KGP above the AGP 9.5 default. Maven Central's Compose plugin 2.4.21 POM requests KGP 2.4.21, and that KGP publishes a Gradle 9.6 variant. This is evidence for version selection. The effective future compiler must still be measured from `kotlinCompilerClasspath` and the Compose compiler from actual task inputs, since the version catalog declaration is only a request. Retain built-in Kotlin. If resolution does not align, evaluate an explicit root KGP pin using the documented mechanism before considering an AGP change. [AGP built-in Kotlin][built-in] · [Compose compiler guidance][compose-compiler] · [Compose compiler 2.4.21 POM][compose-pom] · [KGP 2.4.21 metadata][kgp-module] · [AGP 9.5 notes][agp] · [D8/R8 support][r8-support] · [Gradle Java matrix][gradle-java] · [Compose BOM guidance][compose-bom]

JetBrains gives KGP 2.4.20–2.4.21 a **fully tested** range up to Gradle **9.7.0** and AGP **9.3.1**. Its 2.4.20 guidance permits newer Gradle releases with possible warnings or missing feature support. Stable Kotlin **2.5.0** exists but extends the fully tested ranges only to Gradle **9.8.1** and AGP **9.4.1**. Gradle 9.8.1 retains subsequent advisories fixed in the 9.9 line. The Android D8/R8 table consulted specifies Kotlin 2.4 and did not list 2.5. The 2.5.0 security issue identified for Kotlin/Native distribution extraction does not establish a need for that release in this JVM-only Android project. Staying on Kotlin 2.4.21 reduces compiler and bytecode changes. The AGP 9.5.3 and Gradle 9.9.3 combination still needs evidence from an actual build. If the owner requires the fully tested ranges to overlap, hold integration until an acceptable publicly patched combination is available. [KGP matrix][kgp-matrix] · [Kotlin 2.4.20 notes][kotlin-2420] · [Kotlin 2.5.0 notes][kotlin-250] · [Kotlin security notices][kotlin-security] · [Gradle 9.8.1 advisories][gradle-981] · [Gradle 9.9.3 notes][gradle-993]

## Expected dependency graph

These are published requirements and predicted selections. No candidate graph was resolved in the app.

| Candidate axis | Published metadata and expected selection |
|---|---|
| OkHttp root 5.5.1 | Gradle Module Metadata points Android API/runtime variants to `okhttp-android:5.5.1` (AAR) and JVM variants to `okhttp-jvm:5.5.1` (JAR). Verify Android app, Android test and host unit-test selections independently. The Android AAR requires minSdk 21 and minCompileSdk 37. Both variants request **Okio JVM 3.18.1** and Kotlin stdlib **2.1.21**. [Published OkHttp Gradle metadata][okhttp-module] · [Android POM][okhttp-android-pom] · [JVM POM][okhttp-jvm-pom] |
| Okio, AndroidX | Okio JVM 3.18.1 requests stdlib 2.1.21. Android-only OkHttp metadata requests Annotation JVM **1.10.0** and Startup **1.2.0**, currently **1.9.1** and **1.1.1** respectively. Startup 1.2.0 requests Annotation 1.8.1 and Tracing 1.0.0. Expect the higher Annotation 1.10.0 selection, subject to the actual AndroidX graph. [Okio POM][okio-pom] · [Annotation release notes][annotation] · [Startup POM][startup-pom] |
| Serialization and stdlib | JSON JVM 1.12.0 requests Core JVM 1.12.0. JSON JVM 1.13.0 requests **Core JVM 1.13.0**, displacing 1.7.3; its associated BOM is alignment metadata. Both request stdlib 2.4.10. Expect app stdlib **2.4.21** through the aligned Kotlin toolchain. Verify existing constraints and the separately embedded Gradle Kotlin, without forcing a downgrade or copying toolchain packages into the APK. [JSON 1.12.0 POM][json-112-pom] · [JSON 1.13.0 POM][json-113-pom] |
| Coroutines | Explicit Android 1.9.0 requests Core JVM **1.9.0** and stdlib **2.0.0**. Expect unchanged Coroutines Core/Android and the aligned app stdlib to satisfy the request. The Coroutines BOM is metadata. [Coroutines Android POM][coroutines-pom] |

## Manifest, lifecycle and privacy

The 5.5.1 AAR declares `INTERNET` and contributes `okhttp3.internal.platform.PlatformInitializer` metadata to the shared, nonexported `androidx.startup.InitializationProvider`. The permission is acceptable for the future networking implementation. The initializer's published source stores the application context through the platform registry and retrieves the platform instance. The registry enables Android logging support and selects an Android TLS implementation, with a legacy path for devices below Android 10. The initializer declares no Startup dependencies. App Startup runs the provider during process startup. This is process-level setup, with no Activity lifetime or network request in the initializer source. The AAR does not itself introduce an exported component. [Published Android sources][okhttp-android-sources] · [Existing AAR manifest evidence][candidate-aar] · [AndroidX App Startup][app-startup]

On API 24 verify a cold launch, the shared provider's authority, the existing Startup entries, absence of new exported components, and normal TLS verification. The planned client must use HTTPS and default trust/hostname checks, no custom certificate pinning, normalized mirror hostnames and no automatic API redirects. Keep global cleartext disabled and keep request and response data out of application logs. Future requests expose normal connection metadata to the destination when made. This stage leaves the manifest untouched. [Android network security configuration][android-network]

## Alternatives

| Configuration | Security and compatibility | Maintenance, footprint and licensing |
|---|---|---|
| **A — Conservative**. Existing compiler 2.2.10, AGP 9.5.3, Gradle 9.6.0 and Temurin 25.0.3. OkHttp 4.12.1 and platform `android.util.JsonReader`. | Includes OkHttp's eMudhra mitigation. Requires explicit depth and decoded-size limits and tests against the Android reader. Leaves the Kotlin, Gradle and build-JDK fixes outstanding. The OkHttp JAR has no AndroidManifest and does not add the OkHttp Startup entry. Requires an intentional permission decision when networking is implemented. | Smallest added dependency set. Published POM requests Okio 3.6.0 and Kotlin stdlib JDK8 1.8.21. Android reader adds no Maven library. More manual parsing and Android-specific testing. Apache-2.0 OkHttp/Okio. The 4.x release is a maintenance path. [Previous archive audit][candidate-aar] · [Android JsonReader][android-json] |
| **B — Modernized**. Kotlin/Compose 2.4.21, AGP 9.5.3, Gradle 9.9.3, Temurin 25.0.5.1+2, OkHttp 5.5.1 and JSON 1.13.0. | Addresses the targeted Kotlin, Gradle, JDK and CA issues. Uses the JSON nesting fix and avoids the pinning case. Has a cross-vendor compatibility gap and must pass a build with release optimization and API 24 runtime checks. | Current 5.x client and guarded Java/Kotlin parser with straightforward host tests. Adds JSON, Okio and Android variant initialization, changes existing Core/Startup/Annotation selections. Inspect their notices and packaged footprint. **Recommended for validation.** |
| **C — Minimal-change hybrid**. Existing compiler, AGP, Gradle and JDK, with OkHttp 5.5.1 and bounded platform `JsonReader`. | OkHttp metadata suggests compatibility with compileSdk 37, API 24 and the existing stdlib. TLS mitigation and Startup behavior are the same as B. Disabling task-output caches reduces one exposure and leaves the existing build-host vulnerabilities in place. | Smaller new runtime graph than B, with more manual parsing than JSON tree. No separate JSON runtime license. Useful only for a controlled, temporary compatibility investigation if needed. |

## Build-cache security

The checked-in configuration enables Gradle **configuration cache**. This stores configuration state and is distinct from caching task outputs. The offline settings probe used no `--no-build-cache` override and reported `buildCacheEnabled=false`, no configured remote backend, and the default enabled local backend **if task-output caching is requested**. The project does not declare remote caching. This observation covers the local invocation only. Other users, CI flags, init scripts, copied directories and global Gradle properties can change the exposure. Kotlin incremental compilation maintains separate state and is normally enabled for Kotlin/JVM. The vendor advisory does not establish that only remote Gradle task-output caching can reach the vulnerable path. [Gradle build cache][gradle-cache] · [Kotlin compilation caches][kotlin-caches] · [JetBrains advisory][kotlin-security]

Until the patched compiler is verified, use trusted checkouts, keep remote task-output caching disabled, use `--no-build-cache` for pre-migration validation, and avoid restoring untrusted local or CI-produced task outputs, project build directories, Kotlin incremental metadata and configuration state. Use an isolated Gradle user home and trusted, verified dependency inputs for security-sensitive builds. For a clean diagnostic build, use fresh project state and consider disabling incremental compilation/configuration cache temporarily if investigating an issue. These controls trade build speed for reduced reuse. They do not patch the compiler or establish reproducibility. Use the fixed compiler for the implementation and keep the newer Gradle/JDK controls independent of the Kotlin fix.

## Licensing and F-Droid

| Scope | Policy assessment |
|---|---|
| Runtime | The published OkHttp and Okio metadata, Kotlin stdlib, Serialization JSON/Core, Coroutines, and reviewed AndroidX Startup/Annotation sources and metadata are Apache-2.0. The proposed closure shows no mandatory Google Play Services, paid API, analytics, tracking SDK or proprietary runtime library. Validate the entire selected artifact graph and notices at integration. OkHttp's trust mitigation must remain effective without Play Services. [OkHttp Android POM][okhttp-android-pom] · [Kotlin license][kotlin-license] · [Serialization license][json-license] · [Coroutines license][coroutines-license] · [AndroidX license][androidx-license] |
| Build tooling | Gradle and the reviewed AGP and Kotlin/Compose sources and metadata use Apache-2.0. Bundled D8/R8 has the upstream BSD-style three-clause license. Eclipse Temurin is OpenJDK under GPLv2 with the Classpath Exception where specified, with additional component notices. These build tools are separate from the application APK. The official SDK distribution and its components are subject to their own terms. Retain the matching upstream license and notices if distributing tool binaries. [Gradle license][gradle-license] · [AGP POM][agp-pom] · [D8/R8 license][r8-license] · [OpenJDK license][jdk-license] |
| Testing | JUnit 4.13.2 is EPL-1.0 and Hamcrest Core 1.3 is BSD-3-Clause. Both remain in test scope. Do not ship them in the release APK or rely on EPL-1.0 as a compatible application runtime license. Any future MockWebServer version and test graph require the separate 1C audit. [JUnit license][junit-license] · [Hamcrest license][hamcrest-license] |

Apache-2.0 and BSD-3-Clause are compatible with GPLv3. Preserve upstream license texts, copyrights, attributions and applicable NOTICE content from each selected archive or associated source. Confirm corresponding source availability and update the artifact-level audit and `THIRD_PARTY_LICENSES.md` during implementation. Reviewed license families do not complete the exact binary inventory. [GNU compatibility guidance][gpl-compatibility] · [Apache license terms][apache-license]

F-Droid allows trusted repositories subject to its FLOSS and build rules. Validate that a clean F-Droid-compatible worker can obtain the pinned free JDK, Gradle wrapper, open-source plugins and required SDK. Verify release build instructions and independent output reproducibility using equivalent tooling. The policy decision for access to remote catalogs and future media still requires separate review if functionality changes. No F-Droid build, reproducibility test or inclusion decision was verified. [F-Droid inclusion policy][fdroid] · [F-Droid reproducibility guidance][fdroid-repro]

## Migration and rollback

1. Obtain approval for the exact B stack and for testing the Gradle/KGP/AGP combination beyond the fully tested overlap. Use an isolated checkout with no shared task-output cache. Record resolved variants, manifest and baseline validation evidence.
2. Make a separate toolchain-only change with Gradle 9.9.3, Temurin 25.0.5.1+2 and the Kotlin/Compose 2.4.21 request. Keep AGP and the Compose BOM stable. Verify the official Gradle distribution and Wrapper JAR hashes independently, verify the JDK's release checksum and provenance, and confirm the launcher and daemon before first execution. Confirm the application compiler and Compose plugin, Java/Kotlin target and actual AGP/D8/R8. Investigate Gradle deprecations and Lint results without blanket suppression.
3. Gate runtime dependency integration on debug, release, bundle and test success with the toolchain-only change. Then make a separate dependency change for OkHttp, Serialization JSON and Coroutines. Resolve and compare debug/release and the two test graphs, inspect licenses and manifests, verify both Android variants and host tests, and measure release size and cold start.
4. If the dependency validation fails, discard the dependency change while retaining the last verified secure toolchain. If the toolchain-only change fails, discard that candidate change and pause dependency integration. Re-check the baseline in an isolated trusted environment with cache safeguards if necessary. Do not distribute or use an unverified candidate or knowingly fall back to the affected build tools for untrusted builds. Keep the two changes separately reviewable so rollback does not touch production sources or unrelated user work.

## Implementation acceptance criteria

- Resolve the effective application compiler, KGP and Compose compiler all at 2.4.21. Verify Gradle 9.9.3, Temurin 25.0.5.1+2, AGP 9.5.3, D8/R8 9.5.29, Java/Kotlin target 11 and SDK 24/37/37. Use official, verified distributions and keep remote task-output caching off.
- Run `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleRelease`, `bundleRelease` and available-device instrumentation. Inspect actual test totals, Lint differences, R8 results and the packaged artifacts. Investigate new findings. Install and launch the app on API 24 and exercise the initializer path.
- Record Android and JVM variants, resolved stdlib, Okio, Startup, Annotation, Serialization Core and Coroutines in all relevant graphs. Review exact Maven checksums, licenses and notices, and verify that no Play Services or unapproved SDKs enter the closure.
- Verify the expected manifest delta, the existing and new Startup entries, no new exported components, and no global cleartext enablement. When transport is implemented separately, test normal certificate/hostname trust on the minimum API, redirect rejection, bounded JSON depth and decoded size, and cancellation.
- Keep candidate acceptance conditional on reproducible resolution in the approved build environment. Verify F-Droid separately before claiming its acceptance or reproducibility.

## Remaining risks and audit status

The public, patched Gradle line falls outside the fully tested Gradle range for Kotlin 2.4.21, and AGP 9.5.3 is above JetBrains' fully tested AGP ceiling. The proposed combination, runtime graph, R8 behavior under the new compiler and effective candidate startup on API 24 were not run. The first fixed published OkHttp release for the pinning report is unconfirmed. Keep pinning out of the design. JetBrains did not disclose the exact affected Kotlin cache implementation in the public advisory.

This research used existing repository configuration, baseline artifacts, offline Gradle introspection and official public POMs, Gradle Module Metadata, source archives and advisories. It changed only this report. Start an approved toolchain-only migration and compatibility check before returning to dependency integration.

## Sources and verification date

Public sources and local observations were checked on **2026-12-04**. Preparation included [AGENTS.md](../../AGENTS.md), the [approved architecture](../ARCHITECTURE.md), [Stage 1B.1](STAGE-1B.1.md), [Stage 1B.2A](STAGE-1B.2A.md), [THIRD_PARTY_LICENSES.md](../../THIRD_PARTY_LICENSES.md) and the existing dependency, artifact, license and manifest reports. The earlier baseline build and test results are attributed to Stage 1B.2A.

[kotlin-security]: https://www.jetbrains.com/privacy-security/issues-fixed/?product=Kotlin
[kotlin-cve]: https://nvd.nist.gov/vuln/detail/CVE-2026-53914
[go-cve]: https://pkg.go.dev/vuln/GO-2026-6809
[google-ca]: https://blog.google/security/protecting-chrome-and-android-users-from-compromised-emudhra-intermediate-ca-certificates/
[okhttp-ca]: https://publicobject.com/2026/10/20/mitigating-bad-roots-in-okhttp/
[okhttp-changes]: https://lysine.dev/okhttp/changelogs/changelog/
[pin-advisory]: https://github.com/advisories/GHSA-p22c-cv6w-qc6x
[pin-fix]: https://github.com/lysine-dev/okhttp/pull/9734
[okhttp-versions]: https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp/maven-metadata.xml
[okhttp-android-sources]: https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp-android/5.5.1/okhttp-android-5.5.1-sources.jar
[okhttp-jvm-sources]: https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp-jvm/5.5.1/okhttp-jvm-5.5.1-sources.jar
[json-old-reader]: https://raw.githubusercontent.com/Kotlin/kotlinx.serialization/v1.7.3/formats/json/commonMain/src/kotlinx/serialization/json/internal/JsonTreeReader.kt
[json-fix]: https://github.com/Kotlin/kotlinx.serialization/pull/3246
[json-112]: https://github.com/Kotlin/kotlinx.serialization/releases/tag/v1.12.0
[json-113]: https://github.com/Kotlin/kotlinx.serialization/releases/tag/v1.13.0
[json-113-api]: https://raw.githubusercontent.com/Kotlin/kotlinx.serialization/v1.13.0/formats/json/commonMain/src/kotlinx/serialization/json/Json.kt
[gradle-security]: https://github.com/gradle/gradle/security/advisories
[gradle-daemon]: https://github.com/gradle/gradle/security/advisories/GHSA-xwqc-3h47-hg64
[gradle-catalog]: https://github.com/gradle/gradle/security/advisories/GHSA-3cfg-jpcr-gfp3
[gradle-tls]: https://github.com/gradle/gradle/security/advisories/GHSA-j5m7-59rp-24f5
[gradle-releases]: https://gradle.org/releases/
[gradle-981]: https://docs.gradle.org/9.8.1/release-notes.html
[gradle-993]: https://docs.gradle.org/9.9.3/release-notes.html
[gradle-java]: https://docs.gradle.org/current/userguide/compatibility.html
[gradle-cache]: https://docs.gradle.org/current/userguide/build_cache.html
[jdk-security]: https://cert.europa.eu/publications/security-advisories/2026-021/
[jdk-ca]: https://adoptium.net/news/2026/10/temurin-october-2026-emudhra
[jdk-release]: https://github.com/adoptium/temurin25-binaries/releases/tag/jdk-25.0.5.1%2B2
[baseline-build]: ../audits/stage-1b2a/baseline/buildEnvironment.txt
[candidate-aar]: ../audits/stage-1b2a/artifact-supplement.txt
[built-in]: https://developer.android.com/build/migrate-to-built-in-kotlin
[kgp-matrix]: https://kotlinlang.org/docs/gradle-configure-project.html
[kotlin-2420]: https://kotlinlang.org/docs/whatsnew2420.html
[kotlin-250]: https://kotlinlang.org/docs/whatsnew25.html
[kotlin-caches]: https://kotlinlang.org/docs/gradle-compilation-and-caches.html
[compose-compiler]: https://kotlinlang.org/docs/compose-compiler-migration-guide.html
[compose-pom]: https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/compose-compiler-gradle-plugin/2.4.21/compose-compiler-gradle-plugin-2.4.21.pom
[kgp-module]: https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/2.4.21/kotlin-gradle-plugin-2.4.21.module
[compose-bom]: https://developer.android.com/develop/ui/compose/bom
[agp]: https://developer.android.com/build/releases/agp-9-5-0-release-notes
[agp-pom]: https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/9.5.3/gradle-9.5.3.pom
[r8-support]: https://developer.android.com/build/kotlin-support
[okhttp-module]: https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp/5.5.1/okhttp-5.5.1.module
[okhttp-android-pom]: https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp-android/5.5.1/okhttp-android-5.5.1.pom
[okhttp-jvm-pom]: https://repo.maven.apache.org/maven2/com/squareup/okhttp3/okhttp-jvm/5.5.1/okhttp-jvm-5.5.1.pom
[okio-pom]: https://repo.maven.apache.org/maven2/com/squareup/okio/okio-jvm/3.18.1/okio-jvm-3.18.1.pom
[annotation]: https://developer.android.com/jetpack/androidx/releases/annotation
[startup-pom]: https://dl.google.com/dl/android/maven2/androidx/startup/startup-runtime/1.2.0/startup-runtime-1.2.0.pom
[json-112-pom]: https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-serialization-json-jvm/1.12.0/kotlinx-serialization-json-jvm-1.12.0.pom
[json-113-pom]: https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-serialization-json-jvm/1.13.0/kotlinx-serialization-json-jvm-1.13.0.pom
[coroutines-pom]: https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-android/1.9.0/kotlinx-coroutines-android-1.9.0.pom
[app-startup]: https://developer.android.com/topic/libraries/app-startup
[android-network]: https://developer.android.com/privacy-and-security/security-config
[android-json]: https://developer.android.com/reference/android/util/JsonReader
[kotlin-license]: https://github.com/JetBrains/kotlin/blob/v2.4.21/license/LICENSE.txt
[json-license]: https://github.com/Kotlin/kotlinx.serialization/blob/v1.13.0/LICENSE.txt
[coroutines-license]: https://github.com/Kotlin/kotlinx.coroutines/blob/1.9.0/LICENSE.txt
[androidx-license]: https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt
[gradle-license]: https://github.com/gradle/gradle/blob/v9.9.3/LICENSE
[r8-license]: https://r8.googlesource.com/r8/+/refs/heads/main/LICENSE
[jdk-license]: https://github.com/openjdk/jdk25u/blob/master/LICENSE
[junit-license]: https://github.com/junit-team/junit4/blob/r4.13.2/LICENSE-junit.txt
[hamcrest-license]: https://github.com/hamcrest/JavaHamcrest/blob/hamcrest-java-1.3/LICENSE.txt
[gpl-compatibility]: https://www.gnu.org/licenses/license-compatibility.html
[apache-license]: https://www.apache.org/licenses/LICENSE-2.0
[fdroid]: https://f-droid.org/en/docs/Inclusion_Policy/
[fdroid-repro]: https://f-droid.org/en/docs/Reproducible_Builds/
