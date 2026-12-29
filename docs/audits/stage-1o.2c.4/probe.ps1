param([Parameter(Mandatory)][string]$Work)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
if (Test-Path $Work) { throw 'Choose an unused directory' }
$root = (mkdir $Work).FullName
mkdir "$root/gradle" | Out-Null
function Put($path, $value) {
    [IO.File]::WriteAllText("$root/$path", $value)
}
Put 'settings.gradle' "rootProject.name = 'probe'"
Put 'build.gradle' @'
plugins { id 'base' }
repositories { maven { url = uri('repo') } }
dependencyLocking {
    lockAllConfigurations()
    lockMode = LockMode.STRICT
}
configurations { sample }
dependencies {
    sample "fixture:item:${findProperty('request') ?: '1.+'}"
    if (project.hasProperty('extraItem')) sample 'fixture:extra:1'
}
tasks.register('resolve', Sync) {
    from configurations.sample
    into layout.buildDirectory.dir('resolved')
}
assemble.dependsOn resolve
if (project.hasProperty('inspectDetached')) {
    def detached = configurations.detachedConfiguration(dependencies.create('fixture:item:1.1'))
    tasks.register('inspectDetachedGraph', Sync) {
        from detached
        into layout.buildDirectory.dir('detached')
    }
    assemble.dependsOn inspectDetachedGraph
}
'@
function Publish($name, $version) {
    $dir = "repo/fixture/$name/$version"
    New-Item -ItemType Directory "$root/$dir" | Out-Null
    Put "$dir/$name-$version.jar" "inert $name $version"
    Put "$dir/$name-$version.pom" "<project><modelVersion>4.0.0</modelVersion><groupId>fixture</groupId><artifactId>$name</artifactId><version>$version</version></project>"
    $pins = foreach ($file in (ls "$root/$dir")) {
        $hash = (Get-FileHash $file.FullName).Hash.ToLowerInvariant()
        "<artifact name='$($file.Name)'><sha256 value='$hash'/></artifact>"
    }
    "<component group='fixture' name='$name' version='$version'>$($pins -join '')</component>"
}
$components = @(Publish item '1.0'; Publish item '1.1'; Publish extra '1')
Put 'gradle/verification-metadata.xml' "<verification-metadata><configuration><verify-metadata>true</verify-metadata><verify-signatures>false</verify-signatures></configuration><components>$components</components></verification-metadata>"
function Probe($case, $expected, [string[]]$options = @()) {
    $log = & ./gradlew.bat -g "$root/home" -p $root --offline --console=plain assemble @options 2>&1 | Out-String
    $code = $LASTEXITCODE
    Put "$case.log" $log
    if ($expected -like '1.*') {
        $files = @(ls "$root/build/resolved")
        if ($code -or $files.Count -ne 1 -or $files[0].Name -ne "item-$expected.jar" -or
            (gc "$root/gradle.lockfile" -Raw) -notmatch "fixture:item:$([regex]::Escape($expected))=sample") { throw $log }
    } elseif (!$code -or $log -notmatch $expected) { throw $log }
    "$case exit=$code PASS"
}
function Index($versions) {
    Put 'repo/fixture/item/maven-metadata.xml' "<metadata><groupId>fixture</groupId><artifactId>item</artifactId><versioning><versions>$versions</versions></versioning></metadata>"
}
Index '<version>1.0</version>'
Probe initial '1.0' '--write-locks'
Probe matching '1.0'
Index '<version>1.0</version><version>1.1</version>'
Probe newer '1.0'
Probe detached '1.0' '-PinspectDetached'
if (!(Test-Path "$root/build/detached/item-1.1.jar")) { throw 'Unexpected detached result' }
Probe incompatible 'strictly 1\.0' '-Prequest=1.1'
Probe additional 'fixture:extra:1.*not part of the dependency lock state' '-PextraItem'
Rename-Item "$root/gradle.lockfile" 'saved'
Probe missing 'does not have lock state|no lock state|lock state.*not.*found'
Rename-Item "$root/saved" 'gradle.lockfile'
Put 'repo/fixture/item/1.0/item-1.0.jar' 'tampered'
Probe integrity 'Dependency verification failed'
Put 'repo/fixture/item/1.0/item-1.0.jar' 'inert item 1.0'
Probe targeted '1.1' @('--update-locks', 'fixture:item')
Probe updated '1.1'
