# Stage 1O.2C.3 verification evidence

Run from the root with PowerShell 7, the pinned JDK, SDK and an available API 37 emulator.
Choose unused paths for the fixture, reports and both caches. The offline fixture
requires the Wrapper distribution in the regular home. Only the local repository
contains fixture data. The ordinary Gradle base plugin resolves inert text with a
JAR filename into a Sync task. No fixture goes on an execution classpath.
Each call uses the same GAV and runs assemble with the default verification mode.

```powershell
$audit = 'docs/audits/stage-1o.2c.3'
./gradlew.bat --offline connectedDebugAndroidTest
./$audit/probe.ps1 build/probe3final
$isolated = @('-g', "$pwd/build/final3home", '--project-cache-dir', 'build/final3project', '--no-build-cache', '--max-workers=3')
$tasks = 'assembleDebug','testDebugUnitTest','lintDebug','assembleRelease'
./gradlew.bat @isolated --no-configuration-cache -I docs/audits/stage-1j/compare-graphs.gradle "-DstageDir=$pwd/build/final3graphs" :app:compareStageGraphs @tasks --info
./gradlew.bat @isolated --offline @tasks
./gradlew.bat @isolated --offline @tasks
./$audit/compare.ps1 build/final3home build/final3graphs
./$audit/sidecars.ps1 | Tee-Object build/sidecars.tsv | Group-Object { ($_ -split "`t")[0] } | Select-Object Name,Count
```

| Fixture | Exit | Assertion |
|---|---:|---|
| accepted | 0 | Sync output matched the pinned JAR hash |
| changed | 1 | Dependency verification failed for sample-1.jar after byte substitution |
| missing | 1 | Gradle rejected sample-1.jar after removing its entry |
| metadata | 1 | Gradle rejected sample-1.pom after adding a newline |

[Probe](probe.ps1) retains logs and Gradle HTML reports within the fixture.
[Comparison](compare.ps1) checks the XML against each accepted coordinate and
filename, rehashes available original files and checks every report against
the previous after column. A missing cache file is listed separately since
Gradle can select different configurations across tasks and hosts.
The [current output digests](graphs.tsv) are the 21 report lines from that
comparison. The two Boolean columns in the console denote prior acceptance
and presence in the specified cache, respectively. Both isolated homes gave
247 true/true, 397 false/true and 21 false/false. The latter files include
instrumentation-only inputs resolved in the regular home and the Linux tool.
Use the retained previous home as the first argument to reproduce historical
cache comparisons where available. It is local evidence outside Git.

[Sidecars](sidecars.ps1) derives URLs from the repository ownership policy,
follows HTTPS redirects and checks SHA-256 text. Review every response other
than a match or 404. The stage run found 387 matches and 278 HTTP 404 responses
with no conflicts. To cross-check an entry without a previous copy, remove
the final .sha256 suffix from its URL, fetch the artifact over HTTPS to a
temporary file and compare Get-FileHash SHA256 to the exact XML entry.
Avoid loading the file. The URL and artifact share a trust boundary.

See [stage results](../../stages/STAGE-1O.2C.3.md) for counts, exceptions and
the bootstrap review.

## Device reproduction

The final unfiltered run used the same offline connected task above. On the
dedicated emulator record each original value with adb shell settings get
global for window_animation_scale, transition_animation_scale and
animator_duration_scale. Set each to zero with settings put global before
the run. Restore the values afterwards, using settings delete global for
an initially absent value. Read the TEST-*.xml testsuites attributes under
app/build/outputs/androidTest-results/connected/debug. Compare each testcase
by classname and name with the class and method columns of the 1O.2B inventory.
Map skipped elements to SKIP and failure or error elements to FAIL.

For partial-run diagnosis, preserve the active instrumentation process's
TestRunner log before terminating a stalled process. Count only finished
methods and retain assumption failures as skips. To repeat a subset, pass
`-Pandroid.testInstrumentationRunnerArguments.class=<selectors>` with
comma-separated fully qualified class#method values. The final XML supersedes
the split count for regression reporting.
