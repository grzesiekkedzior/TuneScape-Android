# Stage 1D.2B — Build security and Lifecycle remediation

## Decision and baseline

Accept the two external Guava remediations and the Lifecycle dependency update after local regression. The embedded Kotlin compiler remediation remains **BLOCKED** pending an official fixed compiler. Whether the affected deserialization paths are reachable during the TuneScape build is **NOT VERIFIED**.

The baseline was clean at `25df8e7fd81f1818dfc56dbda8e5f290845aee00` on `feature/architecture-foundation`. Validation used Gradle Wrapper 9.9.3, Eclipse Temurin 25.0.5.1+2, AGP 9.5.3, Lint 32.5.3, D8/R8 9.5.29, Kotlin and Compose compiler 2.4.21, Compose BOM 2026.02.01, JVM target 11 and SDK levels 24/37/37 (minimum/compile/target). The application ID is `io.github.grzesiekkedzior.tunescape`. [Baseline investigation](STAGE-1D.2A.md)

## Isolated experiments

All six candidates ran dependency export, classloader observation and application Lint before transfer. Counts depend on available version-check metadata. The inventory records issue IDs and messages per run. [Build records](../audits/stage-1d2b/build.tsv) · [Lint inventory](../audits/stage-1d2b/lint-inventory.tsv)

| Candidate | Root Guava JRE | Lint worker Guava JRE | Selected Lifecycle | Lint errors / warnings |
| --- | --- | --- | --- | --- |
| A · baseline | 33.4.0 | 33.4.0 | 2.9.4 | 0 / 16 |
| B · root only | 33.7.2 | 33.4.0 | 2.9.4 | 0 / 16 |
| C · Lint only | 33.4.0 | 33.7.2 | 2.9.4 | 0 / 16 |
| D · both tool classpaths | 33.7.2 | 33.7.2 | 2.9.4 | 0 / 16 |
| E · Lifecycle only | 33.4.0 | 33.4.0 | 2.10.0 | 0 / 14 |
| F · combined | 33.7.2 | 33.7.2 | 2.10.0 | 0 / 21 |

The A–D application graph artifacts were unaffected by the tooling changes. E and F select the same Lifecycle and SavedState versions. F passed the clean build, JVM tests and 57 API 37 tests, including the isolated lifecycle probe. Only the four Gradle configuration changes moved to the working checkout. [Export hashes](../audits/stage-1d2b/graph-comparison.tsv) · [Application deltas](../audits/stage-1d2b/application-graph-deltas.tsv) · [Tooling deltas](../audits/stage-1d2b/tooling-graph-deltas.tsv)

## External Guava and annotation dependencies

Guava's upstream advisory identifies CVE-2026-102554 / GHSA-xxph-c9ww-hj94 as uncontrolled allocation during native Java deserialization and identifies the fixed release. The exact Maven Central JRE artifact matches SHA-256 `b530942257fb935f8b2cfaa5f8eb5bd59c555fd8e8d01b8ce98912e077ea606c`. OSV reports the advisory for `33.4.0-jre` and returns no matches for the fixed JRE or Android artifacts. These results cover the queried coordinates and change with the advisory database. [Guava advisory](https://github.com/google/guava/security/advisories/GHSA-xxph-c9ww-hj94) · [Release 33.7.2](https://github.com/google/guava/releases/tag/v33.7.2) · [OSV results](../audits/stage-1d2b/osv.tsv)

| Boundary | Effective Guava | Evidence |
| --- | --- | --- |
| Gradle distribution / core | `33.7.2-jre` | `ImmutableList` loaded from the Gradle distribution library |
| Settings / Foojay | No independently selected Guava | Settings graph has no Guava and `ImmutableList` is not visible from the Foojay plugin loader |
| Root and app build scripts, AGP, KGP and Compose plugin loaders | `33.7.2-jre` | `ImmutableList` loaded by Gradle's instrumenting classloader from the fixed Maven JAR |
| Android Lint CLI worker | `33.7.2-jre` | Worker `URLClassLoader` loaded `LintCliClient` and `ImmutableList` with the same within-process identity |
| Kotlin Compiler Embeddable | Guava-derived shaded code | Separate binary inspected below |
| Application | `33.7.2-android` | Exact APK runtime artifact selection and DEX inspection |

The passive observer recorded class names and code-source JARs without changing class bytes. The external worker has its own Guava selection. Both resolved tool classpaths select the fixed JRE version and the old JRE version is absent from both selections. The build, release shrinker, Lint and detector fixtures completed with the reviewed annotation graph. [Classloader evidence](../audits/stage-1d2b/effective-loaders.tsv) · [Resolved requests](../audits/stage-1d2b/tooling-requests.tsv)

| Tool dependency | Previous → selected | Ownership and compatibility |
| --- | --- | --- |
| FailureAccess | `1.0.2` → `1.0.3` | Guava dependency, Guava Authors, Apache-2.0 |
| Error Prone Annotations | `2.36.0` → `2.50.0` | Guava dependency, Error Prone Authors, Apache-2.0 |
| J2ObjC Annotations | `3.0.0` → `3.1` | Guava dependency, Google, Apache-2.0 |
| JSpecify | absent → `1.0.1` | New Guava dependency, JSpecify Authors, Apache-2.0 |
| Checker Qual | root stays `3.43.0`, removed from Lint | Patched Guava removes its request. TensorFlow Lite Metadata `0.2.0` is the remaining buildscript consumer and requests `2.5.8`. The root constraint preserves the previously observed annotation API. The Lint graph has no remaining requester. Checker Framework, MIT. |
| JSR-305 | root stays `3.0.2`, removed from Lint | Root still has requests from APKZLib `9.5.3` and Protobuf Java Util `3.25.5`. The Lint graph has no remaining requester. The fixture and application Lint runs completed without annotation linkage failures. |

Artifact provenance, publisher hashes and applicable licensing are recorded by coordinate. No global forcing or Gradle installation mutation was used. [Artifact verification](../audits/stage-1d2b/artifact-integrity.tsv) · [Tooling artifact verification from Stage 1D.2A](../audits/stage-1d2a/artifact-integrity.tsv) · [License record](../licenses/stage-1d2b/README.md)

### Retained configuration and AGP updates

`gradle.properties` defines `buildToolGuavaVersion=33.7.2-jre` and `buildToolCheckerQualVersion=3.43.0` so both the early `buildscript` and the app can read the tooling pins. The root `buildscript` adds `com.google.guava:guava:$guavaVersion` and `org.checkerframework:checker-qual:$checkerQualVersion` as `classpath` constraints. The app adds `com.google.guava:guava:${providers.gradleProperty("buildToolGuavaVersion").get()}` to `androidLintTool`. The app's existing Android Guava constraint uses `libs.guava`. The version catalog declares `lifecycleRuntimeKtx = "2.10.0"`. The previous direct declaration was `2.6.1` and resolved to `2.9.4` transitively.

`androidLintTool` is an AGP 9.5.3 implementation detail. The reviewed public Lint configuration does not provide an equivalent mechanism for worker dependencies. `constraints.add` fails if the configuration is absent. On an AGP update, run the following from the root of an isolated checkout. The JVM class-loading log goes into its ignored `.gradle` directory. Compare both resolved reports and the runtime code-source JAR, and associate `LintCliClient` and `ImmutableList` by process and loader identity. Replay both positive/negative fixture pairs before removing diagnostic files and running production Lint. [Android Lint setup](https://developer.android.com/studio/write/lint) · [Observed loaders](../audits/stage-1d2b/effective-loaders.tsv)

```powershell
.\gradlew.bat buildEnvironment
.\gradlew.bat :app:dependencyInsight --configuration androidLintTool --dependency com.google.guava:guava
$diagnosticDirectory = (Resolve-Path .gradle).Path.Replace('\', '/')
$previousJavaToolOptions = $env:JAVA_TOOL_OPTIONS
try {
    $env:JAVA_TOOL_OPTIONS = "$previousJavaToolOptions -Xlog:class+load=debug:file=`"$diagnosticDirectory/classload-%p.log`""
    .\gradlew.bat --no-daemon --no-build-cache :app:lintAnalyzeDebug --rerun :app:lintReportDebug --rerun :app:lintDebug
} finally {
    $env:JAVA_TOOL_OPTIONS = $previousJavaToolOptions
}
```

## Embedded Kotlin compiler copy

The tagged Kotlin `v2.4.21` catalog pins Guava `33.3.1-jre`. The compiler packaging includes Guava and IntelliJ Core, excludes duplicate entries, supports ProGuard processing and prepares the separate embeddable runtime JAR. The tagged Shadow configuration relocates `com.google` under `org.jetbrains.kotlin`. The binary contains the Guava collection classes under that namespace. The published source archive contains compiler module sources and has no Guava collection sources. The POM records external dependencies only. A coordinate-level Kotlin scan cannot determine whether the bundled methods are fixed. The inspected compiler JAR SHA-256 is `ef19419c765e7ac8404465fa026ca8fc4dbb8a822de0fc79aa53c8dce29f1d02`. [Kotlin tag dependency catalog](https://github.com/JetBrains/kotlin/blob/v2.4.21/gradle/libs.versions.toml) · [Compiler packaging](https://github.com/JetBrains/kotlin/blob/v2.4.21/prepare/compiler/build.gradle.kts) · [Embeddable packaging](https://github.com/JetBrains/kotlin/blob/v2.4.21/prepare/compiler-embeddable/build.gradle.kts) · [Tagged relocation configuration](https://github.com/JetBrains/kotlin/blob/v2.4.21/repo/gradle-build-conventions/gradle-plugins-common/src/main/kotlin/embeddable.kt) · [Inspected publications](../audits/stage-1d2b/embedded-publication.tsv)

`CompactHashMap` is absent. The relocated `CompactHashSet` and the `MapMakerInternalMap` serialization proxies retain the affected allocation behavior. Static disassembly matches the corresponding `33.3.1-jre` behavior and lacks the capacity bound present in `33.7.2-jre`. The affected implementation is confirmed. Per-class provenance for all relocated entries and native deserialization reachability during compilation are **NOT VERIFIED**. No Java serialized payload was executed. [Class inventory](../audits/stage-1d2b/embedded-guava.tsv) · [Static comparison](../audits/stage-1d2b/embedded-methods.tsv) · [JetBrains security advisories](https://github.com/JetBrains/kotlin/security/advisories)

**Separate remediation proposal.** Use an official JetBrains compiler release whose publisher binary has the capacity bound or omits both affected paths. Request upstream confirmation if a fixed publication is unavailable. Kotlin `v2.5.0` still declares `33.3.1-jre` and has no binary acceptance evidence here. Keep Kotlin compiler, KGP and the Compose compiler coordinated. Recheck supported AGP/Gradle/JDK ranges, publication and source hashes, embedded bytecode, dependency graphs, models, actual IDE sync and full production regression in an isolated checkout. A permanent compiler migration requires owner approval. [Kotlin v2.5.0 tag catalog](https://github.com/JetBrains/kotlin/blob/v2.5.0/gradle/libs.versions.toml)

## Lifecycle and SavedState

The official `androidx.lifecycle:lifecycle-runtime-ktx:2.10.0` selection yields 18 Lifecycle release-runtime coordinates. They are `common`, `common-java8`, `common-jvm`, `livedata`, `livedata-core`, `livedata-core-ktx`, `process`, `runtime`, `runtime-android`, `runtime-compose`, `runtime-compose-android`, `runtime-ktx`, `runtime-ktx-android`, `viewmodel`, `viewmodel-android`, `viewmodel-ktx`, `viewmodel-savedstate` and `viewmodel-savedstate-android`, all with prefix `lifecycle-`. The owner approved `savedstate`, `savedstate-android`, `savedstate-compose`, `savedstate-compose-android` and `savedstate-ktx` moving from 1.3.2 to 1.4.0. The official Lifecycle ViewModel SavedState dependency selects the newer SavedState family transitively. No explicit SavedState version declaration was needed. [Lifecycle release](https://developer.android.com/jetpack/androidx/releases/lifecycle#2.10.0) · [SavedState release](https://developer.android.com/jetpack/androidx/releases/savedstate#1.4.0) · [Graph delta](../audits/stage-1d2b/application-graph-deltas.tsv)

Google Maven metadata, source archives, binaries and archive notices were checked for the changed modules and platform variants. Modules expressed through publication metadata resolve their Android or JVM variants as shown in the graph. The AAR manifests declare min SDK 23 and the audited AAR metadata requires compile SDK 34 or 35. Runtime Java class files are version 52. This fits min SDK 24, compile SDK 37 and the app's JVM 11 target. API 37 regression exercises the resulting binaries with current AGP, Compose and Coroutines. OSV returned no matches for the changed AndroidX coordinates. The scoped audit identified no proprietary runtime component, native library or added automatic download. [Published artifact verification](../audits/stage-1d2b/artifact-integrity.tsv) · [Archive inspection](../audits/stage-1d2b/archive-inspection.tsv) · [License record](../licenses/stage-1d2b/README.md)

The full compile/runtime, JVM, instrumentation, buildscript, settings, Kotlin and Compose compiler and Lint exports were compared. Production Guava stays `33.7.2-android`, Media3 `1.11.1`, OkHttp `5.5.1`, Okio `3.18.1`, Gson `2.15.0`, Coroutines `1.9.0` and Startup `1.2.0`. Activity, Core, Annotation, Kotlin stdlib, Serialization Core, Compose and ProfileInstaller show no version change in the application graph outside the approved families. [Release inventory](../dependencies-release.txt) · [Export hashes](../audits/stage-1d2b/graph-comparison.tsv) · [Binary deltas](../audits/stage-1d2b/application-artifact-deltas.tsv) · [Classpaths and requests](../audits/stage-1d2b/tooling-requests.tsv)

### Lint registry and fixtures

Lint 32.5.3 loads `androidx.lifecycle.lint.LifecycleRuntimeIssueRegistry` and detector classes with IntelliJ's `UrlClassLoader`. The selected registry is from `lifecycle-runtime-android:2.10.0`. It declares issue registry API 16 and minimum API 14. Its embedded `lint.jar` has SHA-256 `c62e8a2ad3444a8af705977a0856fef0b26b857e501f505c21c870dfae8f9639`. The registry loader does not expose a Java code-source URL. Attribution combines the resolved AAR, its extracted Lint JAR, the class-load trace and the fixture results. The new `LifecycleWhenChecksKt` uses UAST and has no reference to the old missing `KtLightModifierList` class. Both PSI-backed cases executed in Lint 32.5.3. [Registry observation](../audits/stage-1d2b/effective-loaders.tsv) · [Stage 1D.2A PSI investigation](../audits/stage-1d2a/lint-psi.txt)

| Detector | Invalid usage | Valid usage |
| --- | --- | --- |
| `RepeatOnLifecycleWrongUsage` | Registration in `onStart` produces the expected error | Registration in `onCreate` produces no target finding |
| `UnsafeLifecycleWhenUsage` | UI access in the relevant `finally` produces the expected error | Non-UI cleanup in `finally` produces no target finding |

The isolated fixture run deliberately failed with these two errors. The working app has no fixture sources. Production Lint reported zero errors and no `ObsoleteLintCustomCheck` or new detector compatibility diagnostic. No suppression was introduced. The online run reported 21 warnings. These comprise 6 `GradleDependency`, 3 `NewerVersionAvailable`, 3 Gson `CheckResult`, 7 `UnusedResources`, 1 `RedundantLabel` and the owner-approved `InsecureBaseConfiguration`. The offline run reported 14 warnings with fewer version-availability results. The Lifecycle version notice refers to 2.10.0, and the original obsolete-registry message disappears. [Fixture results](../audits/stage-1d2b/lint-fixtures.tsv) · [Issue and message inventory](../audits/stage-1d2b/lint-inventory.tsv)

## Production and runtime regression

The merged debug and release manifests are byte-identical to Stage 1D.2A. Permission and Startup declarations preserve `INTERNET`, `ACCESS_NETWORK_STATE`, the existing OkHttp initializer and disabled automatic EmojiCompat startup. `WAKE_LOCK` remains absent. The changed AndroidX publications contribute the existing `InitializationProvider` and `ProcessLifecycleInitializer`. No additional component, permission or direct reference to the audited network, font-provider or Play Services APIs was found in the changed AndroidX runtime archives. The application ID and Network Security Configuration are preserved. [Manifest hashes](../audits/stage-1d2b/manifest.tsv) · [AndroidX archive startup review](../audits/stage-1d2b/androidx-startup-review.tsv) · [Baseline manifest inventory](../audits/stage-1d2a/manifest.tsv)

The isolated lifecycle test covered cold startup, Activity creation and recreation, foreground/background and process lifecycle transitions, cancellation of a foreground `repeatOnLifecycle` coroutine and player release with an active controlled HTTP request. The final unmodified suites cover strict JSON, catalog HTTPS/DNS/actual socket isolation, main safety, genuine HTTP and HTTPS playback, nonstandard ports, public destination policy, redirects and TLS, ICY metadata, playback controls, operation generations, retries and cleanup. Media3 still has one foreground ExoPlayer owner. [API 37 test cases](../audits/stage-1d2b/android-tests.tsv) · [Renderer events](../audits/stage-1d2b/renderer.txt)

### Online and offline builds

The final working checkout ran `clean`, `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleRelease`, `bundleRelease` and `connectedDebugAndroidTest` with `--no-build-cache`. All 170 JVM and 56 Android tests passed. A separate clean checkout with the same four Gradle files repeated APK, JVM test, Lint and AAB tasks with `--offline --no-build-cache`. The offline run passed all 170 JVM tests. Debug DEX pipeline tasks and release `minifyReleaseWithR8` executed, and the separate Lint repeat forced analysis and reporting. The offline graph export from the final configuration verified the selected Maven bytes. Same-host offline success confirms the cached build and deterministic tests. Independent reproduction remains unverified. [Build outcomes](../audits/stage-1d2b/build.tsv) · [Test counts](../audits/stage-1d2b/test-counts.tsv) · [Dexing evidence](../audits/stage-1d2b/dexing.txt) · [Package hashes](../audits/stage-1d2b/packages.tsv)

### Android Studio and packages

The standalone Gradle Tooling API returned the AGP `Versions`, `BasicAndroidProject`, and `AndroidProject` models for `:app`, with the expected namespace and `debug` and `release` variants. Actual Android Studio synchronization and Kotlin-specific IDE model import are **NOT VERIFIED**. [Model evidence](../audits/stage-1d2b/ide-model.txt)

| Package | Stage 1D.2A online bytes | Stage 1D.2B online bytes | Stage 1D.2B offline bytes |
| --- | ---: | ---: | ---: |
| Debug APK | 15,570,987 | 15,570,997 | 15,570,997 |
| Unsigned release APK | 2,951,914 | 2,951,926 | 2,951,926 |
| AAB | 4,830,274 | 4,830,186 | 4,830,117 |

DEX changes reflect the approved AndroidX update and R8 optimization. The debug package changed DEX and dependency metadata or notices. Release also changed the baseline profile and version-control metadata. The bundle resource table changed and the shared AAB entry order differs from the baseline. Packaged manifest entries match the baseline in all three outputs. The measured Stage 1D.2A AAB baseline was one byte smaller than the earlier stage's measurement. The debug DEX includes the expected Lifecycle, Android Guava, Media3 and catalog class families. Release uses R8, which can rename class descriptors. The package inspection found four existing native libraries with no native entry changes. It found no tooling JRE marker, shaded Kotlin compiler classes, diagnostic agents, test servers or fixture classes. Existing R8 rules and runtime licensing obligations apply. [Entry comparison](../audits/stage-1d2b/package-changes.tsv) · [Package isolation](../audits/stage-1d2b/package-isolation.tsv)

### Startup privacy

The final debug APK cold-started on the API 37 emulator and displayed `Hello Android!` without a startup exception. In the 30.079-second app window, attributed RX/TX deltas and tag deltas were 0/0 bytes. The active Wi-Fi capture had 6,179 IP packets and the 30.012-second idle control had 15,983. The app trace recorded 43 markers, including `PlatformInitializer`, `ProcessLifecycleInitializer`, `ProfileInstallerInitializer` and AndroidX `Startup`, with zero observed app FontProvider queries and zero observed app-to-Play Services Binder transactions. No Radio Browser DNS/SNI matches, playback activity or metadata requests were observed in the startup window. Playback instrumentation ran after the window. Device background traffic was observed in both runs. [Sanitized startup evidence](../audits/stage-1d2b/startup.tsv)

## Acceptance and next stage

See the individual [acceptance criteria](../audits/stage-1d2b/acceptance.md) and [license record](../licenses/stage-1d2b/README.md). Stage 1D.3 can use the accepted playback foundation for service design and implementation after owner review of the residual compiler risk. The compiler migration requires its own approval and regression. Final toolchain security acceptance depends on resolving the embedded Kotlin copy. Independent CI, API 24 runtime, physical-device playback, F-Droid, distribution-wide licensing and live popular-station access remain separate gates. The existing foreground playback implementation and HTTPS-only catalog already have deterministic regression coverage. [Stage 1C live catalog status](STAGE-1C.md) · [Foreground playback architecture](STAGE-1D.2.md)
