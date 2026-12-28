# Run in PowerShell 7 from the repository root with the Studio cache available.
param(
    [string]$GradleHome = "$env:USERPROFILE/.gradle",
    [string]$Graphs = 'build/graphs5afinal'
)
$ErrorActionPreference = 'Stop'
$baseline = '43fa65efe1cc06d653801345d94b19e991b351b8'
$oldLock = git show "${baseline}:app/gradle.lockfile"
$lock = Get-Content app/gradle.lockfile
$runtime = @($lock -match '(^|[=,])debugRuntimeClasspath(,|$)')
$copy = @($lock -match '(^|[=,])debugRuntimeClasspathCopy(,|$)')
if ($runtime.Count -ne 131 -or (Compare-Object $runtime $copy -CaseSensitive) -or
    (Compare-Object $oldLock ($lock -creplace ',debugRuntimeClasspathCopy(?=,|$)', '') -CaseSensitive -SyncWindow 0)) {
    throw 'Unexpected app lock delta'
}
$base = Get-Content "$PSScriptRoot/baseline.txt"
$final = Get-Content "$PSScriptRoot/final.txt"
foreach ($entry in $final) {
    $expected, $relative = $entry -split '  '
    if ((Get-FileHash $relative).Hash -cne $expected) { throw $relative }
    if ($relative -notin 'gradle\verification-metadata.xml','app\gradle.lockfile' -and $entry -notin $base) {
        throw "Changed lock $relative"
    }
}

function Read-Pins([xml]$Document) {
    $pins = @{}
    foreach ($component in $Document.'verification-metadata'.components.component) {
        $id = "$($component.group):$($component.name):$($component.version)"
        foreach ($artifact in $component.artifact) {
            $pins.Add("$id/$($artifact.name)", $artifact.sha256.value)
        }
    }
    return $pins
}

$pins = Read-Pins (Get-Content gradle/verification-metadata.xml -Raw)
$original = Read-Pins (git show "${baseline}:gradle/verification-metadata.xml" | Out-String)
if ($original.Count -ne 665 -or $pins.Count -ne 923) { throw 'Unexpected pin count' }
foreach ($key in $original.Keys) {
    if ($pins[$key] -cne $original[$key]) { throw $key }
    $pins.Remove($key)
}

$cache = "$GradleHome/caches/modules-2/files-2.1"
$rows = @(Import-Csv "$PSScriptRoot/sources.tsv" -Delimiter "`t")
$rows += Import-Csv "$PSScriptRoot/additional.tsv" -Delimiter "`t"
$rows += Import-Csv "$PSScriptRoot/gradle-source.tsv" -Delimiter "`t" -Header component,file,occurrences,sha256,url,decision
foreach ($row in $rows) {
    $key = "$($row.component)/$($row.file)"
    if ($pins[$key] -cne $row.sha256) { throw $key }
    $pins.Remove($key)
    $path = $row.component.Replace(':','/')
    $cached = @(Get-ChildItem "$cache/$path/*/$($row.file)" -File)
    if ($cached.Count -ne 1 -or (Get-FileHash $cached[0]).Hash -ne $row.sha256) { throw $key }
}
if ($pins.Count) { throw 'Unreviewed pin' }

$accepted = Import-Csv "$PSScriptRoot/../stage-1o.2c.4/graphs.tsv" -Delimiter "`t"
if ($accepted.Count -ne 21) { throw 'Incomplete baseline' }
foreach ($row in $accepted) {
    if ((Get-FileHash "$Graphs/$($row.report)").Hash -cne $row.afterSHA256) { throw $row.report }
}
'PASS: exact lock delta, six working files, original pins, reviewed cache and 21 reports'

