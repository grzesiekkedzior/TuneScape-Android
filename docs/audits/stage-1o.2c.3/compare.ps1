param([Parameter(Mandatory)][string]$GradleHome, [string]$Graphs)
$ErrorActionPreference = 'Stop'
$previous = "$PSScriptRoot/../stage-1o.2c.2"
$accepted = @{}
foreach ($row in Import-Csv "$previous/artifacts.tsv" -Delimiter "`t") {
    $accepted["$($row.coordinate)/$($row.file)"] = $row.accepted
}
$xml = [xml](Get-Content -Raw gradle/verification-metadata.xml)
$components = $xml.'verification-metadata'.components.component
$cache = @{}
foreach ($file in Get-ChildItem "$GradleHome/caches/modules-2/files-2.1" -File -Recurse) {
    $version = $file.Directory.Parent
    $key = "$($version.Parent.Parent.Name):$($version.Parent.Name):$($version.Name)/$($file.Name)"
    $cache[$key] += @($file)
}
$records = foreach ($component in $components) {
    $coordinate = "$($component.group):$($component.name):$($component.version)"
    foreach ($artifact in $component.artifact) {
        $key = "$coordinate/$($artifact.name)"
        $hash = $artifact.sha256.value
        if ($hash -cnotmatch '^[a-f0-9]{64}$' -or $artifact.sha256.'also-trust') { throw $key }
        $prior = $accepted.ContainsKey($key)
        if ($prior -and $accepted[$key] -ne $hash) { throw $key }
        $accepted.Remove($key)
        $files = $cache[$key]
        foreach ($file in $files) {
            if ((Get-FileHash -LiteralPath $file.FullName).Hash -ne $hash) { throw $key }
        }
        [pscustomobject]@{ coordinate=$coordinate; file=$artifact.name; accepted=$prior; cached=$cache.ContainsKey($key) }
    }
}
if ($accepted.Count) { throw ($accepted.Keys -join ', ') }
$records | Group-Object accepted,cached | Select-Object Name,Count
$records | Where-Object { !$_.cached } | ForEach-Object { "$($_.coordinate)/$($_.file)" }
if ($Graphs) {
    foreach ($row in Import-Csv "$previous/graphs.tsv" -Delimiter "`t") {
        $hash = (Get-FileHash "$Graphs/$($row.report)").Hash
        if ($row.after -ne $hash) { throw $row.report }
        "$($row.report)`t$hash"
    }
}
