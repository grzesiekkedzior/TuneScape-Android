# Stage 1O.2C.5B — Final Build Security Review

**PASS WITH LIMITATIONS** for TuneScape 1.0.0. Close the dedicated build audit once the owner accepts the listed residual risks. Publication remains on hold. Stage 1L is deferred. Subsequent work awaits explicit acceptance.

The [audit record](../audits/stage-1o.2c.5b/README.md) contains the applicability decisions, controls, maintenance steps and comparisons. The [clean starting revision](../audits/stage-1o.2c.5b/baseline.txt) includes the accepted 5A changes. Only documentation and audit evidence changed. GPL-3.0-only licensing, signing configuration, runtime behavior and architecture are preserved.

## Decision for the owner

Gradle 9.9.4 resolves both outstanding Gradle findings. The Wrapper, repository restrictions, checksum verification and strict locks passed the scoped checks. The owner must decide on the eight AGP and Lint advisories, embedded compiler deserialization, Guava hash flooding and the documented bootstrap, cache and detached resolution limits. Tool upgrades, dependency overrides and trust policy changes require separate approval.

[Guava CVE-2026-118042](../audits/stage-1o.2c.5b/README.md#guava-hash-flooding) affects the selected 33.7.2-jre tools. The 33.7.2-android runtime contains susceptible code, with no identified untrusted application input reaching it. Kotlin 2.4.21 embeds the affected LinkedHashMultimap implementation used for compiler diagnostics. The owner must accept the residual CPU exhaustion risk or request remediation. The scoped follow-up used existing binaries and changed documentation only. The Windows results below are from the preceding 5B run.

## Mandatory Stage 1P.1 check

Before approving release signing, record the actual signing and verification tools, provider names and versions, and which Bouncy Castle components handle keys, certificate chains, signature verification or ASN.1 data on each intended signing path. Trace each of the [four Bouncy Castle findings](../audits/stage-1o.2c.5b/README.md#advisory-disposition) against the providers actually selected. Document evidence for any excluded path. Verify the signed outputs with the appropriate channel tools against the approved signer identity and confirm rejection of a modified test copy. Retain sanitized results without secrets. Block signing approval if provider selection is unknown, verification fails or a relevant finding lacks an owner decision. The unsigned 5B build cannot satisfy this check.

## Windows validation

| Check | Result |
|---|---|
| assembleDebug, assembleRelease, assembleDebugAndroidTest | PASS, debug, unsigned release and test APKs built |
| testDebugUnitTest | PASS, 334 tests, zero skipped, failed or errored |
| lintDebug | PASS, 29 warnings, zero errors |
| Repository, verification and locking fixtures | PASS, 19 + 4 + 10 cases |
| Baseline comparison | PASS, 21 identical reports and six unchanged security files |
| Android Studio sync | PASS from accepted 5A cold and restored imports |
| Connected tests | Unexecuted, host adb listed no devices |
| Linux | Untested, no installed WSL distribution or suitable Linux builder identified |

The sandbox initially denied the Wrapper cache lock and adb startup. Both recovered with host access. The forced offline build executed all 138 tasks. Existing deprecation warnings remain. Cross-platform and byte-for-byte package reproducibility are deferred.

## Reproduction

Use PowerShell 7 on Windows x64, Git, the checked-in Gradle 9.9.4 Wrapper, Eclipse Temurin 25.0.5.1+2-LTS as launcher and daemon, AGP 9.5.3 and Kotlin/Compose compiler 2.4.21. Use the [recorded SDK setup](../audits/stage-1o.2b/validation.md) with Android platform 37 revision 2, Build Tools 36.0.0 and platform tools 37.0.3. Accept SDK licenses, configure sdk.dir in local.properties and check the local Java discovery paths. The IDE and absolute user paths are host-specific. The Gradle user home needs write access, the verified distribution and reviewed dependencies including Studio classifiers. For an empty home reuse the [5A sync procedure](STAGE-1O.2C.5A.md#android-studio-validation) with HTTPS access and the existing JDK and SDK. Check import success and compare all six hashes before proceeding offline.

From the project root use unused fixture paths. Run each probe separately and check its exit status. Only disposable fixtures write synthetic locks. Compare the working hashes against [final.txt](../audits/stage-1o.2c.5b/final.txt) on both sides of the run.

~~~powershell
.\gradlew.bat --offline --rerun-tasks --no-configuration-cache --no-build-cache --max-workers=3 -I docs/audits/stage-1j/compare-graphs.gradle "-DstageDir=$pwd/build/graphs5b" :app:compareStageGraphs assembleDebug assembleRelease testDebugUnitTest lintDebug assembleDebugAndroidTest
./docs/audits/stage-1o.2c.2/probe.ps1
./docs/audits/stage-1o.2c.3/probe.ps1 build/probe5b3
./docs/audits/stage-1o.2c.4/probe.ps1 build/probe5b4
./docs/audits/stage-1o.2c.5a/verify.ps1 -Graphs build/graphs5b
~~~

Count XML suites under app/build/test-results/testDebugUnitTest and issue severities in app/build/reports/lint-results-debug.xml. Compare SHA-256 by filename against the 5A graph manifest. For a future Linux check use the same SDK packages and JDK, the POSIX launcher and an absolute Linux stageDir. Keep Windows-specific IDE and platform artifact checks scoped to their host.
