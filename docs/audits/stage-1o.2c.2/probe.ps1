$ErrorActionPreference = 'Stop'
$fixture = Join-Path (Get-Location) "build/repository-probe-$([guid]::NewGuid())"
$settings = Get-Content settings.gradle.kts -Raw
$blocks = [regex]::Matches($settings, '(?ms)^    repositories \{.*?^    \}')
if ($blocks.Count -ne 2) { throw 'Unexpected repository layout' }
New-Item $fixture -ItemType Directory | Out-Null
Set-Content "$fixture/settings.gradle.kts" 'include("plugins", "libraries")'
Add-Type -AssemblyName System.IO.Compression
foreach ($scope in 'plugins', 'libraries') {
    $project = "$fixture/$scope"
    New-Item $project -ItemType Directory | Out-Null
    $policy = $blocks[[int]($scope -eq 'libraries')].Value
    foreach ($repo in 'google', 'mavenCentral', 'gradlePluginPortal') {
        $policy = $policy.Replace("$repo()", "maven { url = uri(`"$repo`") }")
    }
    Set-Content "$project/build.gradle.kts" $policy
    Add-Content "$project/build.gradle.kts" @'
file("cases").readLines().forEachIndexed { index, line ->
    val (coordinate, expected) = line.split(" ")
    val probe = configurations.create("probe$index")
    dependencies.add(probe.name, coordinate)
    tasks.register("check$index") {
        doLast {
            val files = probe.incoming.artifactView { isLenient = true }.artifacts
            val resolved = files.artifactFiles.files.isNotEmpty()
            check(resolved == expected.toBoolean())
            if (!resolved) {
                check(files.failures.single() is org.gradle.internal.resolve.ModuleVersionNotFoundException)
            }
            println("PASS $coordinate resolved=$resolved")
        }
    }
}
tasks.register("probe") { dependsOn(tasks.matching { it.name.startsWith("check") }) }
'@
    function Case($group, $module, $repository, $allowed) {
        $folder = "$project/$repository/$($group.Replace('.', '/'))/$module/1"
        New-Item $folder -ItemType Directory -Force | Out-Null
        Set-Content "$folder/$module-1.pom" "<project><modelVersion>4.0.0</modelVersion><groupId>$group</groupId><artifactId>$module</artifactId><version>1</version></project>"
        [IO.Compression.ZipArchive]::new([IO.File]::Create("$folder/$module-1.jar"), 'Create').Dispose()
        Add-Content "$project/cases" "${group}:${module}:1 $allowed"
    }
    Case com.android.tools shadow mavenCentral $false
    Case androidx.core shadow mavenCentral $false
    Case com.androidfake spoof google $false
    Case androidxevil spoof google $false
    Case com.google.guava shadow google $false
    Case com.android.application marker google $true
    Case org.jetbrains.kotlin.plugin.compose marker mavenCentral $true
    Case org.gradle.toolchains other gradlePluginPortal $false
    Case org.gradle.toolchains foojay-resolver gradlePluginPortal ($scope -eq 'plugins')
    if ($scope -eq 'plugins') {
        Case org.gradle.toolchains.foojay-resolver-convention org.gradle.toolchains.foojay-resolver-convention.gradle.plugin mavenCentral $false
    }
}
& .\gradlew.bat --offline --no-configuration-cache -p $fixture probe
exit $LASTEXITCODE
