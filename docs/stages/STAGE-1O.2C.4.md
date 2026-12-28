# Stage 1O.2C.4 — Native Gradle dependency locking

**PASS WITH LIMITATIONS** pending owner review. Windows CLI enforcement
passed. Studio sync failed on unpinned sources. Linux remains untested.

The starting tree on feature/architecture-foundation was clean at bd2541f.
The Wrapper, Gradle properties, daemon criteria, repositories, exclusive
ownership, FAIL_ON_PROJECT_REPOS, catalog, application and SDK inputs,
licenses and signing configuration retain their accepted values. The changes
use Gradle public DSL. Stage 1L remains deferred.

## Policy and observed coverage

Strict mode applies to all named app configurations through lockAllConfigurations
and independently to the classpath in each buildscript block. Activation in
the first script phase is important because plugins resolve before the project
body. The root has no separate application graph. Plugin marker requests and
implementation artifacts visible on the final classpath participate in its
state. The app uses plugins supplied by the root.

| File | Observed state |
|---|---|
| [settings-plugins.lockfile](../../settings-plugins.lockfile) | Foojay marker and implementation, 2 modules |
| [settings-gradle.lockfile](../../settings-gradle.lockfile) | Gradle-managed local libs catalog import, empty |
| [buildscript-gradle.lockfile](../../buildscript-gradle.lockfile) | Root plugin graph including AGP and Compose, 114 modules |
| [app/buildscript-gradle.lockfile](../../app/buildscript-gradle.lockfile) | Empty app script classpath |
| [app/gradle.lockfile](../../app/gradle.lockfile) | 38 named configurations, 250 distinct module versions |

The five files contain 306 distinct group, name and version triples across
43 configuration states, including 19 empty states. Each triple occurs in
the accepted verification XML. [Per-configuration counts](../audits/stage-1o.2c.4/inventory.tsv)
include 1,721 module memberships. Empty state records zero external modules
and can still include local SDK files. Gradle manages the settings catalog
state separately. No claim of strict enforcement for remote catalog imports
is made. The project uses a local TOML catalog.

Coverage includes debug and release compile and runtime, debug JVM and
instrumentation classpaths, Kotlin compiler and compiler plugins, build tools,
Android Lint and variant checks, Compose mapping and the unified test platform.
Release JVM tests have no separate observed classpaths in this inventory.
The inventory task observed 39 resolvable app configurations. The optional
kotlinAbiValidationCompatClasspath requests kotlin-build-tools-impl 2.4.0,
absent from the accepted offline cache and pins. It has no generated state.
Normal use will encounter strict enforcement. The inventory skips graph
traversal for this one tool. Reassess it before enabling ABI validation.

Detached configurations live outside the project container. Plugin discovery
before final classpath assembly, dynamically created copies, internal Gradle
or Android tooling requests and IDE source/model requests have no general
lock guarantee. Only named states in the inventory are evidenced. A plugin
can resolve a separate graph or use files directly. The repository filters
and strict metadata and artifact verification still govern supported Maven
requests. They cannot by themselves prevent selection among trusted versions.
AAPT2 module selection and its native classifier bytes are distinct controls.
Local SDK files, transforms, JDK, Wrapper bootstrap, local code and caches
remain independent trust boundaries.

## Evidence and investigations

[Reproduction, fixture and reports](../audits/stage-1o.2c.4/README.md)
record the commands. Before editing, the exporter matched all 21 accepted
SHA-256 values. A subsequent resolvableConfigurations report threw
ConcurrentModificationException. The audit task snapshots names before
iteration instead. The initial offline representative build ran with the
write flag before activation. It produced only the built-in catalog state.
After activation the same tasks generated project locks. Using the default
settings path for both the catalog and plugin classpath kept only the catalog
entry. A strict graph export and the first isolated build both failed on
missing classpath state. Assigning the settings script its own lockFile and
writing via help produced both Foojay entries. The first connected command
then failed before instrumentation while serializing androidTestUtil without
lock state. Resolving this empty configuration, and then the remaining named
graphs after the optional ABI resolution failure, captured the device tooling.
The final strict inventory and graph export ran offline without write flags.

All 13 edge reports preserved every prior request and selection including
multiplicity. Twelve gained 972 strict root edges in total. The empty app
script report and all eight artifact lists retained identical hashes.
The exporter includes project IDs and existing strict constraints. A new
constraint can coincide with an existing request. Compare the multiset
before removing any constraints. The 665 accepted SHA-256 files including
metadata remain pinned. No verification entries were generated or added.

The local Maven fixture rejected a higher incompatible request and an
extra dependency even with valid hashes, rejected absent state and rejected
tampered bytes with a valid lock. It retained the original version as the
index changed and accepted a targeted update followed by an ordinary build.

## Windows validation

The second fresh Gradle home and project cache ran clean with output caching
disabled and the installed SDK and JDK. All 138 actionable tasks executed
in 6m 6s. This cold run preceded the additional inventory and device states.
The final set ran with the same isolated home and project cache offline,
including debug and release assembly, testDebugUnitTest, lintDebug and
assembleDebugAndroidTest. It stored the configuration cache in 3m 54s and
reused it in 6s. The offline runs shared incremental outputs. XML reports
show 334 JVM passes with no skips or failures and 29 Lint warnings with
zero errors. The local sandbox initially denied access to the Wrapper
distribution lock and ADB server. Validation used normal host access.

After connected validation a third empty home and project cache exercised
the final state online with --no-build-cache, --max-workers=3 and
--rerun-tasks for the five host tasks. All 137 actionable tasks executed
in 5m 58s. The JVM and Lint counts matched. Hash comparisons across normal
commands, including offline reuse, the device run, Studio and this final
build, found zero changes to any lockfile or verification metadata.
The compiler reported existing deprecated APIs and the Android test runner
reported a protobuf Unsafe deprecation.

The full offline connectedDebugAndroidTest retry succeeded in 17m 39s
on the Windows API 37 emulator. The unfiltered XML contains 237 cases,
216 passes, 21 skips and zero failures or errors. Class and method comparison
with Stage 1O.2B found only the known SC-10 failure now passing, matching
the outcome reported in Stage 1O.2C.3. All three emulator animation scales
started at zero for the run. The original 1.0, 1.0 and absent values were
restored and checked before stopping the emulator. Some host validation
overlapped the run. Preserve the earlier waveform timeouts, recreation
stalls and SC-10 timing risk. No methods were filtered or rerun separately.

Android Studio sync reached the root plugin source request and failed
strict verification. The HTML report contained 216 missing-checksum rows
for [107 distinct source archives](../audits/stage-1o.2c.4/studio.tsv)
and zero mismatches. The list records requests only. Review provenance
under Stage 1O.2C.3 before accepting any new bytes. The earlier stage did
not exercise sync. A full model import remains unverified. No WSL
distribution was installed and Linux execution was unavailable.

## Maintenance

1. Work from a clean disposable checkout with a recorded HEAD. Reproduce
   the existing strict graphs and save their hashes before changing anything.
   Identify intended modules, versions, owners, variants and licensing impact.
   Review transitive, plugin and native inputs as well as direct requests.
2. Follow [Stage 1O.2C.3 trust review](STAGE-1O.2C.3.md#updating-the-baseline)
   for each new file before consuming it. Preserve failure reports and
   investigate any different digest for an existing file. Keep verification
   strict throughout. Review the catalog, scripts, metadata and locks together.
3. For an approved single change prefer the targeted command below. Use
   full writes only for initial state, newly exercised graphs or a reviewed
   complete refresh. Supply all relevant tasks because partial resolution
   can leave old states untouched. Use a reviewed populated cache offline,
   or remove offline mode for a controlled download after trust review.
   Use only the appropriate command in this example.

```powershell
$review = @('--offline','--no-configuration-cache','-I','docs/audits/stage-1o.2c.4/inventory.gradle',
    'assembleDebug','testDebugUnitTest','lintDebug','assembleRelease','assembleDebugAndroidTest',':app:inventoryLocks')
./gradlew.bat @review --update-locks 'group:module'
./gradlew.bat @review --write-locks
```

4. Inspect all five files, including untracked files and empty entries.
   Reject unexpected removals, unrelated movement or unexplained constraint
   changes. Restore a clean review checkout and investigate before retrying.
   Compare all graphs and artifact hashes, account for every intentional
   difference, rerun the local probes, isolated build, offline reuse, device,
   IDE and supported host checks. Require owner acceptance before committing.

## Security findings

SC-05 now has version enforcement for the named graphs in addition to
repository isolation. Detached inputs, IDE coverage and host reproducibility
remain open. SC-04 retains strict integrity enforcement and the prior
initial trust limitation, with a confirmed source attachment gap. SC-03
retains its patch. SC-01/02 and SC-06 through SC-09 retain the
[existing dispositions](../audits/stage-1o.2b/README.md). SC-10 remains
open. Locking does not establish publisher identity or reproducible binaries.
