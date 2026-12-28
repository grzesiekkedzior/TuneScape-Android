# PowerShell 7. Run from the repository root.
$xml = [xml](Get-Content -Raw gradle/verification-metadata.xml)
$urls = foreach ($component in $xml.'verification-metadata'.components.component) {
    $base = switch -Regex ($component.group) {
        '^(androidx|com\.android)(\.|$)' { 'https://dl.google.com/dl/android/maven2' }
        '^org\.gradle\.toolchains(\.|$)' { 'https://plugins.gradle.org/m2' }
        default { 'https://repo.maven.apache.org/maven2' }
    }
    $group = $component.group.Replace('.', '/')
    foreach ($artifact in $component.artifact) {
        $url = "$base/$group/$($component.name)/$($component.version)/$($artifact.name).sha256"
        [pscustomobject]@{ url=$url; sha256=$artifact.sha256.value }
    }
}
$urls | ForEach-Object -Parallel {
    $url = $_.url
    $digest = curl.exe -sL --proto '=https' --max-time 25 -w '%{http_code}' $url | Out-String
    $status = $digest.Trim()[-3..-1] -join ''
    if ($status -eq '200') {
        $status = if ($digest.StartsWith($_.sha256, [StringComparison]::OrdinalIgnoreCase)) { 'match' } else { 'review' }
    }
    "$status`t$url"
} -ThrottleLimit 5 | Sort-Object
