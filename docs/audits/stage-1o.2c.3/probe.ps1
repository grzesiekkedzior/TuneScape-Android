param([Parameter(Mandatory)][string]$Work)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
if (Test-Path $Work) { throw 'Use an unused fixture path.' }
$root = (New-Item -ItemType Directory -Path $Work).FullName
$utf8 = [Text.UTF8Encoding]::new($false)
function Write-Fixture($path, $value) {
    [IO.File]::WriteAllText("$root/$path", $value, $utf8)
}
New-Item -ItemType Directory "$root/gradle" | Out-Null
Write-Fixture 'settings.gradle' "rootProject.name = 'probe'"
Write-Fixture 'build.gradle' @'
plugins { id 'base' }
repositories { maven { url = uri('repo') } }
configurations { sample }
dependencies { sample 'fixture:sample:1' }
tasks.register('resolve', Sync) {
    from configurations.sample
    into layout.buildDirectory.dir('resolved')
}
assemble.dependsOn resolve
'@
$dir = 'repo/fixture/sample/1'
New-Item -ItemType Directory "$root/$dir" | Out-Null
$pom = '<project><modelVersion>4.0.0</modelVersion><groupId>fixture</groupId><artifactId>sample</artifactId><version>1</version></project>'
Write-Fixture "$dir/sample-1.pom" $pom
Write-Fixture "$dir/sample-1.jar" 'inert fixture'
$jarHash = (Get-FileHash "$root/$dir/sample-1.jar").Hash.ToLowerInvariant()
$pomHash = (Get-FileHash "$root/$dir/sample-1.pom").Hash.ToLowerInvariant()
$entry = "<artifact name='sample-1.jar'><sha256 value='$jarHash'/></artifact>"
function Check-Build($case, $expected, $artifact = $entry) {
    Write-Fixture 'gradle/verification-metadata.xml' @"
<verification-metadata>
  <configuration><verify-metadata>true</verify-metadata><verify-signatures>false</verify-signatures></configuration>
  <components><component group="fixture" name="sample" version="1">
    $artifact
    <artifact name="sample-1.pom"><sha256 value="$pomHash"/></artifact>
  </component></components>
</verification-metadata>
"@
    $log = & .\gradlew.bat -p $root --offline --console=plain assemble 2>&1 | Out-String
    $exitCode = $LASTEXITCODE
    Write-Fixture "$case.log" $log
    if (!$expected) {
        if ($exitCode -ne 0 -or (Get-FileHash "$root/build/resolved/sample-1.jar").Hash -ne $jarHash) { throw $log }
    } else {
        if (!$exitCode -or $log -notmatch 'Dependency verification failed' -or $log -notmatch $expected) {
            throw $log
        }
        $report = Get-ChildItem "$root/build/reports/dependency-verification" -Recurse -Filter '*.html' |
            Sort-Object LastWriteTime | Select-Object -Last 1
        $reason = if ($case -eq 'missing') { 'missing-checksums' } else { 'checksum-mismatch' }
        if ((Get-Content $report.FullName -Raw) -notmatch "target: #$reason") { throw $case }
    }
    "$case exit=$exitCode PASS"
}
Check-Build accepted ''
Write-Fixture "$dir/sample-1.jar" 'changed fixture'
Check-Build changed 'sample-1\.jar'
Write-Fixture "$dir/sample-1.jar" 'inert fixture'
Check-Build missing 'sample-1\.jar' ''
Write-Fixture "$dir/sample-1.pom" "$pom`n"
Check-Build metadata 'sample-1\.pom'
