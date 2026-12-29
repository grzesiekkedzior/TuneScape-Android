# Stage 1B.2A — Dependency Integration and Final License Audit

## Executive summary

**Status: BLOCKED.** The approved networking set did not pass the integration gate. OkHttp 5.1.0 precedes the upstream mitigation for an Android-relevant certificate trust incident. Its Android AAR also declares the `INTERNET` permission, which this stage prohibits adding, and an AndroidX Startup initializer. Kotlin Serialization JSON 1.7.3 lacks the later nesting-depth protection for the planned parsing of external JSON. The existing Coroutines 1.9.0 archives matched the independently fetched copies. The stage kept the existing dependency declarations and graph intact while the mandatory checks for the set remain unresolved.

## Baseline dependency inventory

The audit started with a clean `feature/architecture-foundation` at `5477eea`. The app uses minSdk 24, compileSdk and targetSdk 37, Java source and target 11, Kotlin/Compose plugin 2.2.10, AGP 9.5.3, Gradle 9.6.0, and a Temurin 25.0.3 Gradle daemon. The Foojay settings plugin is pinned to 1.0.0. JUnit 4.13.2 continues to serve the existing test suite.

| Classpath | Dependency tree captured before any declaration changes |
|---|---|
| Debug runtime | [debugRuntimeClasspath.txt](../audits/stage-1b2a/baseline/debugRuntimeClasspath.txt) |
| Release runtime | [releaseRuntimeClasspath.txt](../audits/stage-1b2a/baseline/releaseRuntimeClasspath.txt) |
| JVM unit test runtime | [debugUnitTestRuntimeClasspath.txt](../audits/stage-1b2a/baseline/debugUnitTestRuntimeClasspath.txt) |
| Android instrumented test runtime | [debugAndroidTestRuntimeClasspath.txt](../audits/stage-1b2a/baseline/debugAndroidTestRuntimeClasspath.txt) |

The reports identify direct requests, transitive edges, selected versions, substitutions and constraints. The [selected-variant attributes](../audits/stage-1b2a/baseline/selected-variants.txt) distinguish Android AARs, JVM JARs, and platform constraints. BOMs such as Compose, Coroutines and Serialization are metadata constraints. The [build environment](../audits/stage-1b2a/baseline/buildEnvironment.txt) records the project buildscript classpath, including AGP and Kotlin plugin dependencies. The separate Foojay settings marker resolves to `org.gradle.toolchains:foojay-resolver:1.0.0`. Cached metadata exposes a `shadowRuntimeElements` variant without external runtime edges. Its JAR contains relocated Gson classes, so an empty external dependency list does not imply the absence of bundled code. [Foojay plugin metadata](https://plugins.gradle.org/plugin/org.gradle.toolchains.foojay-resolver-convention/1.0.0)

The baseline resolves Kotlin stdlib 2.2.10, Coroutines Android and Core JVM 1.9.0, Serialization Core JVM 1.7.3, Annotation JVM 1.9.1, and Startup 1.1.1. Existing 1.8.1 Coroutines requests resolve to 1.9.0. The proposed OkHttp Android and Serialization JSON JVM modules are absent from the baseline.

## Security advisory review

Checked the upstream GitHub Security Advisories pages and release sources for OkHttp, Okio, Kotlin Serialization and Coroutines. The [OSV batch lookup](../audits/stage-1b2a/security-lookup.txt) returned no matching entries for 14 exact Maven versions. The OkHttp NVD pages for the recent certificate issues did not yield readable records in the web view, so those lookups provide no negative evidence. Cross-checked the official GitHub Advisory Database, NVD and vendor/maintainer sources as applicable. Package-index results have limits, particularly for platform trust incidents and issues documented before an advisory exists. [OSV API](https://google.github.io/osv.dev/api/) · [OkHttp advisories](https://github.com/square/okhttp/security/advisories) · [Okio advisories](https://github.com/square/okio/security/advisories) · [Serialization advisories](https://github.com/Kotlin/kotlinx.serialization/security/advisories) · [Coroutines advisories](https://github.com/Kotlin/kotlinx.coroutines/security/advisories)

| Finding | Applicability and decision |
|---|---|
| OkHttp 5.1.0 and CVE-2026-111943 | **Blocks.** The upstream mitigation was published in 4.12.1 and 5.5.1. The underlying trust problem can affect Android devices whose platform trust configuration is unpatched. TuneScape targets API 24 and cannot assume Google Play Services or an up-to-date device trust store. Ordinary hostname validation does not replace the missing trust mitigation. [Upstream changelog](https://lysine.dev/okhttp/changelogs/changelog/) · [Maintainer security notice](https://publicobject.com/2026/10/20/mitigating-bad-roots-in-okhttp/) |
| OkHttp certificate pinning and CVE-2026-129482 | The GitHub database entry is unreviewed and describes configured certificate pins with trailing-dot hostnames. Stage 1B.1 calls for standard CA and hostname validation with no configured pins and normalized DNS names. The described bypass does not apply to that design. Reassess if custom pins are proposed. [GitHub Advisory Database](https://github.com/advisories/GHSA-p22c-cv6w-qc6x) |
| OkHttp redirects | The upstream issue concerns redirecting to destinations outside an application's intended trust boundary. The planned API client must disable redirects and restrict hosts. The finding is a configuration requirement for future code. The current app has no HTTP client. Subsequent 5.x release notes also describe correcting delayed timeout behavior in the Okio 3.16.x line. The 5.1.0 candidate requests Okio 3.15.0. [Upstream redirect issue](https://github.com/lysine-dev/okhttp/issues/9476) · [OkHttp changelog](https://github.com/lysine-dev/okhttp/blob/main/CHANGELOG.md) |
| Okio 3.15.0 and CVE-2023-3635 | The published fix is in 3.4.0, so that advisory does not affect the Okio candidate. The same applies to the 3.6.0 requested by the proposed OkHttp 4.12.1 alternative. Review the resolved line again with any alternative. [GitHub advisory](https://github.com/advisories/GHSA-w33c-445m-f8w7) · [NVD](https://nvd.nist.gov/vuln/detail/CVE-2023-3635) · [OSV](https://osv.dev/vulnerability/ECHO-c075-90b2-2ac9) |
| Serialization JSON 1.7.3 and external input | **Blocks.** The tagged JSON tree reader has no configured nesting limit covering all containers. The upstream 1.12.0 release added a nesting-depth check to prevent stack overflow on deeply nested input. The proposed tree parser would read untrusted mirror responses, and a byte limit alone leaves deep nesting possible. The upstream change is a concrete risk finding even without a package advisory. Existing Serialization Core is outside this JSON-parser finding. [1.7.3 tree reader](https://raw.githubusercontent.com/Kotlin/kotlinx.serialization/v1.7.3/formats/json/commonMain/src/kotlinx/serialization/json/internal/JsonTreeReader.kt) · [Upstream depth-limit change](https://github.com/Kotlin/kotlinx.serialization/pull/3246) · [1.12.0 release](https://github.com/Kotlin/kotlinx.serialization/releases/tag/v1.12.0) |
| Coroutines Android/Core JVM 1.9.0 | No applicable advisory was identified in the checked sources. The artifacts and versions already resolve in the baseline. This is an older release of an actively maintained upstream project. A future direct declaration of the same version needs only graph confirmation and a refreshed advisory check. [1.9.0 release](https://github.com/Kotlin/kotlinx.coroutines/releases/tag/1.9.0) · [Upstream releases](https://github.com/Kotlin/kotlinx.coroutines/releases) |
| Existing Kotlin build tooling and CVE-2026-53914 | NVD reports unsafe Kotlin build-cache metadata deserialization before 2.4.20. Kotlin plugin 2.2.10 is in that version range. This pertains to build-time handling of untrusted cache metadata. The baseline validation did not exercise a shared remote build cache. Treat cache provenance as a separate build-host issue and obtain separate owner approval for any tooling change. [NVD](https://nvd.nist.gov/vuln/detail/CVE-2026-53914) |

## Approved pins and graph outcome

| Conditionally approved coordinate | Scope | Outcome |
|---|---|---|
| `com.squareup.okhttp3:okhttp:5.1.0` | Runtime | Blocked by TLS trust and manifest findings. |
| `org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3` | Runtime | Blocked for the intended untrusted JSON parsing path. |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0` | Runtime | Existing transitive selection verified. Explicit declaration deferred with the incomplete dependency set. |

No modules were admitted to Gradle. [Final comparison](../audits/stage-1b2a/final-comparison.txt) records an offline re-resolution of the four existing trees and selected variants. Mechanically adding the proposed Android client would request Okio JVM 3.15.0, Annotation JVM 1.9.1 and Startup 1.2.0. Its JVM variant requests Okio JVM 3.15.0 and stdlib 2.2.0. The AndroidX Annotation and stdlib versions would need a resolved comparison, given the existing Annotation JVM 1.9.1 and stdlib 2.2.10. The Startup change from 1.1.1 to 1.2.0 is a **published dependency request**, not an actual upgrade. JSON would add a JVM parser alongside Core 1.7.3. MockWebServer3 remains deferred to 1C.

## Artifact-level licenses and notices

[Artifact intake](../audits/stage-1b2a/artifact-intake.txt) records exact coordinates, AAR/JAR scope, repository URLs, SHA-256, POM fields, license entries and relevant manifest content from downloaded archives. [Supplemental verification](../audits/stage-1b2a/artifact-supplement.txt) records corrected Google checksum parsing, matching baseline-cache bytes where available, and alternative metadata. [License provenance](../audits/stage-1b2a/license-provenance.txt) records tagged upstream copies and authoritative Google Maven POM licenses. Archive files stayed in the ignored build directory.

| Artifact family and reviewed variants | Source and license | Findings |
|---|---|---|
| OkHttp 5.1.0 root JAR, Android AAR, JVM JAR (candidate runtime variants) | [Square tagged sources](https://github.com/square/okhttp/tree/parent-5.1.0), Apache-2.0 | Maven Central POM and SHA-256 matched. The audited JARs, AAR and the AAR's `classes.jar` lacked a standalone license or notice entry. Preserve Square copyright and upstream source notices, including the tagged README notice, if using this family. |
| Okio JVM 3.15.0 (candidate transitive runtime) | [Tagged Okio sources](https://github.com/square/okio/tree/parent-3.15.0), Apache-2.0 | Maven Central POM and SHA-256 matched. The JAR lacked a standalone license/notice entry. Preserve the tagged license and attributed notices. |
| Serialization JSON JVM 1.7.3 and Core JVM 1.7.3 (candidate runtime and existing runtime) | [JetBrains tagged sources](https://github.com/Kotlin/kotlinx.serialization/tree/v1.7.3), Apache-2.0 | Maven Central POMs and hashes matched. Neither JAR carried a standalone license/notice entry. Core JAR matched the baseline cache. |
| Coroutines Android and Core JVM 1.9.0 (existing runtime and proposed direct declaration) | [JetBrains tagged sources](https://github.com/Kotlin/kotlinx.coroutines/tree/1.9.0), Apache-2.0 | Both JARs matched Maven Central's SHA-256 and the cache. Neither carried a standalone license/notice entry. Their POM metadata and upstream tagged license establish license provenance. |
| Kotlin stdlib 2.2.10 (existing runtime) | [Kotlin tagged sources](https://github.com/JetBrains/kotlin/tree/v2.2.10), Apache-2.0 POM | The downloaded JAR matched the cached copy. The repository returned 404 for its SHA-256 sidecar. Retain the upstream license and review file-level terms for a complete baseline audit. |
| AndroidX Annotation JVM 1.9.1 and Startup 1.1.1/1.2.0 (existing and proposed runtime) | [AndroidX source tree](https://android.googlesource.com/platform/frameworks/support/), Apache-2.0 | Google Maven POM licenses and archive SHA-256 verified. Annotation 1.9.1 and Startup 1.2.0 embed license texts. Startup 1.1.1 does not. Its 1.2.0 POM continues to request Tracing 1.0.0 and raises the requested Annotation version to 1.8.1. Unchanged baseline components still require the separate full baseline audit. |

Apache-2.0 is compatible with GPLv3. Keep the upstream license terms, relevant copyright and attribution and any applicable NOTICE content when redistributing. The [license evidence](../licenses/stage-1b2a/README.md) contains audited source license texts and embedded AndroidX license copies. No standalone NOTICE file was found in the reviewed archives. This does not establish that the wider upstream distribution has no notices or that every file in the existing application has been audited. JUnit on EPL-1.0 stays in test scope. The project's GPL license text is untouched. [Apache-2.0 conditions](https://www.apache.org/licenses/LICENSE-2.0) · [GNU compatibility guidance](https://www.gnu.org/licenses/license-compatibility.html)

## Manifest and Android runtime

[Merged debug and release manifest inventory](../audits/stage-1b2a/merged-manifests.txt) records the current application manifests after baseline builds. Both already have a nonexported AndroidX Startup provider with EmojiCompat, ProcessLifecycle and ProfileInstaller initializers, along with the existing ProfileInstaller receiver protected by `android.permission.DUMP` and the main activity. Debug has Compose tooling/test activities. There is no `INTERNET` permission, service declaration, or explicit cleartext or network security configuration change from this stage.

The **unmerged** OkHttp 5.1.0 Android AAR declares `INTERNET` and contributes `okhttp3.internal.platform.PlatformInitializer` metadata to the shared, nonexported Startup provider. If admitted, it would request network access during manifest merging and schedule OkHttp platform setup through Startup when the application process starts. The user prohibits adding a network permission in this stage. Startup 1.2.0 itself keeps the provider nonexported, has minSdk 21 and minCompileSdk 34, and contains changes to initialization behavior and multiprocess discovery described upstream. OkHttp's 5.5.1 Android alternative retains the permission and initializer. No merged manifest with either candidate was generated, and no new initialization ran. [OkHttp tagged Android source](https://github.com/square/okhttp/tree/parent-5.1.0) · [AndroidX Startup release notes](https://developer.android.com/jetpack/androidx/releases/startup)

## Exact alternatives and compatibility

- **OkHttp:** Propose `com.squareup.okhttp3:okhttp:4.12.1` for the owner's next review. It contains the upstream trust mitigation. Its published JAR has no AndroidManifest and requests Okio 3.6.0 and Kotlin stdlib JDK8 1.8.21. This avoids the known OkHttp 5 AAR manifest contribution and suggests compatibility with Kotlin 2.2.10. Verify the full graph, API 24 runtime and release optimization before approving. The 4.x line is a maintenance choice, so reassess support and advisory coverage before adoption. The alternative `com.squareup.okhttp3:okhttp:5.5.1` provides the same trust fix, with its Android AAR requiring minCompileSdk 37 and minSdk 21. It requests Annotation JVM 1.10.0, Startup 1.2.0, and Okio JVM 3.18.1, and needs explicit approval for its merged permission and initializer. The alternatives were inspected in isolation. [Maintainer security notice](https://publicobject.com/2026/10/20/mitigating-bad-roots-in-okhttp/) · [Published metadata and archive observations](../audits/stage-1b2a/artifact-supplement.txt)
- **JSON:** The exact upstream fixed candidate is `org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0`. The published JVM POM requests Kotlin stdlib 2.4.10 and Serialization Core JVM 1.12.0, above the current project versions. It cannot be approved under the unchanged toolchain scope. If Kotlin 2.2.10 stays, propose Android's API 24-provided `android.util.JsonReader` with a tested explicit depth bound, strict parsing and bounded body sizes. The platform option adds no Maven module and calls for owner agreement on the architecture decision and a testing plan for Android's actual implementation. [Kotlin release](https://github.com/Kotlin/kotlinx.serialization/releases/tag/v1.12.0) · [Android JsonReader](https://developer.android.com/reference/android/util/JsonReader)
- **Toolchain and API 24:** The unchanged project produced a debug APK, minified release APK and release AAB with its existing toolchain. Candidate AAR metadata and published JVM dependency requirements are useful compatibility evidence. No candidate classpath, R8 build or device run was performed. The configured emulator is API 37 and no API 24 device or AVD was available. API 24 runtime compatibility remains unverified. No emulator image was downloaded.
- **F-Droid:** The proposed dependencies and reviewed alternatives come from FLOSS upstream sources and repositories recognized by the inclusion policy. The inspected coordinates show no mandatory Play Services dependency. Full variant resolution, corresponding source availability for the selected closure, audited notices, trust fixes independent of Play Services, toolchain suitability, and the publication policy must still be verified. No F-Droid build or reproducibility test was performed. [F-Droid Inclusion Policy](https://f-droid.org/en/docs/Inclusion_Policy/)

## Supply-chain integrity

After separate approval, use Gradle dependency verification for artifact and metadata SHA-256, and independently validate publisher signatures where available. Review every bootstrapped entry against trusted provenance. A checksum downloaded from the same origin detects a mismatch but gives no independent authenticity proof. Lock approved application and test classpaths after validating variants and reconcile them with build plugin pins. Keep Google Maven, Maven Central and the existing Gradle Plugin Portal configuration, with no executable scripts downloaded for this audit. Preserve the wrapper distribution SHA-256 and validate the wrapper JAR itself against official Gradle checksums. Document known-good JDK and SDK inputs, prepare the verified dependency cache, and test a clean rebuild with offline dependency resolution. The offline tree comparison in this stage does not demonstrate artifact reproducibility or an offline release build. Do not accept untrusted build caches. No verification metadata, locking or CI changes were made. [Gradle dependency verification](https://docs.gradle.org/current/userguide/dependency_verification.html) · [Dependency locking](https://docs.gradle.org/current/userguide/dependency_locking.html) · [Wrapper integrity](https://docs.gradle.org/current/userguide/gradle_wrapper.html)

## Validation and acceptance

All commands apply to the existing configuration. Results are reported separately from the blocked integration.

| Check | Result |
|---|---|
| `.\gradlew.bat assembleDebug` | Exit 0. Existing debug APK was up to date. |
| `.\gradlew.bat testDebugUnitTest` | Exit 0. Repeated with `:app:testDebugUnitTest --rerun`. XML confirms 8 tests, 0 failures, 0 errors, 0 skips. |
| `.\gradlew.bat lintDebug` | Exit 0. Reports 0 errors and the same 16 warnings as Stage 1A (6 `GradleDependency`, 1 `NewerVersionAvailable`, 1 `ObsoleteLintCustomCheck`, 1 `RedundantLabel`, 7 `UnusedResources`). |
| `.\gradlew.bat assembleRelease` | Exit 0. R8 ran and produced the unsigned release APK. The build packaged the existing `libandroidx.graphics.path.so` without stripping debug symbols. |
| `.\gradlew.bat bundleRelease` | Exit 0. Release AAB produced with the existing configuration. |
| `.\gradlew.bat connectedDebugAndroidTest` | Exit 0 on the existing API 37 AVD. XML confirms the application ID test passed with 0 skips. A separate install and cold launch of the debug APK displayed the existing Compose greeting. |

| Acceptance criterion | Result |
|---|---|
| Approved pins pass security review | **FAIL** — two mandatory candidates were rejected for their intended use. |
| Exact resolved artifacts and transitive changes documented | **BLOCKED** for a candidate graph. Baseline trees, variants and unchanged final comparison are recorded. |
| Newly introduced components have verified FLOSS licenses | **BLOCKED** for the final candidate closure. The inspected artifacts are identified and no components were admitted. |
| GPL-3.0-only compatibility is established | **BLOCKED** for a final resolved candidate closure. Apache-2.0 compatibility was confirmed for inspected artifacts. |
| Required third-party license texts and notices are preserved | **PASS** for the current stage's audited evidence. No component was added to the distribution. |
| No proprietary runtime dependency is introduced | **PASS**. |
| No advertising or tracking SDK is introduced | **PASS**. |
| Manifest changes are understood and acceptable | **BLOCKED** for the candidate. AAR changes were identified. The actual merged application manifests have no integration delta. |
| Debug build succeeds | **PASS** on the baseline. |
| Release build succeeds | **PASS** on the baseline. |
| AAB generation succeeds | **PASS** on the baseline. |
| Existing unit tests pass | **PASS** on the baseline. |
| Lint reports no new errors | **PASS** on the baseline. |
| Existing application functionality is preserved | **PASS** on the baseline. |
| No production implementation is introduced | **PASS**. |
| Unverified conditions are explicitly documented | **PASS**. API 24 runtime, candidate optimization, final artifact closure and F-Droid acceptance stay unverified. |

## Owner decisions and Stage 1B.2B

Resolve the dependency gate before starting transport implementation. Approve an exact patched OkHttp candidate for a new resolved-graph and manifest audit. Decide whether to retain Kotlin 2.2.10 with a bounded platform JSON reader or authorize evaluation of the depth-limited Serialization release and its toolchain implications. Handle the Kotlin build-cache advisory separately. Keep the Coroutines version at the existing pin for a future direct declaration and leave MockWebServer3 in 1C. Start Stage 1B.2B only after approval, final artifact/manifest review and available-device compatibility testing.

## Source verification date

Public upstream source, advisories, publisher metadata and artifacts cited above were reviewed on **2026-12-04**. Core scope and the original proposal come from [AGENTS.md](../../AGENTS.md), the [README](../../README.md), the [approved architecture](../ARCHITECTURE.md), [Stage 1A](STAGE-1A.md), [Stage 1B.1](STAGE-1B.1.md), the [earlier release dependency report](../dependencies-release.txt), and the [project license inventory](../../THIRD_PARTY_LICENSES.md). The audit dated above supersedes the earlier candidate pins for integration decisions.
