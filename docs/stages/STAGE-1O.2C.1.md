# Stage 1O.2C.1 — Gradle security update

Branch `feature/architecture-foundation`, HEAD `9fb8ae3639af0e56801aec7ffde080bbe874b6e1`. The two untracked [Stage 1O.2B](STAGE-1O.2B.md) documentation paths (stage file and audit directory) supplied the baseline. Tracked files were clean. Historical inventories remain snapshots.

## SC-03

Both Gradle advisories cover 9.0.0 through 9.9.3 inclusive on the 9.x line and identify 9.9.4 as patched. The [accessor generation issue](https://github.com/gradle/gradle/security/advisories/GHSA-586q-8676-p43g) affects precompiled Kotlin DSL plugins with external classpath inputs. The [repository filter issue](https://github.com/gradle/gradle/security/advisories/GHSA-882j-w269-vr32) affects includeModule pattern matching. The [baseline review](../audits/stage-1o.2b/security.md#gradle-and-host) found neither trigger. The upgrade removes the affected version from the project Wrapper. SC-03 is remediated for this build path.

| Tool | Before | After |
|---|---|---|
| Gradle binary and Wrapper target | 9.9.3 | 9.9.4 |
| Android Gradle Plugin | 9.5.3 | 9.5.3 |
| Kotlin plugin and Compose compiler | 2.4.21 | 2.4.21 |
| Adoptium Temurin | 25.0.5.1+2-LTS | 25.0.5.1+2-LTS |

Gradle's [compatibility table](https://docs.gradle.org/9.9.4/userguide/compatibility.html) supports running on Java 25. The checked-in Windows launcher reported Gradle 9.9.4, embedded Kotlin 2.4.21 and the required Temurin build. The project passed its daemon check and configured AGP, compiled Kotlin and packaged both variants. Compatibility was tested with this exact toolchain.

## Integrity

| File | Official and observed SHA-256 |
|---|---|
| [Binary ZIP](https://services.gradle.org/distributions/gradle-9.9.4-bin.zip.sha256) | `b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b` |
| [Wrapper JAR](https://services.gradle.org/distributions/gradle-9.9.4-wrapper.jar.sha256) | `621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8` |

Fetched both sidecars separately and checked them against the [Gradle checksum index](https://gradle.org/release-checksums/). Both channels are Gradle-operated. Downloaded the [binary ZIP](https://services.gradle.org/distributions/gradle-9.9.4-bin.zip) over HTTPS and checked it with Get-FileHash before extraction. Verified the JAR before and after generation. The verified distribution ran `gradle.bat wrapper --gradle-version 9.9.4 --distribution-type bin --gradle-distribution-sha256-sum b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b`. The Wrapper then downloaded the pinned ZIP into its own cache.

Only distributionUrl and distributionSha256Sum changed in [Wrapper properties](../../gradle/wrapper/gradle-wrapper.properties). HTTPS, validateDistributionUrl=true, timeouts, retries and storage settings were preserved. The JAR and both launchers matched their original hashes. Windows executed gradlew.bat. The POSIX launcher was checked by digest.

## Distribution inventory

All 350 installed [JARs](../audits/stage-1o.2c.1/gradle-jars.tsv) matched the separate verified extraction. Compared with [9.9.3 and shared rows](../audits/stage-1b2a2/gradle-jars.txt), 118 archives matched exactly and 223 Gradle-versioned archives changed. Five more changed archive hashes but had identical entry names and uncompressed entry hashes (fastutil, jnr-constants, jspecify, Kotlin compiler and bcprov). Four blank baseline hashes mark new filenames in the upstream binary:

| Bundled tool | Previous | Current | Upstream terms |
|---|---|---|---|
| Commons Codec | 1.18.0 | 1.23.0 | [Apache-2.0](https://repo.maven.apache.org/maven2/commons-codec/commons-codec/1.23.0/commons-codec-1.23.0.pom) |
| dd-plist | 1.27 | 1.31 | [MIT](https://repo.maven.apache.org/maven2/com/googlecode/plist/dd-plist/1.31/dd-plist-1.31.pom) |
| Apache SSHD OSGi and SFTP | 2.15.0 | 2.20.1 | [OSGi](https://repo.maven.apache.org/maven2/org/apache/sshd/sshd-osgi/2.20.1/sshd-osgi-2.20.1.pom) and [SFTP](https://repo.maven.apache.org/maven2/org/apache/sshd/sshd-sftp/2.20.1/sshd-sftp-2.20.1.pom), Apache-2.0 |

These are Gradle build tools. Distribution LICENSE and NOTICE matched the archived copies byte for byte. Preserve bundled notices on redistribution.

## Dependency comparison

Ran the [1O.2B procedure](../audits/stage-1o.2b/validation.md) offline with the Stage 1J init script and configuration cache disabled. All 13 graph reports and eight artifact lists matched the [baseline hashes](../audits/stage-1o.2b/inputs.tsv). The [comparison](../audits/stage-1o.2c.1/inputs.tsv) includes all 33 inputs. Only the Wrapper properties differ. The androidLintTool report had zero failed entries. Following version arrows and deduplicating gave the same 68 coordinates as the androidLintTool rows of [inventory.tsv](../audits/stage-1o.2b/inventory.tsv). No unexpected resolution differences.

## Validation

Windows 11 x64, offline after bootstrap, task output cache disabled. The combined run of assembleDebug, testDebugUnitTest, lintDebug and assembleRelease succeeded in 4m 55s. All 105 actionable tasks executed. JVM XML recorded 334 passes, zero failures, errors or skips. Debug Lint reported 18 warnings and zero errors, matching the prior warning count.

The first offline connectedDebugAndroidTest run on Medium Phone API 37 stalled in ThemeAndroidTest.adaptivePlayerKeepsCatalogOriginAndSingleAudioConnectionThroughRecreation. The device stack showed Instrumentation.waitForIdleSync called from ActivityScenario.onActivity at ThemeAndroidTest.kt:838. After over nine minutes in this case, the test process was manually stopped. Gradle failed after 23m 17s. The two failure entries represent the interrupted method (591.200 s) and the runner termination. The earlier SC-10 case, io.github.grzesiekkedzior.tunescape.playback.CatalogPlaybackAndroidTest.lastSignalSwitchesKeepProgressiveAndHlsAudioOnOneOwner, passed in 13.692 s. A full rerun used the same emulator and no test filters.

The complete rerun succeeded in 18m 57s. XML comparison against the [previous ledger](../audits/stage-1o.2b/android.tsv) matched all 237 class and method pairs and the same 21 skips. There were 216 passes and zero failures or errors. The interrupted method passed in 71.819 s and the SC-10 case passed in 14.683 s. The intermittent wait remains unexplained. This run does not close SC-10.

**Verdict: PASS for Stage 1O.2C.1** based on the verified patch, matching project dependencies and completed validation matrix on retry. Owner acceptance pending.
