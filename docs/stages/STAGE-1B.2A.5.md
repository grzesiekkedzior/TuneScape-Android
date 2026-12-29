# Stage 1B.2A.5 — Privacy remediation and final dependency acceptance

## Executive summary

**Status: PASS.** The production integration started from clean commit `1e438eb96d15654d70449f7e4e3f74aa7a207a4f` on `feature/architecture-foundation`. It applies the D-visibility configuration evaluated in Stage 1B.2A.4. The production debug APK has the same SHA-256 as D-visibility. The dependency, build and prospective privacy gates passed. The integration supplies the dependencies for future Radio Browser transport. This stage implements configuration and privacy remediation. [Diagnostic reference](STAGE-1B.2A.4.md) · [Final package hashes](../audits/stage-1b2a5/packages.txt)

## Production dependencies and resolved variants

| Version catalog declaration | Production selection |
|---|---|
| `com.squareup.okhttp3:okhttp:5.5.1` | OkHttp Android AAR 5.5.1 and Okio JVM 3.18.1 |
| `org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0` | JSON JVM and Core JVM 1.13.0, with BOM 1.13.0 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0` | Android and Core JVM 1.9.0, the existing resolved versions |
| `androidx.startup:startup-runtime:1.2.0` | The existing candidate runtime selection, now also visible to the app compiler and Lint |

The four runtime classpaths match the Stage 1B.2A.3 candidate's components and the Stage 1B.2A.4 D-visibility graph. The four compile graph exports exactly match D-visibility when re-resolved with the same toolchain. Compared with the production baseline, the app runtime adds OkHttp, Okio and JSON. Transitively, Startup selects 1.2.0, AndroidX Annotation JVM selects 1.10.0 and Serialization Core JVM selects 1.13.0. Compile scope retains AndroidX Annotation JVM 1.9.1, the baseline compile selection. Kotlin stdlib remains 2.4.21 and EmojiCompat remains 1.4.0 at runtime. The Android instrumentation APK uses a separate dependency graph and runs with the production debug app. Build-tool graphs match the baseline. The catalog declares no forced transitive versions, Serialization compiler plugin or MockWebServer. [Graph comparison](../audits/stage-1b2a5/graph-comparison.txt) · [Compile and runtime variants](../audits/stage-1b2a5/selected-variants.tsv) · [Release inventory](../dependencies-release.txt)

## Manifest and startup behavior

The production manifest merges the nonexported `androidx.startup.InitializationProvider` at `${applicationId}.androidx-startup` and uses `tools:node="remove"` on the `androidx.emoji2.text.EmojiCompatInitializer` metadata entry. Merged debug and release XML are byte-identical to D-visibility. The provider retains the OkHttp PlatformInitializer, ProcessLifecycle and ProfileInstaller initializers. OkHttp contributes the sole added permission, `android.permission.INTERNET`. The app activity and exported components match the baseline, and Android's default network security policy applies. [Merged manifest checks](../audits/stage-1b2a5/manifests.txt) · [AndroidX App Startup](https://developer.android.com/topic/libraries/app-startup#disable-individual)

Compose UI Text uses the platform renderer when EmojiCompat has not been configured. The existing EmojiCompat dependency and its license remain in the project. Removing the automatic registration prevents startup initialization and avoids the delegated font-provider query identified in Stage 1B.2A.4. [Exact Compose and EmojiCompat source anchors](../audits/stage-1b2a4/source-evidence.txt)

## Production APK startup privacy validation

The test uses the final build's debug APK, not a copied diagnostic package. Each app trial begins in a separate read-only boot and uses the same 30-second observation window. The idle control follows the same procedure with the app unopened. The disabled controls verify both package state and process presence. Wi-Fi capture covers the active route. The trace requires positive app-PID markers before interpreting the absence of font queries. [Method](../audits/stage-1b2a5/method.md) · [Per-run accounting, package state and APK digest](../audits/stage-1b2a5/startup-runs.tsv)

A3 used the independently initialized AVD data. Its Wi-Fi capture shows a `fonts.gstatic.com` TLS connection owned by Google Play Services while app accounting remained at zero. The initial trace retained no app markers, so absence of app calls in that trial is unverified. A4 repeated the fresh-data measurement with a larger trace buffer. The app trace retained the active Startup and OkHttp initializer markers, and recorded neither an app font-provider query nor Binder calls to Play Services. I1 provides an independent idle control: the background Wi-Fi flow correlated to `fonts.gstatic.com` through DNS matches the 302,981 RX / 9,401 TX bytes in the Play Services tag history. The idle capture also saw a TCP connection to that host with a verified Play Services socket UID. [Destination evidence](../audits/stage-1b2a5/destinations.tsv) · [App-trace attribution](../audits/stage-1b2a5/startup-attribution.txt)

| Trial | Google Play Services | App RX / TX | App font query and app-to-Play Services Binder | Greeting |
|---|---|---:|---|---|
| A1 | Enabled | 0 / 0 B | None observed | Verified |
| A2 | Enabled | 0 / 0 B | None observed | Verified |
| A3 | Enabled, fresh data | 0 / 0 B | NOT VERIFIED, no app marker retained | Verified |
| A4 | Enabled, fresh data | 0 / 0 B | None observed | Verified |
| F7 | Disabled | 0 / 0 B | None observed | Verified |
| F8 | Disabled | 0 / 0 B | None observed | Verified |
| F9 | Disabled | 0 / 0 B | None observed | Verified |
| F10 | Disabled | 0 / 0 B | None observed | Verified |
| I1 | Enabled, idle | N/A | App unopened | N/A |

All eight app launches displayed the Compose greeting without initialization exceptions in the app crash log. F7–F10 verified disabled package state and absence of a Play Services process at both endpoints. A temporary instrumentation APK checked that the platform default typeface exposes U+1F600 and that Canvas renders it in color with Play Services disabled. The single supplemental test passed after F10's privacy window. The A4 shell probe was killed after its privacy window and was superseded by this test. [Build and glyph results](../audits/stage-1b2a5/build-validation.txt)

## Artifact integrity, licenses and security

The final selected runtime archives and metadata match the 35 SHA-256 entries verified in Stage 1B.2A.3 against Maven Central or Google Maven. Matching source archives also match the published-source hashes from that audit. Compile and runtime selections were checked individually against the audited variants and the baseline. The changed archives are Apache-2.0. The debug APK, release APK and AAB retain the exact Public Suffix List database identified by the MPL-2.0 audit. The notice, license text, attributions and corresponding source references are retained with the project. Distributions must carry the applicable notices and make the corresponding sources available. The project remains GPL-3.0-only. [Current integrity checks](../audits/stage-1b2a5/artifact-integrity.tsv) · [License and source evidence](../licenses/stage-1b2a3/README.md) · [MPL larger-work terms](https://www.mozilla.org/en-US/MPL/2.0/#distribution-of-a-larger-work)

The accepted dependency delta adds no proprietary, advertising, tracking or analytics SDK. The resolved graph requires no Google Play Services or paid service. The build toolchain and the existing JUnit and Android instrumentation dependencies are separate from the release runtime inventory. [Production licensing record](../../THIRD_PARTY_LICENSES.md)

The refreshed OSV query returned no indexed matches for the same 22 exact Maven coordinates and versions. Publisher advisories and the known disclosures were reviewed on 2026-12-05. OkHttp 5.5.1 includes the eMudhra intermediate certificate blocklist. CVE-2026-129482 concerns applications that configure certificate pins. TuneScape adds no client or pin configuration in this stage. Okio 3.18.1 is above the 3.4.0 fix for CVE-2023-3635 in the 3.x line. The selected Serialization release retains the tree nesting check, and future untrusted response decoding requires explicit bounds. No newly applicable blocker was identified for this configuration. [OSV query evidence](../audits/stage-1b2a5/advisories.txt) · [OkHttp 5.5.1 release note](https://github.com/lysine-dev/okhttp/blob/main/CHANGELOG.md#version-551) · [OkHttp advisory](https://nvd.nist.gov/vuln/detail/CVE-2026-129482) · [Okio advisory](https://github.com/advisories/GHSA-w33c-445m-f8w7) · [Serialization releases](https://github.com/Kotlin/kotlinx.serialization/releases)

## Build, tests and offline validation

The launcher and actual Gradle daemon used Eclipse Temurin 25.0.5.1+2. The Wrapper and Gradle used 9.9.3. The build resolved KGP, the Kotlin compiler and the Compose compiler at 2.4.21. The selected AGP 9.5.3 builder reported D8 and R8 9.5.29. The app retained Compose BOM 2026.02.01, Java and Kotlin JVM target 11, SDK 24/37/37 and application ID `io.github.grzesiekkedzior.tunescape`.

| Command | Online | Clean offline |
|---|---|---|
| `--version` | PASS | PASS |
| `clean` | PASS | PASS |
| `assembleDebug` | PASS | PASS |
| `testDebugUnitTest` | PASS, 8/8 | PASS, 8/8 |
| `lintDebug` | PASS, 0 errors and 17 warnings | PASS, 0 errors and 12 warnings |
| `assembleRelease` | PASS, R8 executed | PASS, R8 executed |
| `bundleRelease` | PASS | PASS |
| `connectedDebugAndroidTest` | PASS, 1/1 on API 37 | Covered by online validation |

Both Lint runs completed without MissingClass. The warning categories match the previous candidate. The direct Coroutines declaration triggers the same version suggestion observed in that candidate. The pre-existing AndroidX lifecycle registry incompatibility skips `UnsafeLifecycleWhenUsage` and `RepeatOnLifecycleWrongUsage`. The host-side Protobuf `Unsafe` warning also remains. All three online and offline artifacts are byte-identical on this host. The final release APK and D-visibility release APK have identical ZIP entry contents except the recorded Git revision. Independent reproducibility is unverified. [Task and test outputs](../audits/stage-1b2a5/build-validation.txt) · [Package comparison and checksums](../audits/stage-1b2a5/packages.txt)

## Package footprint

| Package | Stage 1B.2A.2 bytes | Stage 1B.2A.3 bytes | Final bytes | Delta vs baseline | Delta vs candidate |
|---|---:|---:|---:|---:|---:|
| Debug APK | 11,790,292 | 12,625,894 | 12,625,858 | +835,566 | −36 |
| Unsigned release APK | 856,117 | 1,424,167 | 1,424,119 | +568,002 | −48 |
| Release AAB | 1,931,631 | 2,507,646 | 2,507,613 | +575,982 | −33 |

The release keeps the OkHttp initializer and client, Okio and the suffix-list asset. Debug contains 155 JSON class definitions under original names. Release R8 output records JSON class removals and retained portions of Coroutines under renamed classes. The project's existing scoped optimization rules apply. When transport makes JSON and supporting code reachable, measure the release footprint again. [DEX and R8 evidence](../audits/stage-1b2a5/packages.txt)

## F-Droid, API 24 and residual risk

The changed dependencies are FLOSS, have corresponding sources and come from Maven Central or Google Maven. The application graph has no mandatory proprietary service. These properties support F-Droid distribution. An independent F-Droid build and reproducibility on its infrastructure are **NOT VERIFIED**. A recipe needs the pinned FLOSS JDK, Wrapper and Android SDK. The prior compatibility audit records the vendor support gap for the approved toolchain combination. [Toolchain compatibility audit](STAGE-1B.2A.1.md) · [F-Droid inclusion policy](https://f-droid.org/docs/Inclusion_Policy/) · [F-Droid reproducible builds](https://f-droid.org/docs/Reproducible_Builds/)

Only the existing API 37 image was available. API 24 startup, ordinary text and system emoji appearance on older Android are **NOT VERIFIED**. The emulator's production image does not expose Perfetto's per-packet UID source. Historical ownership of the UDP socket and the exact endpoints of the Stage 1B.2A.3 transfers remain unresolved. The new validation exercises the corrected startup path and its effect on app UID accounting. [Historical correlation and limits](STAGE-1B.2A.4.md)

## Acceptance criteria

| Criterion | Status | Evidence |
|---|---|---|
| Exact approved dependency versions integrated | PASS | Four pinned aliases and four app declarations. |
| Actual runtime and compile variants verified | PASS | Eight scoped classpaths inspected for selected components and binaries. |
| Dependency graph matches audited configuration | PASS | D-visibility graph equality and Stage 1B.2A.3 runtime component equality. |
| Artifact integrity verified | PASS | The previously verified 35 archive and metadata hashes match. Relevant baseline binary hashes also match. |
| FLOSS licensing verified | PASS | Apache-2.0 artifacts and MPL-2.0 database identified and traced to their sources. |
| GPL-3.0-only compatibility established | PASS | Apache-2.0 compatibility and MPL-2.0 larger-work terms apply. |
| Required notices preserved | PASS | Existing legal texts, notices, attribution and matching source references retained. |
| No proprietary runtime SDKs | PASS | Resolved release graph and audited delta. |
| No advertising, analytics or tracking SDKs | PASS | Resolved release graph and audited delta. |
| No mandatory Google Play Services | PASS | Graph inspection and verified disabled controls with the greeting visible. |
| EmojiCompat automatic initializer removed | PASS | Both merged manifests. |
| OkHttp initializer preserved | PASS | Both merged manifests and release DEX. |
| Other Startup initializers preserved | PASS | ProcessLifecycle and ProfileInstaller retained. |
| Final merged manifests accepted | PASS | Exact D-visibility manifests, one expected permission addition and unchanged component visibility. |
| No automatic app font-provider request observed | PASS | A1, A2, A4 and the disabled controls retained app trace markers without a font query or app-to-Play Services Binder calls. |
| No unexplained material application-attributed startup traffic | PASS | Zero app UID byte deltas in all final app observation windows. Idle and Play Services traffic is documented separately. |
| Debug build passed | PASS | Clean online and offline. |
| Release build passed | PASS | Clean online and offline, with R8 9.5.29. |
| AAB generation passed | PASS | Online and offline SHA-256 hashes match. |
| All existing unit tests passed | PASS | 8/8 on both builds. |
| Existing instrumentation test passed | PASS | 1/1 on API 37. |
| Zero Lint errors | PASS | 0 errors online and offline, including no MissingClass. |
| Cold launch passed | PASS | API 37 cold-start and greeting checks with Play Services enabled and disabled. |
| Offline build passed | PASS | Clean offline validation completed and packages match. |
| Validated toolchain preserved | PASS | Daemon, compiler, plugins, D8/R8 and tool graph verified. |
| Existing functionality preserved | PASS | API 37 greeting and the original unit and instrumentation tests. |
| API 24 runtime and rendering | NOT VERIFIED | Available image is API 37. |
| Independent F-Droid build | NOT VERIFIED | Same-host Windows build only. |

## Final recommendation

Retain the production integration for owner review and close Stage 1B.2A based on the verified dependency, build and prospective privacy gates. Stage 1B.2B can implement Radio Browser transport using HTTPS and Android's default CA and hostname verification, bounded decoded response sizes and explicit JSON nesting limits. The subsequent transport stage should verify runtime network behavior under the new request paths. Track API 24 runtime and the independent F-Droid build as separate open gates.
