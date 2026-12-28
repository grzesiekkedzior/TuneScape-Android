# Stage 1O.2C.5A — Android Studio sync and source verification

**PASS** on Windows. Owner acceptance of the completed stage is pending.
Stage 1L remains deferred. Work started on a clean feature/architecture-foundation at 43fa65efe1cc06d653801345d94b19e991b351b8.
Reviewed AGENTS.md, the architecture and Stages 1O.2C.2 through 1O.2C.4.

## Failure sequence and scope

The [Studio log extract](../audits/stage-1o.2c.5a/sync.log.txt) uses local time.
On 2026-12-28 Android Studio retried the failed import at startup. Try Again
reproduced the 216 missing rows for 107 source archives in studio.tsv from
Stage 1O.2C.4. Repository, coordinate, filename and occurrence counts matched.
After resolving each failure, the next import exposed further requests.
The counts below refer to the specific retained reports under
build/reports/dependency-verification. Repeated rows need only one pin.

| Report suffix | Request | Rows | Files | Audit evidence |
|---|---|---:|---:|---|
| 1712102 | Plugin classpath sources | 216 | 107 | sources.tsv |
| 1891532 | Gradle IDE sources | 5 | 1 | gradle-source.tsv |
| 2523783 | Additional plugin sources and Guava | 20 | 5 | second |
| 2716313 | Android test compile documentation | 17 | 17 | docs5a |
| 2917404 | Android test compile sources and samples | 97 | 97 | app5a |
| 3128732 | Android test runtime sources and samples | 26 | 26 | run5a |
| 3231614 | Unit test runtime sources and samples | 5 | 5 | unit5a |

All 386 verification rows reported missing checksums. No mismatches or
standalone binary or descriptor requests appeared. After resolving the plugin
requests, Studio also failed on missing strict state for the runtime copy.
The project now has 923 SHA-256 pins. All 665 prior files retain their
digests. The 258 additions consist of 217 source JARs, 23 sample source
JARs, 17 Javadoc JARs and the one owner-approved ZIP.

## Gradle source decision

The owner conditionally approved the [previously blocked file](../audits/stage-1o.2c.5a/gradle-source.tsv).
The row records component, filename, occurrences, digest, official sidecar
and disposition. The version matches the Wrapper distribution URL. The
existing Wrapper SHA-256 covers only the bin ZIP. The Gradle distributions
source request arose during Studio model import in a detached configuration.
Studio's cold Download info showed the official services.gradle.org distribution
URL. A fresh HTTPS download from that URL ended on the GitHub release
asset host. The official SHA-256 sidecar redirected to downloads.gradle.org.
The sidecar, original cache, fresh ZIP and recorded digest matched before
admission. The isolated Studio cache confirmed the same SHA-256 afterwards.

Inspection found Gradle source trees, license text, a Wrapper JAR and
documentation fixture JARs. The archive is used for IDE Gradle sources.
No nested file was selected as an application or build dependency.
There is no Gradle distribution coordinate in the locks or exported graphs.
No repository was added. This request is distinct from Portal and Central
module resolution. The pin checks file identity whenever Gradle requests it.
IDE-only describes observed use. Verification metadata cannot restrict the
caller or sandbox archive readers. A future Wrapper change needs a separate
source review. No other distribution, classifier or version is approved.

## Provenance and licensing

The [first inventory](../audits/stage-1o.2c.5a/sources.tsv) and
[additional requests](../audits/stage-1o.2c.5a/additional.tsv) record each
request, digest, upstream evidence and endpoint. Each entry corresponds
to a failed sync for an existing locked module and version with a pinned
binary. The four Kotlin plugin archives with the plain sources classifier supplement Gradle-specific
variants for the same versions. Sample source classifiers can have a different
published filename. The already pinned module descriptor supplies that mapping.
Google owns 156 files, Central 100 and the Portal one Foojay file served via
Gradle's artifact host. Cached and newly fetched HTTPS bytes matched for
each file. All 257 also matched in a separate empty-cache IDE import.

* [Module evidence](../audits/stage-1o.2c.5a/module-evidence.tsv) lists
  component, filename and baseline module SHA-256 for 136 sources whose
  digest could be checked against a previously pinned descriptor. Rehash
  the descriptor before comparing variants.files by name and SHA-256.
* 170 SHA-256 sidecars matched. Another 85 SHA-1 sidecars matched as secondary
  evidence only. Of the 121 files without a recorded descriptor match, 50
  had SHA-256 sidecars and 69 had SHA-1 sidecars. The remaining two,
  javax.inject 1 and kxml2 2.3.0 sources, rely on the owner download and
  cache comparisons. A failed sidecar fetch cannot establish absence.
  The same infrastructure may supply both bytes and checksums. Initial
  publisher compromise, independent signing and reproducibility remain
  outside this assurance.
* Archive checks found no binary extensions listed in review.ps1 in the 257
  JARs. The TensorFlow Lite metadata sources contain a publisher placeholder.
  Seven AndroidX archives with zero code count include manifest and license
  material. These files still require verification for model resolution.
  Counts use filename extensions. No source-to-binary equivalence is assumed.
* These classifiers and the Gradle ZIP remain local development material
  under their respective publisher licenses. They add no runtime library,
  redistribution, service, telemetry or packaged notices. GPL-3.0-only and
  third-party notices are preserved.

## Locking and policy

At 13:57:24 strict locking rejected :app:debugRuntimeClasspathCopy. Studio's Android
model import resolves a copy outside the ordinary named inventory. The
only edit to app/gradle.lockfile adds the copy to the 131 existing
debugRuntimeClasspath rows. Removing that one membership token restores
the accepted file line for line. The four other lockfiles match the
baseline. Strict import succeeded with exactly this set. No lock write
was used on the project. During future runtime updates compare both sets
and maintain the copy explicitly, since ordinary lock generation may omit
IDE-only state. Investigate any divergence before accepting it.

Strict verification, metadata checks, lockAllConfigurations, strict
buildscript locking, exclusive ownership and FAIL_ON_PROJECT_REPOS remain
active. No repository, settings, build script, application, signing, SDK,
catalog, Wrapper, plugin or dependency version changed. Detached requests
retain the coverage limitations of Stage 1O.2C.4.

## Android Studio validation

The imported Android view showed app and Gradle Scripts, the app run
configuration and resolved test symbols. Go to Declaration from assertThrows
in CountryTest.kt opened JUnit 4.13.2 Assert.java at the documented method
body in Reader Mode. This checks actual attached source navigation for a
representative library. The Sync view showed BUILD SUCCESSFUL.

* Ordinary Try Again finished at 14:08:11. Toolbar sync finished again at
  14:09:37. The app lock and verification XML held the final hashes across
  these imports. The other locks matched the clean baseline.
* An unused Gradle user home contained only the existing three Java installation
  properties. With no dependency or Wrapper cache, Studio completed toolbar
  sync at 14:18:42 in 6 min 7.631 s. The project directory, IDE indexes,
  installed SDK and JDK were reused. The cold home contained all 258 matching
  archives. The original default home was restored and toolbar sync finished
  at 14:22:15. The existing app build script srcDir deprecation was visible.
* [Baseline](../audits/stage-1o.2c.5a/baseline.txt) records five lock hashes
  and verification XML before edits. The intermediate after.txt records the
  first 107 pins. [Final hashes](../audits/stage-1o.2c.5a/final.txt) matched
  after repeat, isolated and restored imports and regression. No ordinary
  import wrote a lock or checksum. Timestamps alone were not used as proof.

## Regression and reproduction

PowerShell 7 from the repository root with the approved SDK and JDK.
Use unused probe directories. The fixture scripts only write synthetic
state in their own directories.

~~~powershell
./gradlew.bat --offline --rerun-tasks --no-configuration-cache --no-build-cache --max-workers=3 -I docs/audits/stage-1j/compare-graphs.gradle "-DstageDir=$pwd/build/graphs5afinal" :app:compareStageGraphs assembleDebug assembleRelease testDebugUnitTest lintDebug assembleDebugAndroidTest > build/regression5arerun.log
./docs/audits/stage-1o.2c.3/probe.ps1 build/probe5a3final
./docs/audits/stage-1o.2c.4/probe.ps1 build/probe5a4final
./docs/audits/stage-1o.2c.5a/verify.ps1
~~~

Both the incremental and forced offline builds passed. The forced run
executed all 138 tasks in 5 min 4 s. All 334 JVM tests passed with no
skips, failures or errors. Lint reported 29 warnings and zero errors.
Deprecation warnings remain. All four verification and ten locking probes
passed, including rejection of tampered files, missing pins, altered metadata,
incompatible and additional requests and missing lock state.

All [21 report hashes](../audits/stage-1o.2c.5a/graphs.tsv) match the accepted
Stage 1O.2C.4 post-lock column, including 13 graph reports and eight artifact
lists. The IDE copy adds no runtime modules. Binary inputs, packaging and
application code stayed identical. Device regression was omitted on that
basis. Windows was tested. Linux, APK bit reproducibility and general
coverage of detached configurations remain outside this result.

## Maintenance and rollback

Reproduce the failing import with strict controls in a disposable baseline
checkout. Run review.ps1 with the source or documentation report directory
from the repository root in PowerShell 7. Compare unique requests and
occurrences, cached and owner digests, pinned module declarations, lock
memberships and archive contents. Inspect each exception independently.
Use only locally generated reports and the normal Windows Gradle home.
The script produces evidence only.
verify.ps1 checks the frozen stage inputs,
working hashes, cache and report hashes. Never import unreviewed output.
On an upstream change or mismatch, stop and investigate the exact file.
Rollback together by removing only this stage's new artifact blocks and
the Gradle source component, and removing only the copy token on the 131
rows. Check baseline hashes and repeat the probes. The original sync
failures will return. Stage 1L remains deferred.

