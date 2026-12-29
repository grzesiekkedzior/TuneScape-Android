# Stage 1B.2A.2 — Secure toolchain migration

**Status: PASS for the approved Windows build and API 37 runtime checks.** The clean starting point was `21d913eba07c0e68df19e7bcd4551151a64441fa` on `feature/architecture-foundation`. A separate local clone of that commit passed validation before its seven build files were transferred to the original checkout. Their SHA-256 digests matched after transfer. API 24 runtime and an independent F-Droid build are **NOT VERIFIED**.

## Toolchain and migration gates

| Component | Baseline | Validated candidate |
|---|---|---|
| Windows launcher | Temurin 17.0.20.1+1 in the original shell | Eclipse Temurin 25.0.5.1+2 |
| Gradle daemon | Temurin 25.0.3+9-LTS in the preceding audit | Eclipse Adoptium, runtime `25.0.5.1+2-LTS` |
| Gradle distribution / Wrapper JAR | 9.6.0 distribution / JAR matching the official 9.1.0 digest | Both 9.9.3 |
| Android Gradle Plugin / bundled D8 and R8 | 9.5.3 / 9.5.29 | 9.5.3 / 9.5.29 |
| Effective KGP / application Kotlin compiler | 2.2.10 / 2.2.10 | 2.4.21 / 2.4.21 |
| Compose Gradle plugin / compiler plugin | 2.2.10 / 2.2.10 | 2.4.21 / 2.4.21 |
| App Kotlin stdlib / Compose BOM | 2.2.10 / 2026.02.01 | 2.4.21 / 2026.02.01 |
| Java source and bytecode targets / Kotlin JVM target | 11 / 11 | 11 / 11 |
| Android min / compile / target SDK | 24 / 37 / 37 | 24 / 37 / 37 |
| Application ID | `io.github.grzesiekkedzior.tunescape` | `io.github.grzesiekkedzior.tunescape` |

1. **JDK.** The Windows x64 ZIP from the official Adoptium release matched both the published SHA-256 sidecar and the release API digest before extraction. It was installed in a separate user-local directory. The old installations remain available. On the new JDK, the verified Gradle 9.6.0 distribution resolved the baseline graphs and generated both merged manifests. A probe inside the running daemon independently reported the expected vendor and patch level. The baseline application configuration still selected Kotlin 2.2.10. [Download provenance and checksums](../audits/stage-1b2a2/integrity.txt)
2. **Gradle.** Both distribution ZIPs matched Gradle's published SHA-256. The first Wrapper task ran from the verified 9.6.0 distribution. It generated the official 9.6.0 bootstrap JAR and pointed it at the checksum-pinned 9.9.3 distribution. The second pass ran under 9.9.3 and regenerated both scripts and the official 9.9.3 JAR. The batch launcher successfully bootstrapped and ran the build. The POSIX script was reviewed on Windows. The intermediate combination with Kotlin 2.2.10 built the Wrapper successfully. Full warnings identified deprecated `Configuration.setVisible(boolean)` during app configuration, scheduled for removal in Gradle 11. [Wrapper procedure](https://docs.gradle.org/9.9.3/userguide/gradle_wrapper.html) · [Gradle checksums](https://gradle.org/release-checksums/)
3. **Kotlin and Compose.** Updating the existing top-level Compose plugin's catalog version aligned the root buildscript KGP. Its selected binary was `kotlin-gradle-plugin-2.4.21-gradle96.jar`. The app's `kotlinCompilerClasspath` dependency insight selected `kotlin-compiler-embeddable:2.4.21` through `kotlin-build-tools-impl:2.4.21`. Both app compilation tasks received `kotlin-compose-compiler-plugin-embeddable-2.4.21.jar`. AGP built-in Kotlin stayed enabled. There was no dependency forcing or additional Kotlin Android plugin. [Resolved graphs](../audits/stage-1b2a2/dependency-graphs.txt) · [Task and bytecode evidence](../audits/stage-1b2a2/validation.txt)

For local builds, select the verified Temurin installation as this project's **Gradle JDK** in Android Studio, or set `JAVA_HOME` in the shell that invokes the Wrapper. Gradle's daemon criteria select Adoptium and Java 25. The settings file checks the daemon's exact vendor and runtime build before plugin resolution. The previous provisioning URLs were removed because they could select an older patch. A fresh daemon also passed an offline settings check without the audit's user-home properties. No machine-specific path is required in the repository. [Gradle daemon selection](https://docs.gradle.org/9.9.3/userguide/gradle_daemon.html)

## Dependency and license review

The comparison used a fresh Gradle user home and the project's existing Google Maven, Maven Central and Gradle Plugin Portal configuration. No previous task outputs or incremental compiler state were imported. Task-output caching was disabled. The settings probe observed no remote cache backend. The settings plugin graph in both runs was the Foojay convention marker 1.0.0 → `org.gradle.toolchains:foojay-resolver:1.0.0`.

| Resolved graph | Baseline → candidate findings |
|---|---|
| Debug, release, debug unit test and Android test runtimes | The only selected component change in each graph was `kotlin-stdlib:2.2.10` → `2.4.21`. Coroutines Android/Core JVM 1.9.0, Serialization Core JVM 1.7.3 and the existing AndroidX components retained their selections. |
| Compiler and Compose plugin | The compiler graph grew from 8 to 15 nodes including its root. The new build-tools API, compatibility layer, CRI implementation, implementation, compiler runner, daemon client and tooling core appear in the per-classpath delta. Debug and release both selected Compose compiler 2.4.21. |
| Root buildscript | KGP and Compose moved to 2.4.21. The buildscript's stdlib and reflect moved from 2.3.21 to 2.4.21. `abi-tools-api` and `kotlin-gradle-plugin-model` dropped from this classpath. The app buildscript has no separate plugin dependency declarations. |
| Gradle distribution | The verified ZIPs contained 341 and 350 JARs respectively. Of the named external component aliases, 5 were added, 2 removed and 59 changed version. The inventory includes Gradle's own JARs, embedded Kotlin, plugin libraries and metadata-only aliases. These changes apply to the build host. |

The combined graph records baseline and candidate membership for every selected component, dependency edge and constraint. The separate delta lists every module selection that changed by classpath. The Gradle inventories include archive paths, checksums, visible embedded Maven coordinates and license entries. [Graph and scope key](../audits/stage-1b2a2/dependency-graphs.txt) · [Selection changes](../audits/stage-1b2a2/dependency-changes.txt) · [Gradle component versions](../audits/stage-1b2a2/gradle-components.txt) · [Gradle JAR inventory](../audits/stage-1b2a2/gradle-jars.txt)

The 61 cached JAR, POM and module files for 28 changed candidate Kotlin coordinates matched independent Maven Central downloads by SHA-256. Source artifacts were available for the binary modules. The marker and BOM are metadata. The stdlib POM declares Apache-2.0. The source also credits GWT and Guava, BSD-licensed ThreeTen code and Boost-licensed JVM math. The project keeps the applicable texts and attributions. The JDK is build-host software under GPLv2 with the Classpath Exception where designated and additional module terms. The application remains GPL-3.0-only. [Kotlin artifact evidence](../audits/stage-1b2a2/kotlin-artifacts.txt) · [Third-party licenses](../../THIRD_PARTY_LICENSES.md)

KGP embeds third-party code beyond the resolved Maven graph. Its 2.4.21 archive includes Playwright and its driver 1.61.0, error-prone annotations 2.48.0, Gson 2.14.0 and Commons Lang 3.18.0. The two driver JavaScript license files identify 83 distinct package/version entries with upstream sources. KGP retains the Commons Compress and Playwright notices. The build-tools implementation also identifies Apache-2.0 Java Diff Utils 4.12. The Kotlin compiler includes relocated code documented in the tagged source, including BSD-licensed ASM derivatives. Preserve the original license and notice files if redistributing the tools. Gradle's distribution LICENSE covers several licenses, including Apache-2.0, BSD, LGPL-2.1, MIT and the Bouncy Castle license. Archive metadata identifies many bundled components. It cannot establish the provenance of every relocated class in isolation. [KGP embedded inventory](../audits/stage-1b2a2/kotlin-bundles.txt) · [Kotlin source attributions](https://github.com/JetBrains/kotlin/blob/v2.4.21/license/README.md) · [Gradle component licenses and sources](../audits/stage-1b2a2/gradle-license-sources.txt)

## Validation and compatibility

The following tasks ran separately through the verified Windows Wrapper after `--version`. Each build used `--no-build-cache`. The source, SDK configuration, app dependencies declared in the build script, permission set and release optimization rules were identical to the baseline. [Execution results and artifact digests](../audits/stage-1b2a2/validation.txt)

| Check | Result | Observation |
|---|---|---|
| `clean`, `assembleDebug` | PASS | Both exited 0. The debug APK was 11,790,292 bytes. |
| `testDebugUnitTest` | PASS | 8 passed, 0 failures, errors or skips. Five station tests, two country tests and one existing example test. |
| `lintDebug` online | PASS | 0 errors, 16 warnings. A later online rerun executed all 27 tasks and confirmed the count. |
| `assembleRelease`, `bundleRelease` | PASS | Both exited 0. Unsigned release APK 856,117 bytes, release AAB 1,931,631 bytes. The release ran `minifyReleaseWithR8`. The mapping identifies R8 9.5.29 and min API 24. D8 and R8 both reported 9.5.29 from the selected AGP builder JAR. |
| JVM targets | PASS | Both Java compilation tasks reported target 11 and `NO-SOURCE`. Kotlin reported `JVM_11`. All 10 debug and all 10 release app class files had major version 55, as did the three unit-test classes. |
| Merged manifests | PASS | Debug and release each matched the corresponding baseline XML byte for byte by SHA-256. The existing permission, exported components, providers and initializer entries were preserved. [Baseline manifest inventory](../audits/stage-1b2a/merged-manifests.txt) |
| `connectedDebugAndroidTest` and cold launch | PASS | On the existing API 37 emulator, `ExampleInstrumentedTest.useAppContext` passed (1 run, 0 failures, errors or skips). A separate force-stop and launch returned `Status: ok` and `LaunchState: COLD`. The app's accessibility hierarchy contained `Hello Android!`. |
| Offline build and configuration cache | PASS | Following a separate offline clean, debug, unit tests, Lint, release APK and AAB succeeded together. The local content-addressed dependency cache was checked against all 911 file keys. The three output hashes matched the online build on this host. Repeating the identical offline invocation reused the configuration cache. |
| API 24 runtime | NOT VERIFIED | There was no API 24 device or installed system image. Only the existing API 37 emulator was used. |
| F-Droid build and independent reproducibility | NOT VERIFIED | A separate F-Droid worker, release signature comparison and independent rebuild were outside the executed checks. |

The baseline and online candidate Lint reports each contained six `GradleDependency`, one `NewerVersionAvailable`, one `ObsoleteLintCustomCheck`, one `RedundantLabel` and seven `UnusedResources` warnings. Offline Lint returned 0 errors and 12 warnings. The four missing warnings were dependency update findings. The obsolete AndroidX lifecycle registry still skips `UnsafeLifecycleWhenUsage` and `RepeatOnLifecycleWrongUsage`. No Lint suppressions were introduced.

The final build's full warning output showed no recurrence of the intermediate Gradle deprecation. Debug and release packaging retained `libandroidx.graphics.path.so` without stripping symbols. During instrumentation, host-side Protobuf 3.25.5 used the deprecated `sun.misc.Unsafe::arrayBaseOffset` method. All affected tasks completed. JetBrains lists Gradle 9.7.0 and AGP 9.3.1 as the fully tested upper limits for KGP 2.4.21. The completed checks cover this project's current paths on one Windows host. Future AGP, Gradle and Kotlin updates require another compatibility run. [JetBrains compatibility matrix](https://kotlinlang.org/docs/gradle-configure-project.html)

## Rollback and next stage

To undo the uncommitted migration, inspect the current diff first and preserve any later user edits. Restore only this stage's changes to `gradle/gradle-daemon-jvm.properties`, `gradle/libs.versions.toml`, both files in `gradle/wrapper/`, `gradlew`, `gradlew.bat` and `settings.gradle.kts` using baseline `21d913e` as the reference. Keep the audit evidence and record any reversal in this report and the third-party inventory. End the per-shell JDK selection or change this project's IDE selection as needed. The previous JDK is still installed. Use reviewed, isolated inputs for any baseline investigation.

For **Stage 1B.2A.3**, accept the validated toolchain and audit the proposed networking dependency set in a separate change. Repeat the runtime graph, merged-manifest, license, optimization and device checks after resolving those dependencies. A future F-Droid recipe needs the exact free JDK for its host architecture, the pinned Gradle distribution and the required Android SDK. Verify a clean build there and compare its output independently. API 24 execution also remains open. [Previous compatibility audit](STAGE-1B.2A.1.md) · [F-Droid reproducible builds](https://f-droid.org/en/docs/Reproducible_Builds/)
