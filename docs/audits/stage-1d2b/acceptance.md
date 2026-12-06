# Stage 1D.2B acceptance criteria

Local acceptance covers the external Guava JRE selections and the approved AndroidX update. The separate embedded Kotlin compiler remediation is **BLOCKED**. See the [stage report](../../stages/STAGE-1D.2B.md) for the residual risk and official compiler proposal.

## Build security

| Criterion | Status | Evidence |
| --- | --- | --- |
| Guava advisory revalidated | PASS | [Upstream advisory](https://github.com/google/guava/security/advisories/GHSA-xxph-c9ww-hj94) and [OSV](osv.tsv) |
| Root buildscript fixed version selected | PASS | `33.7.2-jre` in [requests](tooling-requests.tsv) |
| Root plugin loader fixed artifact verified | PASS | `ImmutableList` code source in [loaders](effective-loaders.tsv) |
| Independent Lint fixed version selected | PASS | `androidLintTool` in [requests](tooling-requests.tsv) |
| Actual Lint worker fixed artifact verified | PASS | Shared worker identity for `LintCliClient` and `ImmutableList` in [loaders](effective-loaders.tsv) |
| Gradle Core fixed selection preserved | PASS | Gradle distribution code source in [loaders](effective-loaders.tsv) |
| Production Android Guava preserved | PASS | [APK runtime inventory](../../dependencies-release.txt) and [package inspection](package-isolation.tsv) |
| Affected external Guava absent from remediated classpaths | PASS | [Tool graph deltas](tooling-graph-deltas.tsv) and [loaders](effective-loaders.tsv) |
| Changed tooling artifact integrity verified | PASS | [Publisher checks](artifact-integrity.tsv) |
| Changed tooling licenses verified | PASS | [License evidence](../../licenses/stage-1d2b/README.md) |
| Checker Qual disposition justified | PASS | Root `3.43.0`, absent from independent Lint. [Requesters](tooling-requests.tsv) |
| Other collateral graph changes verified | PASS | [Graph deltas](tooling-graph-deltas.tsv), [advisories](osv.tsv) and [build results](build.tsv) |
| No global dependency forcing | PASS | Configuration diff contains project-local constraints |
| Relocated Kotlin Guava investigated | PASS | [Embedded class inventory](embedded-guava.tsv) and [method comparison](embedded-methods.tsv) |
| Remaining embedded limitations documented | PASS | [Affected implementation and proposed migration](../../stages/STAGE-1D.2B.md#embedded-kotlin-compiler-copy) |

## Lifecycle remediation

| Criterion | Status | Evidence |
| --- | --- | --- |
| Lifecycle security review completed | PASS | [OSV](osv.tsv) and [archive review](archive-inspection.tsv) |
| Lifecycle licensing verified | PASS | [License evidence](../../licenses/stage-1d2b/README.md) |
| Lifecycle artifact integrity verified | PASS | [Google Maven metadata and hashes](artifact-integrity.tsv) |
| Lifecycle dependency graph accepted | PASS | Lifecycle `2.10.0` and owner-approved SavedState `1.4.0`. [All application deltas](application-graph-deltas.tsv) |
| Android API compatibility assessed | PASS | [AAR metadata](archive-inspection.tsv) and [API 37 tests](android-tests.tsv) |
| Compatible Lint registry actually loaded | PASS | [Registry classloader and selected AAR](effective-loaders.tsv) |
| `UnsafeLifecycleWhenUsage` restored | PASS | [Positive and negative fixture results](lint-fixtures.tsv) |
| `RepeatOnLifecycleWrongUsage` restored | PASS | [Positive and negative fixture results](lint-fixtures.tsv) |
| Both negative fixtures produce expected findings | PASS | Two deliberate Lint errors. [Fixture output](lint-fixtures.tsv) |
| Both valid fixtures pass | PASS | Zero target findings. [Fixture output](lint-fixtures.tsv) |
| Original incompatible registry no longer causes skipped checks | PASS | [Lint inventory](lint-inventory.tsv) and [fixture output](lint-fixtures.tsv) |
| No new detector coverage regression introduced | PASS | Repeated Lint runs show no new reported compatibility or skipped-detector issue. [Lint inventory](lint-inventory.tsv) |
| No Lint suppression introduced | PASS | Configuration diff has no suppression change |
| Temporary diagnostic fixtures removed | PASS | Working checkout and [package scan](package-isolation.tsv) |

## Production regression

| Criterion | Status | Evidence |
| --- | --- | --- |
| Accepted toolchain preserved | PASS | [Graph hashes](graph-comparison.tsv), [tool models](ide-model.txt) and [dexing evidence](dexing.txt) |
| Production dependencies preserved outside authorized changes | PASS | [Application graph deltas](application-graph-deltas.tsv) |
| Production Media3 version preserved | PASS | `1.11.1` in [release runtime](../../dependencies-release.txt) |
| Production manifest preserved | PASS | [Exact merged manifest hashes](manifest.tsv) |
| Network Security Configuration preserved | PASS | Source diff and [merged manifests](manifest.tsv) |
| HTTP playback passed | PASS | Actual renderer output on nonstandard ports. [Renderer events](renderer.txt) |
| HTTPS playback passed | PASS | Actual renderer output on nonstandard ports. [Renderer events](renderer.txt) |
| Catalog HTTPS isolation preserved | PASS | Catalog and socket pipeline cases in [Android tests](android-tests.tsv) |
| Existing 170 JVM tests passed | PASS | [Test totals](test-counts.tsv) |
| Existing 56 Android tests passed | PASS | [Test totals](test-counts.tsv) and [case results](android-tests.tsv) |
| Debug build passed | PASS | [Builds](build.tsv) |
| Release build passed | PASS | [Builds](build.tsv) |
| AAB generation passed | PASS | [Builds](build.tsv) and [hashes](packages.tsv) |
| Actual D8/R8 execution verified | PASS | [Dexing and release mapping evidence](dexing.txt) |
| Zero Lint errors | PASS | [Production Lint inventory](lint-inventory.tsv) |
| Clean offline build passed | PASS | [Builds](build.tsv) and [test totals](test-counts.tsv) |
| Production package isolation preserved | PASS | [DEX and native entry checks](package-isolation.tsv) and [package changes](package-changes.tsv) |
| Startup privacy preserved | PASS | [API 37 cold startup and idle comparison](startup.tsv) |
| No unauthorized permanent changes | PASS | Final Git diff, with only four Gradle changes and stage documentation and audit evidence |

## Additional verification

| Criterion | Status | Evidence or gap |
| --- | --- | --- |
| Actual Android Studio synchronization | NOT VERIFIED | Standalone [Gradle Tooling API models](ide-model.txt) passed. Studio import was outside the executed checks. |
| Independent CI execution | NOT VERIFIED | Builds ran on one host. |
| Exact provenance of all relocated Kotlin Guava | NOT VERIFIED | The source tag and affected method behavior are established. Duplicate inputs and packaging transforms leave per-class provenance open. |
| Native Java deserialization reachability | NOT VERIFIED | The identified affected methods exist. Ordinary compiler reachability was outside the established evidence. |
| Official fix for the embedded affected implementations | BLOCKED | [Proposed compiler remediation](../../stages/STAGE-1D.2B.md#embedded-kotlin-compiler-copy) needs an official publication and owner approval. |
| API 24 runtime | NOT VERIFIED | Compatibility assessed from the published artifacts and min API build metadata. Executed tests used API 37. |
| Physical-device playback | NOT VERIFIED | Real renderer regression ran on an API 37 emulator. |
| Independent F-Droid build | NOT VERIFIED | Independent infrastructure was outside the executed checks. |
| Distribution-wide licensing | NOT VERIFIED | Scoped dependency audit completed. Distribution-wide review remains separate. |
| Live popular-station catalog access | BLOCKED | Previous live-access result remains open. This stage uses deterministic integration tests. [Stage 1C](../../stages/STAGE-1C.md) |
