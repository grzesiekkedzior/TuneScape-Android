# Stage 1O.2C.3 — Gradle dependency verification

**PASS WITH LIMITATIONS** pending owner acceptance. Strict verification ran
on Windows. Initial trust, IDE and OS coverage and device timing limit the verdict.

Baseline: clean feature/architecture-foundation at e3c0f2dc1b130cbdf03f82948812df5e886c8f7a.
[Repository ownership](STAGE-1O.2C.2.md) still governs resolution. No settings,
version, runtime library, license, signing, SDK or application change was needed.
Stage 1L remains deferred.

## Enforcement

The Wrapper's Gradle 9.9.4 discovers [verification-metadata.xml](../../gradle/verification-metadata.xml)
in the root gradle directory. Its ordinary strict behavior applies to new resolutions.
The file enables metadata verification and contains one SHA-256 per named file,
without trusted-artifact patterns, alternative hashes or signature rules. No build
task generates checksums. The [local fixture](../audits/stage-1o.2c.3/README.md)
demonstrates all four outcomes through assemble without a verification flag.

| Input | Count |
|---|---:|
| Component versions | 398 |
| JARs including native tool packages | 170 |
| AARs | 91 |
| POMs including plugin markers and parents | 203 |
| Gradle module descriptors | 200 |
| Total pinned files | 665 |

This covers the Foojay settings marker and resolver, AGP and Compose plugin
markers and implementations, Kotlin compiler and plugin inputs, Compose,
AndroidX, application and test transitives, Android test engine, Lint and
AAPT2. Gradle can fetch a POM to discover a module descriptor and use only
the descriptor for resolution. The counts describe the checked files Gradle
recorded or required. They exclude unconsumed transport files.

## Trust review

The initial 655 entries came from an existing Windows Gradle home using
`--offline --no-configuration-cache --write-verification-metadata sha256`
with assembleDebug, testDebugUnitTest, lintDebug, assembleRelease and
assembleDebugAndroidTest. This was an explicit bootstrap in the existing
development environment. The bootstrap depended on previously cached code.

* The [accepted manifest](../audits/stage-1o.2c.2/artifacts.tsv) matched all
  247 coordinate/filename pairs by SHA-256, with zero changes or omissions.
  This includes the Foojay binary and Windows AAPT2.
* The retained Stage 1O.2C.2 isolated cache supplied matching bytes for
  another 397 files. These historical cache files lack the accepted manifest's
  review status. Nine of them were added after strict builds stopped on
  missing entries. Classpath resolution needed the Bouncy Castle BOM module,
  Guava JRE parent, two JUnit BOM modules and the Kotlin Gradle plugins BOM
  POM and module. Debug compilation needed the Guava Android parent, Kotlin
  tooling the coroutines BOM and Lint the Groovy BOM POM. Each fresh download
  matched the old copy before inclusion. These were missing metadata entries.
  No conflicting value was accepted.
* All 21 entries absent from the previous cache matched fresh HTTPS downloads
  from their assigned owners. They comprise profileinstaller 1.3.0 metadata,
  Android test engine, listener and protocol files, UTP work action, JUnit
  platform and OpenTest4J inputs, and Linux AAPT2. The Linux classifier was
  added manually after checking Google's published SHA-256 and hashing the
  downloaded JAR without executing it.
* Published SHA-256 sidecars confirmed 387 entries. The other 278 URLs
  returned 404. See [reproduction and test assertions](../audits/stage-1o.2c.3/README.md).
  These checks overlap the preceding groups. Same-repository responses can
  be compromised together. Publisher identity and independent signature
  validation remain unestablished. Treat initial pinning as trust on first
  use for previously unaudited inputs.

## Updating the baseline

1. Investigate every unexpected failure before executing new code. Record
   the exact coordinate, filename, owner, requesting path and intended change.
   Preserve failing reports. Treat a changed digest at an existing version
   as an incident until explained.
2. In an isolated review checkout, obtain the expected digest through a
   separately authenticated publisher channel where possible. Check signatures
   against independently verified fingerprints when available. Compare fresh
   downloads and accepted audit records. Document any residual trust decision.
3. Prefer adding reviewed exact entries manually. If generating candidates,
   use the bootstrap command only in a disposable, isolated environment with
   reviewed build logic. Generation can load plugins. Inspect the entire diff,
   including parents, markers, modules and native classifiers. Reject unrelated
   additions, alternate hashes, bypasses and metadata exclusions.
4. Review graph, repository and license changes. Run cold strict and offline
   builds, fixtures, graph comparison, device tests and supported host/IDE
   checks before owner acceptance. Keep approved changes together with their
   audit evidence.

## Regression evidence

The final Windows command used a second empty Gradle home, an empty project
cache and disabled build output caching. The earlier attempts with missing
metadata used separate paths. The final run took 9m 7s and executed all 106
actionable tasks. The local JDK and SDK were already installed. Debug and
release assembly succeeded. The JVM XML contained 334 passes, zero skips,
errors or failures. Debug Lint reported zero errors and 29 warnings.

The fresh cache matched all 644 files also found in the prior isolated home.
The [Stage 1J exporter](../audits/stage-1j/compare-graphs.gradle) produced
13 edge reports and eight artifact lists. All 21 file hashes matched the
[previous results](../audits/stage-1o.2c.2/graphs.tsv) byte for byte.
Only the graph export required disabling configuration caching. Running the
four build tasks offline with the same isolated caches succeeded in 1m 30s
and stored a configuration cache entry. The next offline invocation reused
it in 3s. Both offline runs used incremental outputs.

Windows exercised the native Windows AAPT2. Linux coverage is limited to the
Linux AAPT2 digest and shared Maven inputs. Linux execution and Android Studio
sync were untested. IDE source attachments, model requests and other platform
classifiers may require additional reviewed entries. Test sync from a clean
IDE profile with the pinned Gradle JDK and examine verification failures before
accepting any new file.

## Connected validation

The Windows API 37 emulator ran connectedDebugAndroidTest offline with the
regular Gradle home. The first run overlapped host builds. Two CatalogPlayback
waveform unlock tests (phosphor and amber) and ThemeAndroidTest.durableRapidChanges
reported timeouts. I stopped the stalled adaptive player recreation test.
Gradle reported failure after 20m 28s. Without concurrent compilation, the
second full attempt finished 182 tests (170 passed, 12 skipped), including
all three failures and the SC-10 method. It stalled again in
ThemeAndroidTest.adaptivePlayerKeepsCatalogOriginAndSingleAudioConnectionThroughRecreation.
I stopped the process after roughly three minutes in that method. Gradle
reported failure after 15m 24s. The [earlier stage](STAGE-1O.2C.1.md) also
recorded a stall in this test. A 54-test continuation omitted that method
and stalled in DiscoverPopularAndroidTest.loadsControlledHttpsPageAndRetainsItAcrossRecreationAndTabs.
I stopped that run after 2m 14s.

With emulator animation scales temporarily set to zero, the complementary 55
methods completed in 3m 31s (46 passed, nine skipped). Joining the 182 runner
outcomes with the 55 XML cases by class and method accounted for all 237
[historical tests](../audits/stage-1o.2b/android.tsv) exactly once. The sole
outcome change from 1O.2B was the passing SC-10 case. Resource load, emulator
timing and order remain possible contributors. No causal link to verification
was established.

The final unfiltered offline run started with all three system animation
scales at zero and completed in 12m 53s. The XML reported 237 tests, **216
passed, 21 skipped, zero failures and zero errors**. Comparison by class,
method and outcome matched the combined result, including SC-10. The tests
can change animation settings internally. I restored the original settings
after the run. The two recreation stalls and initial timeouts remain part
of the result.

## Findings

[SC-04](../audits/stage-1o.2b/README.md) gains enforced integrity checks for
covered resolutions. Publisher authentication and protection of the checkout,
local caches, transformed outputs, Wrapper, JDK and Android SDK remain separate
trust decisions. An attacker able to edit both pins and build logic can bypass
this control. SC-03 retains its patch. SC-05 retains repository isolation with
locking and host reproducibility open. SC-01/02 and SC-06 through SC-09 retain
their previous dispositions. SC-10 remains open.

Suggested commit message — `build(security): enforce SHA-256 dependency verification`.
