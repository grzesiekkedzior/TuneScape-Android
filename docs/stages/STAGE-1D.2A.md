# Stage 1D.2A — Build security and Lint coverage

## Status and scope

Baseline `74ad6f4716ef81e5526618258bee823976e2c87f` on `feature/architecture-foundation`, initially clean. The accepted configuration remains Gradle/Wrapper 9.9.3, Eclipse Temurin 25.0.5.1+2, AGP 9.5.3, D8/R8 9.5.29, KGP and Compose compiler 2.4.21, JVM target 11 and SDK 24/37/37. Stage 1D.2's app configuration, HTTP/HTTPS playback and catalog transport remain in place. Experiments ran in ignored isolated checkouts.

**Guava investigation completed. Production remediation is pending.** The root buildscript constraint works for the AGP/Kotlin plugin loader in isolation. The separate Lint tool configuration and worker still load the affected version with that constraint alone. **Lifecycle investigation completed. The current two checks remain skipped.** Restoration evidence and scope are described below.

## Guava advisory and effective classpaths

The upstream advisory CVE-2026-102554 / GHSA-xxph-c9ww-hj94 lists affected Maven versions from 4.0 through 33.7.1-jre and fixes from 33.7.2-android. The corresponding first fixed releases are 33.7.2-android and 33.7.2-jre. The affected collection implementations can allocate an excessive amount of memory during native Java object deserialization. Exploitation requires attacker-influenced serialized bytes reaching the affected deserialization code in a process with the affected implementation. Merely loading a collection, resolving a Maven dependency, or reading JSON does not establish that path. The current OSV refresh matched the original affected JRE version and returned no match for the two fixed variants or the measured candidate transitives. [Upstream advisory](https://github.com/google/guava/security/advisories/GHSA-xxph-c9ww-hj94) · [Guava release](https://github.com/google/guava/releases/tag/v33.7.2) · [OSV results](../audits/stage-1d2a/osv.tsv)

| Boundary | Accepted effective outcome |
| --- | --- |
| Gradle distribution / daemon core | Bundles and loads `guava-33.7.2-jre.jar` under the Gradle core loader. This is separate from application plugin resolution. |
| Settings / Foojay | Settings plugin graph has no Guava selection. The Foojay plugin loader lookup did not expose the unrelocated Guava class. |
| Root, app plugin loader, AGP and Compose/KGP scope | The root buildscript resolves `33.4.0-jre`. The app plugin loader inherits that root loader even though resolving its own buildscript classpath does not show a corresponding app-level module. `ImmutableList` is actually loaded from the affected JAR in the shared instrumenting loader. |
| Lint 32.5.3 | Independent `androidLintTool` resolution selects `33.4.0-jre`. The Lint CLI and the affected Guava class were recorded under the same worker classloader. |
| D8/R8 | Software entry points come from AGP tooling. The R8 class is visible from `builder-9.5.3.jar` in the plugin loader, and the prescribed tasks and R8 compiler mapping provide separate execution evidence. |
| Packaged application | App runtime continues to select `33.7.2-android`. An app dependency constraint does not change either tooling loader. |

One shortest root path is `com.android.application:com.android.application.gradle.plugin:9.5.3 → com.android.tools.build:gradle:9.5.3 → com.android.tools:sdk-common:32.5.3 → com.google.guava:guava:33.4.0-jre`. Multiple AGP components request the same version, including Android tooling and Data Binding. Other paths request 33.3.1-jre, 32.0.1-jre and 18.0. The independent Lint path includes `com.android.tools.lint:lint-gradle:32.5.3 → com.android.tools.lint:lint:32.5.3 → com.google.guava:guava:33.4.0-jre`. The graph export includes the acyclic paths and requested coordinates. The external artifacts are located under the Gradle cache's `caches/modules-2/files-2.1/com.google.guava/guava/<version>/<hash>/` tree. The affected code-source SHA-256 is `b918c98a7e44dbe94ebd9fe3e40cddaadb5a93e6a78eb6008b42df237241e538`. The fixed JRE SHA-256 is `b530942257fb935f8b2cfaa5f8eb5bd59c555fd8e8d01b8ce98912e077ea606c`. Both values matched the relevant published JARs. The passive class observer returned no transformed class bytes. [Exact paths](../audits/stage-1d2a/guava-paths.tsv) · [Loaded artifacts](../audits/stage-1d2a/effective-loaders.tsv) · [Publisher hashes](../audits/stage-1d2a/artifact-integrity.tsv)

The Kotlin compiler embeddable 2.4.21 JAR separately contains relocated classes under `org.jetbrains.kotlin.com.google.common.collect`, including `ImmutableList` and `MapMakerInternalMap`. The compiler graph has no separate Guava module and the inspected archive did not establish the upstream version of those copied classes. Their exact provenance, affected status and reachability are **NOT VERIFIED**. The project constraints cannot replace embedded classes. The AGP builder JAR did not contain corresponding Guava class definitions and the 66 inspected Lint runtime JARs contained no additional copy of the probed Guava classes outside the selected artifact.

### Exposure and mitigation candidates

Local Gradle execution and Lint demonstrated affected class loading. Root buildscript evaluation and Android tooling can therefore use it. Standard local, release, Lint and test commands and Gradle model/task configuration were exercised. Android Studio synchronization and CI execution were not. Maven resolution, input parsing, AGP tasks, configuration-cache use, downloaded build inputs and test execution were examined as boundaries. The validation used `--no-build-cache`. No trustworthy proof establishes or excludes externally supplied native Java-serialization data reaching the affected Guava classes in these paths. That reachability is **NOT VERIFIED**. Test runner and build tool code can execute trusted repository logic. Unreviewed repository contributions have an independent build-script execution boundary. No malicious input or vulnerable deserialization call was executed.

The isolated root `buildscript.dependencies.constraints.add("classpath", "com.google.guava:guava:33.7.2-jre")` changed the actual plugin loader to the fixed publisher JAR. Kotlin/Compose, JVM tests, Lint, debug and release packaging ran in that isolated trial. App, compiler, test and application buildscript exports remained byte-identical. The root graph change also changes FailureAccess 1.0.2→1.0.3, Error Prone Annotations 2.36.0→2.50.0, J2ObjC Annotations 3.0.0→3.1 and adds JSpecify 1.0.1. Checker Qual falls from 3.43.0 to 2.5.8 because Guava no longer supplies the higher request and TensorFlow Lite Metadata still requests 2.5.8. The downgrade is a build-only compatibility concern. Successful tasks do not establish binary compatibility across all plugin or IDE paths.

The Android artifact remains an independent selection. Resolution via a global force, manual JAR replacement, or a global init script was excluded. The official AGP 9.5 notes list 9.5.3 as the latest maintenance release in that line on the review date. Moving to a newer AGP line is a separate toolchain proposal. A second isolated trial added the same constraint directly to AGP's separate `androidLintTool` configuration. Gradle accepted the declaration and the passive observer confirmed that the Lint CLI's worker loaded `33.7.2-jre`. Lint executed and still reported the unrelated Lifecycle warning. Both external Guava loaders can therefore be patched without a global force. The Lint scope also loses Checker Qual 3.43.0 and JSR-305 3.0.2 while gaining JSpecify and the reviewed version changes. `androidLintTool` is an AGP implementation configuration name. No documented public compatibility guarantee was established for that name. This trial was limited to the graph, loaded classes and Lint and was retained only as an experiment. [Two-constraint delta](../audits/stage-1d2a/tool-delta.tsv) [Gradle constraints](https://docs.gradle.org/9.9.3/userguide/dependency_constraints.html) · [AGP 9.5 release notes](https://developer.android.com/build/releases/agp-9-5-0-release-notes) · [Graph comparison](../audits/stage-1d2a/graph-comparison.tsv)

Maven Central publishes the audited JRE candidate, binary/source provenance and the transitive artifacts. The candidate Guava and FailureAccess archives contain Apache-2.0 text matching the text already retained for Stage 1D.1. The J2ObjC, Error Prone and JSpecify publications declare Apache-2.0. Checker Qual 2.5.8 declares MIT. These are build artifacts in the experiment. No new application-side SDK, advertising, tracking, paid service or initializer was added. [Candidate license evidence](../licenses/stage-1d2a/README.md)

## Lifecycle Lint investigation

The accepted Lint 32.5.3 setup reproduces `ObsoleteLintCustomCheck` on Lifecycle Runtime Android **2.9.4**, registry `androidx.lifecycle.lint.LifecycleRuntimeIssueRegistry`, Lint JAR SHA-256 `34bf6ea82a33bb863aaf29dc9e7969c3424e02f1497466a4e18f63a9aaa899ec`. The reference comes from `LifecycleWhenChecksKt.class` and expects `org.jetbrains.kotlin.asJava.elements.KtLightModifierList#getKotlinOrigin(): org.jetbrains.kotlin.psi.KtModifierList`. This is a compatibility check on loading a custom registry, before either detector executes on application PSI. Lint reports the failed reference and skips the registry's `UnsafeLifecycleWhenUsage` and `RepeatOnLifecycleWrongUsage`. A direct lookup using a reconstructed 66-JAR Lint classpath independently returned `java.lang.ClassNotFoundException`. The original Lint run reports a verifier diagnostic rather than an uncaught `NoSuchMethodError` or a detector crash. The lookup trace is from the isolated diagnostic. [Verifier and lookup evidence](../audits/stage-1d2a/lint-psi.txt) · [Registry digests](../audits/stage-1d2a/lifecycle-registries.tsv) The observed warning names both missing checks. The reporting and class-load evidence does not establish execution of every unrelated detector.

The Lint worker uses the AGP Lint PSI toolchain rather than the app's Gradle compiler classpath. Selecting a different Kotlin Gradle dependency cannot on its own supply this worker API. Project-local Lint suppression, detector removal and an unofficial replacement were excluded. The official 2.10.0 and 2.11.1 Lifecycle Runtime Android AARs contain updated embedded registry JARs without the old `KtLightModifierList` reference. Adding the unmodified official 2.10.0 embedded JAR via the supported `lintChecks` dependency left the accepted registry warning and produced neither target finding on the fixtures. This did not restore coverage. Selecting official Lifecycle Runtime KTX 2.10.0 in a separate isolated runtime trial loaded a compatible registry. It reported `RepeatOnLifecycleWrongUsage` for registration from `onStart` and `UnsafeLifecycleWhenUsage` for UI access in an unsafe `finally`. The final valid fixture registered from `onCreate` and performed only non-UI cleanup in `finally`, with zero findings for those issue IDs. The first proposed guard form also triggered the unsafe check and is recorded as a separate observation. The final experimental Lint failure is expected from its two deliberate errors. No diagnostic source or version upgrade was transferred to the accepted checkout. The 2.11.1 registry was inspected statically. [Fixture results](../audits/stage-1d2a/lint-observations.tsv) [Lifecycle release notes](https://developer.android.com/jetpack/androidx/releases/lifecycle) · [Unsafe lifecycle rule](https://googlesamples.github.io/android-custom-lint-rules/checks/UnsafeLifecycleWhenUsage.md.html) · [Wrong repeatOnLifecycle rule](https://googlesamples.github.io/android-custom-lint-rules/checks/RepeatOnLifecycleWrongUsage.md.html)

Manual review found no `repeatOnLifecycle`, `whenStarted`, `whenCreated`, `whenResumed` or `launchWhen*` call in production. `MainActivity` displays the existing greeting. Playback serializes work on the application looper, invalidates attempt generations before closing, and unregisters the network callback on teardown. Stage 1D.3 should verify collection initiated once at the owner boundary, correct cancellation on Activity destruction and repeatable MediaController connection/disconnection without retaining a stale binder or competing state owner. Behavioral tests supplement this work. Static-analysis coverage remains a separate requirement.

## Accepted configuration regression

All 21 accepted graph exports are byte-identical to Stage 1D.2. The application and buildscript graph, environment, compiler selections, manifest and approved runtime dependencies are preserved. Debug and release merged manifests match byte for byte, including INTERNET, ACCESS_NETWORK_STATE, absence of WAKE_LOCK, the network security configuration, Startup metadata and exported components. [Graph exports](../audits/stage-1d2a/graph-comparison.tsv) · [Manifest hashes](../audits/stage-1d2a/manifest.tsv)

All seven required online tasks passed. The JVM suite passed **170/170**, and Android API 37 passed **56/56**, for **226 successful online executions**. All 170 JVM tests also passed offline from an isolated clean checkout with no build cache. Online Lint produced 0 errors and 22 warnings, including both the existing Lifecycle exception and the owner-approved cleartext warning. Offline Lint produced 0 errors and 16 warnings. Repeated accepted Lint also completed. Debug D8 and release R8 tasks executed. R8 reports 9.5.29 with minimum API 24. No linkage error was observed in the accepted tasks. Android Studio synchronization, CI, an independent reproducible build and device breadth remain **NOT VERIFIED**. [Build task results](../audits/stage-1d2a/build.tsv) · [Test counts](../audits/stage-1d2a/test-counts.tsv) · [Renderer events](../audits/stage-1d2a/renderer.txt)

| Package | Stage 1D.2 bytes | Accepted online bytes | Accepted offline bytes |
| --- | ---: | ---: | ---: |
| Debug APK | 15,570,987 | 15,570,987 | 15,570,987 |
| Unsigned release APK | 2,951,914 | 2,951,914 | 2,951,914 |
| Release AAB | 4,830,275 | 4,830,274 | 4,830,205 |

Debug APKs match the previously validated bytes. In both release archives the only changed uncompressed entry is AGP's version-control metadata. DEX, resources, package manifests and native entries match Stage 1D.2, which also verifies preservation of playback classes and test isolation. No candidate Buildscript JRE Guava is newly packaged. Existing R8 rules are unchanged. [ZIP entries and digests](../audits/stage-1d2a/packages.tsv)

The Stage 1D.2 startup evidence applies to the identical debug APK. This stage also repeated cold launch on API 37. The greeting appeared without an app exception. Over 30.002 s the app UID recorded 0 B received and 0 B sent, with zero delegated-tag bytes. The Wi-Fi capture contained 18,941 IPv4 TCP/UDP packets and no Radio Browser DNS/SNI matches. The 43 app trace markers showed no font-provider query or app-to-Play Services Binder calls. No app-attributed automatic playback or unexplained traffic was observed. Controlled playback tests ran after the observation window. No additional public radio probe was made. [Startup observation](../audits/stage-1d2a/startup.tsv)

## Acceptance criteria

### Guava investigation

| Criterion | Status | Scope |
| --- | --- | --- |
| Advisory applicability verified | PASS | See the investigation and linked evidence. |
| Exact vulnerable dependency owner identified | PASS | See the investigation and linked evidence. |
| Complete dependency paths documented | PASS | See the investigation and linked evidence. |
| Relevant classloader identified | PASS | See the investigation and linked evidence. |
| Effective loaded artifact verified | PASS | See the investigation and linked evidence. |
| Build-time exposure assessed | PASS | Affected loading observed. Reachability of attacker-controlled serialized input remains unverified. |
| Fixed JRE candidate evaluated | PASS | See the investigation and linked evidence. |
| Candidate integrity verified | PASS | See the investigation and linked evidence. |
| Candidate licensing verified | PASS | See the investigation and linked evidence. |
| Candidate compatibility assessed | PASS | See the investigation and linked evidence. |
| Minimal remediation feasibility established | PASS | Targeted separate constraints worked in isolation, subject to collateral tool dependencies and owner approval. |
| Vulnerable selection removed, if remediation was applied | BLOCKED | No production change. The two-constraint trial removed the affected selection in both named tool classpaths. |
| Effective fixed artifact verified, if remediation was applied | PASS | Both tool loaders used the fixed 33.7.2-jre JAR in the isolated two-constraint trial. |
| Remaining affected classloaders documented | PASS | See the investigation and linked evidence. |

### Lint investigation

| Criterion | Status | Scope |
| --- | --- | --- |
| Original warning reproduced | PASS | See the investigation and linked evidence. |
| Exact incompatible API identified | PASS | See the investigation and linked evidence. |
| Affected registry verified | PASS | See the investigation and linked evidence. |
| Skipped detector IDs verified | PASS | See the investigation and linked evidence. |
| Supported remediation options assessed | PASS | See the investigation and linked evidence. |
| UnsafeLifecycleWhenUsage execution restored, if possible | BLOCKED | The positive and negative fixtures behaved as expected with experimental Lifecycle 2.10.0. Production registry unchanged. |
| RepeatOnLifecycleWrongUsage execution restored, if possible | BLOCKED | The positive and negative fixtures behaved as expected with experimental Lifecycle 2.10.0. Production registry unchanged. |
| Positive and negative fixtures verified, if remediation was applied | PASS | Both checks diagnosed only the final negative fixture in the isolated Lifecycle runtime trial. |
| No warning suppression introduced | PASS | See the investigation and linked evidence. |
| Remaining coverage limitations documented | PASS | Both skipped issue IDs and the absence of an approved replacement were recorded. |

### Production regression

| Criterion | Status | Scope |
| --- | --- | --- |
| Accepted toolchain preserved | PASS | Accepted configuration. |
| Production runtime dependency graph preserved | PASS | Accepted configuration. |
| Production Guava constraint preserved | PASS | Accepted configuration. |
| Production manifest preserved | PASS | Accepted configuration. |
| HTTP playback preserved | PASS | Accepted configuration. |
| HTTPS playback preserved | PASS | Accepted configuration. |
| Catalog HTTPS security preserved | PASS | Accepted configuration. |
| Existing 170 JVM tests passed | PASS | Accepted configuration. |
| Existing 56 Android tests passed | PASS | Accepted configuration. |
| Debug build passed | PASS | Accepted configuration. |
| Release build passed | PASS | Accepted configuration. |
| AAB generation passed | PASS | Accepted configuration. |
| Actual R8 execution verified | PASS | Accepted configuration. |
| Zero Lint errors | PASS | Accepted configuration. |
| Offline build passed | PASS | Accepted configuration. |
| Production package isolation preserved | PASS | Accepted configuration. |
| Startup privacy preserved | PASS | Accepted configuration. |
| No unauthorized permanent changes | PASS | Accepted configuration. |

## Owner decisions and Stage 1D.3

No buildscript, Lint or app configuration change was retained. A separately approved build-tool remediation must verify both AGP and Lint effective classpaths, address the Checker Qual regression and repeat synchronization and runtime validation. The smallest demonstrated detector fix is an owner-approved evaluation of the official Lifecycle Runtime KTX 2.10.0 selection, including its transitive graph and full app regression. Use the same positive and negative fixture cases and verify that the accepted app build has zero real Lint errors. The isolated `lintChecks` attempt provides no basis for applying that dependency to the production build. Stage 1D.3 can proceed on the tested playback baseline if the owner accepts the documented build-tool security and static-analysis exceptions. Treat new lifecycle-bound collection and controller binding as testable parts of that stage.
