param([Parameter(Mandatory)][string]$Report)
$ErrorActionPreference='Stop'
[xml]$baseline=git show 43fa65efe1cc06d653801345d94b19e991b351b8:gradle/verification-metadata.xml | Out-String
$lines=gc "$Report/*.html"
$entries=for($i=0;$i -lt $lines.Count;$i++){
    if($lines[$i] -match "From repository '([^']+)'.*href=\x22file:/(.+?)\x22>([^<]+)<"){
        $repo,$path,$file=$Matches[1..3]
        $gav=($lines[$i-1] -split '[<>]')[2]
        $g,$a,$v=$gav.Split(':')
        # Accept only original, local Gradle cache entries from a Studio report.
        $root = Join-Path $env:USERPROFILE '.gradle/caches/modules-2/files-2.1'
        $directory = Join-Path $root "$g/$a/$v"
        if ($gav -cnotmatch '^[\w.-]+:[\w.-]+:[\w.+-]+$' -or
            $gav.Split(':') -contains '..' -or $file -cnotmatch '^[\w.-]+-(sources|javadoc)\.jar$' -or
            $path -cnotmatch '/[0-9a-f]{1,40}/[^/]+$' -or
            [IO.Path]::GetFullPath((Split-Path (Split-Path $path) -Parent)) -ne [IO.Path]::GetFullPath($directory)) {
            throw "Unexpected report path for $gav"
        }
        $owner='MavenRepo'
        $base='https://repo.maven.apache.org/maven2'
        if($g -match '^(androidx|com\.android)(\.|$)'){
            $owner='Google'
            $base='https://dl.google.com/dl/android/maven2'
        }elseif($gav -eq 'org.gradle.toolchains:foojay-resolver:1.0.0'){
            $owner='Gradle Central Plugin Repository'
            $base='https://plugins.gradle.org/m2'
        }
        if($owner -cne $repo -or (Split-Path $path -Leaf) -cne $file){throw $path}
        $relative=$file
        $module=Get-ChildItem -LiteralPath $directory -Filter '*.module' -Recurse
        if($module){
            $pin=$baseline.SelectSingleNode("//*[local-name()='component' and @group='$g' and @name='$a' and @version='$v']/*[@name='$($module.Name)']")
            if($pin -and (Get-FileHash $module).Hash -eq $pin.sha256.value){
                $files=(gc $module -Raw | ConvertFrom-Json).variants.files | where name -eq $file
                if($files){
                    $relative=@($files.url | sort -Unique)
                    if($relative.Count -ne 1 -or $relative[0] -cnotmatch '^[\w.\-]+\.jar$' -or ($files.sha256 | where {$_ -ne (Get-FileHash $path).Hash})){throw $file}
                    $relative=$relative[0]
                }
            }
        }
        [pscustomobject]@{repository=$repo;component=$gav;file=$file;path=$path;url="$base/$($g.Replace('.','/'))/$a/$v/$relative"}
    }
}
if(!$entries -or $entries.Count -ne ($lines -match 'From repository').Count -or $entries.Count -ne ($lines -match 'target: #missing-checksums').Count){throw "Check report $($entries.Count)"}
$entries | group path | ForEach-Object -Parallel {
    $ErrorActionPreference='Stop'
    $row=$_.Group[0]
    $url=$row.url
    $digest=(Get-FileHash $row.path).Hash.ToLowerInvariant()
    $tmp=New-TemporaryFile
    try {
        $opts=@('-fsSL','--proto','=https','--max-time','60','--retry','1')
        $end=curl.exe @opts -o $tmp -w '%{url_effective}' $url
        if($LASTEXITCODE -or (Get-FileHash $tmp).Hash.ToLowerInvariant() -cne $digest){throw $url}
        $side=curl.exe @opts "$url.sha256" 2>$null
        if($LASTEXITCODE){
            $legacy=curl.exe @opts "$url.sha1" 2>$null
            $side='fresh-only'
            if(!$LASTEXITCODE){
                $sha1=($legacy -split '\s+')[0]
                if($sha1 -ne (Get-FileHash $row.path -Algorithm SHA1).Hash){throw $url}
                $side="sha1 $sha1"
            }
        }elseif($side -eq $digest){
            $side='sha256'
        }else{throw $url}
        $zip=[IO.Compression.ZipFile]::OpenRead($tmp)
        try {
            $code=@($zip.Entries | where FullName -match '\.(java|kt|groovy|scala|html)$').Count
            $binary=@($zip.Entries | where FullName -match '\.(class|jar|exe|so|dll|aar)$').Count
        }finally{$zip.Dispose()}
        "$($row.repository)`t$($row.component)`t$($row.file)`t$($_.Count)`t$digest`t$side`t$code`t$binary`t$url`t$(([uri]$end).Host)"
    }finally{Remove-Item -LiteralPath $tmp.FullName}
} -ThrottleLimit 4 | Sort-Object

