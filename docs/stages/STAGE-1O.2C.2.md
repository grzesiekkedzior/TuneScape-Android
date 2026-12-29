# Stage 1O.2C.2 — Repository security hardening

The starting tree was clean on `feature/architecture-foundation` at
`0af5bc56f3635a6d502acb89d545a3834c812cfd`. The [previous stage](STAGE-1O.2C.1.md)
established the patched Wrapper and unchanged project graphs. The
[audit](../audits/stage-1o.2b/security.md#bootstrap-and-resolution) identified
overlapping sources and prefix matching in both resolution paths.

## Repository policy

| Scope | Before | After |
|---|---|---|
| Plugin markers and classpaths | Google first for prefixes com.android, com.google and androidx, then unrestricted Central and Portal | Google exclusively owns the exact groups com.android and androidx and their dot-separated descendants. Portal exclusively owns two Foojay modules. Central handles the remainder. |
| Project dependencies and tools | Google then Central, both unrestricted | Same Google boundary. Central handles the remainder. |

[Settings](../../settings.gradle.kts) retain the standard HTTPS endpoints and
FAIL_ON_PROJECT_REPOS. Exclusive content applies the inclusion to the owner
and excludes matching requests from other repositories in that handler.
An inclusion on Google alone would allow Central fallback. Both handlers
declare the Google boundary because plugin management runs before the
ordinary settings body. Review both when adding a group.

* Google serves the Android application marker, AGP implementation, AndroidX,
  AAPT2, Lint and Android test tooling. A missing Android module cannot fall
  through to Central. Similar prefixes such as androidxevil belong to Central.
* Central serves the Kotlin Compose marker and compiler, Kotlin libraries,
  Guava, Gson, protobuf, Dagger and other non-reserved groups. No observed
  com.google group needs a Google Maven exception. Central remains open
  to new groups outside the reserved names. This controls source overlap
  without maintaining a version-specific allowlist of every transitive library.
* The settings plugin requires the Foojay convention marker and its
  implementation org.gradle.toolchains:foojay-resolver. Both resolved through
  the Portal at 1.0.0. The plugin-only exception selects exact modules across
  versions. Other Portal modules are excluded. The library handler has no
  Portal and routes these names to Central like other non-Android groups.
  The Portal can redirect downloads. Ownership identifies the Gradle
  repository requested, not the ultimate storage host or publisher.

## Evidence

The [source inventory](../audits/stage-1o.2c.2/ownership.tsv) groups Gradle
download URLs by Maven path, retaining one row per group, module and version.
It covers every [accepted coordinate](../audits/stage-1o.2b/inventory.tsv).
Extra rows include parent POMs, metadata for candidate versions and tool
inputs. A download alone does not establish version selection.

| Maven endpoint | Accepted coordinates | All cold coordinates |
|---|---:|---:|
| dl.google.com | 178 | 210 |
| repo.maven.apache.org | 113 | 175 |
| plugins.gradle.org | 2 | 2 |

The 387 unique paths from 832 Gradle Maven download records covered every
group/module/version directory in the isolated files-2.1 cache. To repeat,
select lines starting with `Downloading https://` in the info log, strip
the repository base and filename and convert group path separators to dots.
Reject multiple owners for any coordinate. Compare the resulting set to the
accepted inventory and hash the matching files under each version directory.
The Wrapper distribution download is separate from Maven resolution.

The [comparison](../audits/stage-1o.2c.2/graphs.tsv) matches the
[accepted hashes](../audits/stage-1o.2c.1/inputs.tsv) for all 13 sorted
edge reports and eight artifact lists before and after the edit.
The [binary comparison](../audits/stage-1o.2c.2/artifacts.tsv) deduplicates
849 [audit rows](../audits/stage-1o.2b/artifacts.tsv) by coordinate and filename.
All 247 SHA-256 values match, including Foojay and Windows AAPT2.
Comparison after download provides continuity evidence only.

Run [probe.ps1](../audits/stage-1o.2c.2/probe.ps1) from the root with a fresh
fixture directory. It copies each settings repository block into a separate
ordinary resolution project and replaces repository factories with local
Maven directories. Each synthetic POM and empty JAR exists only at the tested
source. The [19 offline assertions](../audits/stage-1o.2c.2/probe.txt)
include 14 missing-module results and five positive controls. No synthetic
plugin executes. Real plugin loading is covered by the online build.

## Reproduction

Run the first command on the baseline and the second on the edited tree.
Use absent cold and coldProject directories. Keep the Gradle home outside
any clean task. The Stage 1J exporter needs configuration caching disabled.

```powershell
.\gradlew.bat --offline -I docs/audits/stage-1j/compare-graphs.gradle "-DstageDir=$pwd\build\before" :app:compareStageGraphs --no-configuration-cache
.\gradlew.bat -g "$pwd\build\cold" --no-configuration-cache --no-build-cache --project-cache-dir build/coldProject -I docs/audits/stage-1j/compare-graphs.gradle "-DstageDir=$pwd\build\after" :app:compareStageGraphs assembleDebug testDebugUnitTest lintDebug assembleRelease --info *> build/cold.log
.\gradlew.bat --offline --no-configuration-cache --no-build-cache connectedDebugAndroidTest *> build/device.log
```

The sandbox initially denied the host Wrapper lock and ADB startup. Host
access restored both. The initial baseline export with configuration caching
failed on task serialization. The explicit switch above fixed the export.

## Validation

The combined online run succeeded in 6m 33s. Both APK variants assembled,
all 334 JVM tests passed with no skips and debug Lint reported zero errors
and 29 warnings. The isolated run used a new Gradle user home and project
cache with task output caching disabled. The Android SDK and JDK were local.
The device run used the regular host cache offline.

The full connectedDebugAndroidTest run on Medium Phone API 37 succeeded in
19m 50s. The XML contained 237 tests, 216 passes, 21 skips and zero failures
or errors. Comparing class, method and outcome to the [earlier run](../audits/stage-1o.2b/android.tsv)
after accounting for the earlier SC-10 failure gave identical rows. Both the
SC-10 method and the recreation case interrupted in 1O.2C.1 passed this time.
The intermittent behavior remains open.

## Findings

[SC-05](../audits/stage-1o.2b/README.md) repository overlap is remediated
for the configured handlers. Lock state and host/SDK reproducibility remain
open. SC-04 remains open because a compromised owner can still supply altered
bytes. SC-03 retains its accepted patch. No dependency, signing, SDK or
application change was required. Verification and locking remain deferred.

**Verdict — PASS for Stage 1O.2C.2.** Owner acceptance pending.

Suggested commit message — `build(security): isolate Android and Foojay repository resolution`
