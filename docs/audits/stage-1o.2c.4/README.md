# Stage 1O.2C.4 audit reproduction

Use PowerShell 7 from the repository root. Start in a clean checkout of
bd2541f with the accepted SDK and JDK. Keep the reports outside any directory
a later clean will remove. Export once before applying this stage and again
after applying the scripts and five lockfiles, with no lock-writing flags.

```powershell
$audit = 'docs/audits/stage-1o.2c.4'
$export = @('--offline','--no-configuration-cache','-I','docs/audits/stage-1j/compare-graphs.gradle')
./gradlew.bat @export "-DstageDir=$pwd/build/before4" :app:compareStageGraphs
# Apply the stage here.
./gradlew.bat @export "-DstageDir=$pwd/build/strict4" :app:compareStageGraphs -I "$audit/inventory.gradle" :app:inventoryLocks
./$audit/compare.ps1 build/before4 build/strict4
./$audit/probe.ps1 build/new-fixture
```

[Graph results](graphs.tsv) use the historical exporter and check all input
hashes against Stage 1O.2C.3. The comparison consumes matching rows with
multiplicity. Only additional root strict constraints for an already selected
coordinate at that exact version may remain. It rejects missing edges and
requires identical artifact report hashes, including filenames and digests.
Each report also requires an exact match between its external selections
and its named lock entry, including the empty app script state. Three
test reports also select the local app project, which has no Maven version.
The [inventory](inventory.tsv) counts external
modules by splitting each generated line at the equals sign and counting the
left side once for each comma-separated name, with zero for empty states.
Compare RESOLVABLE rows with the app project rows. The audit task takes a
snapshot of public configuration names and checks unresolved edges. It uses
graph resolution only. It needs configuration caching disabled because it
inspects live project objects. Its single omitted resolution remains strict
in the real build. See the [stage report](../../stages/STAGE-1O.2C.4.md).

## Isolated local Maven tests

Use an unused directory. The pinned Wrapper may download its distribution
into the new home. All fixture dependency resolution is offline, in a separate
project with a file repository, isolated caches and six precomputed SHA-256
entries for inert JAR and POM files. Only the fixture requests a dynamic
version. Publishing here means changing the local Maven version index.
Sync materializes the selection on assemble. Each test saves a log, checks
the exit code and requires the expected diagnostic or exact output filename
and lock entry. No fixture code is loaded.

| Case | Exit | Assertion observed |
|---|---:|---|
| initial | 0 | Explicit write selects 1.0 |
| matching | 0 | Ordinary assemble selects 1.0 |
| newer | 0 | Index also advertises 1.1, still selects 1.0 |
| detached | 0 | Named sample retains 1.0 while a detached graph selects verified 1.1 |
| incompatible | 1 | Verified 1.1 conflicts with strict 1.0 |
| additional | 1 | Verified extra:1 absent from lock state |
| missing | 1 | No lock state in strict mode |
| integrity | 1 | Matching coordinate, changed JAR fails verification |
| targeted | 0 | Restored bytes and --update-locks fixture:item select 1.1 |
| updated | 0 | Ordinary assemble retains 1.1 |

During fixture development two initial resolutions failed. The first lacked
the Maven version index and the second used PowerShell numeric conversion
that shortened 1.0 to 1. The next successful resolution exposed the same
conversion in the assertion. Explicit strings and the local index fixed these
setup errors. The complete nine-case run passed in a fresh directory.
Adding the detached control and repeating in another unused directory
passed all ten checks. The detached graph explicitly requests the higher
verified version. Its output illustrates the boundary of lockAllConfigurations.

## Windows regression

```powershell
$tasks = 'assembleDebug','testDebugUnitTest','lintDebug','assembleRelease','assembleDebugAndroidTest'
$isolated = @('-g',"$pwd/build/newHome",'--project-cache-dir','build/newProject','--no-build-cache','--max-workers=3')
$before = Get-FileHash *lockfile,app/*lockfile,gradle/verification-metadata.xml
./gradlew.bat @isolated clean @tasks
./gradlew.bat @isolated --offline --configuration-cache @tasks
./gradlew.bat @isolated --offline --configuration-cache @tasks
./gradlew.bat --offline connectedDebugAndroidTest
./gradlew.bat -g "$pwd/build/anotherHome" --project-cache-dir build/anotherProject --no-build-cache --max-workers=3 --rerun-tasks @tasks
$after = Get-FileHash *lockfile,app/*lockfile,gradle/verification-metadata.xml
Compare-Object $before $after -Property Path,Hash
```

Use unused cache directories. Check every exit code. For emulator scales and
XML outcome comparison follow the [device procedure](../stage-1o.2c.3/README.md#device-reproduction).
The connected task needs the device inputs available in the regular home.
Use the final stage report for the exact run order and limitations.
