param([Parameter(Mandatory)][string]$Before, [Parameter(Mandatory)][string]$After)
$ErrorActionPreference = 'Stop'
$baseline = Import-Csv "$PSScriptRoot/../stage-1o.2c.3/graphs.tsv" -Delimiter "`t"
if ($baseline.Count -ne 21) { throw 'Incomplete baseline' }
"report`tbeforeSHA256`tafterSHA256`taddedStrictEdges`tselectedModules"
foreach ($row in $baseline) {
    $file = $row.report
    $old = "$Before/$file"
    $new = "$After/$file"
    if ((Get-FileHash $old).Hash -cne $row.sha256) { throw "Baseline mismatch $file" }
    $hash = (Get-FileHash $new).Hash
    $count = 0
    $selected = [Collections.Generic.HashSet[string]]::new()
    if ($file.EndsWith('.txt')) {
        $edges = [Collections.Generic.Dictionary[string,int]]::new()
        foreach ($line in [IO.File]::ReadLines($old)) {
            if (!$line) { continue }
            if (!$edges.ContainsKey($line)) { $edges[$line] = 0 }
            $edges[$line]++
            [void]$selected.Add($line.Split("`t")[2])
        }
        foreach ($line in [IO.File]::ReadLines($new)) {
            if (!$line) { continue }
            if ($edges.ContainsKey($line) -and $edges[$line] -gt 0) {
                $edges[$line]--
                continue
            }
            $source, $request, $target = $line.Split("`t")
            $module, $version = $target -split ':(?=[^:]+$)'
            if ($source -cnotin @('root', "project ':app'") -or !$selected.Contains($target) -or
                $request -cne "${module}:{strictly $version}") { throw "Unexpected edge $file $line" }
            $count++
        }
        if ($edges.Values.Where({ $_ -gt 0 }).Count) { throw "Lost edges $file" }
        $configuration = [IO.Path]::GetFileNameWithoutExtension($file)
        $lock = 'app/gradle.lockfile'
        if ($configuration -eq 'rootBuildscript') {
            $lock = 'buildscript-gradle.lockfile'
            $configuration = 'classpath'
        } elseif ($configuration -eq 'appBuildscript') {
            $lock = 'app/buildscript-gradle.lockfile'
            $configuration = 'classpath'
        }
        $modules = [Collections.Generic.HashSet[string]]::new()
        $found = $false
        foreach ($entry in Get-Content "$PSScriptRoot/../../../$lock") {
            if ($entry.StartsWith('#')) { continue }
            $id, $names = $entry.Split('=')
            if ($configuration -cin ($names -split ',')) {
                $found = $true
                if ($id -ne 'empty') { [void]$modules.Add($id) }
            }
        }
        $external = [string[]]@($selected | Where-Object { $_ -cne "project ':app'" })
        if (!$found -or !$modules.SetEquals($external)) { throw "Lock mismatch $file" }
    } elseif ($hash -cne $row.sha256) { throw "Changed artifacts $file" }
    "$file`t$($row.sha256)`t$hash`t$count`t$($selected.Count)"
}
