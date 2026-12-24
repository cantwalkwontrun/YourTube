# Run with PowerShell 7 on this Windows account.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command java).Source)
$bt = "$env:ANDROID_HOME\build-tools\35.0.0"
$key = "$env:LOCALAPPDATA\YourTube\release.jks"
$pw = "$env:LOCALAPPDATA\YourTube\release.dpapi"
# Public SHA-256 certificate fingerprint of the installed player1 release.
$fingerprint = '205cf031729a9d5598ce25321c966e90ff545c645ffdcd71238e5d0259f190a2'
if (!(Test-Path -LiteralPath $key -PathType Leaf) -or !(Test-Path -LiteralPath $pw -PathType Leaf)) {
    throw 'Restore the existing YourTube signing key and DPAPI file before updating.'
}
$gradle = Get-Content smarttubetv/build.gradle -Raw
if ($gradle -notmatch '(?m)^\s*versionName\s+"([\w.-]+)"') { throw 'Missing YourTube versionName' }
$version = $Matches[1]
if ($gradle -notmatch '(?m)^\s*versionCode\s+(\d+)\s*$') { throw 'Missing YourTube versionCode' }
$code = $Matches[1]
$release = Join-Path $PWD 'releases'
$stage = New-Item -ItemType Directory -Path "$release/.stage-$([guid]::NewGuid())" -Force
$abis = [ordered]@{armv7='armeabi-v7a'; arm64='arm64-v8a'}
$files = foreach ($target in 'tv','mobile') {
    $mobile = $target -eq 'mobile'
    [string[]]$options = if ($mobile) { @('-PyourtubeMobile') } else { @() }
    $folder = if ($mobile) { 'mobile/' } else { '' }
    $prefix = if ($mobile) { 'YourTubeMobile' } else { 'YourTube' }
    $public = if ($mobile) { 'YourTube-Mobile' } else { 'YourTube' }
& .\gradlew.bat @options --offline --console plain --max-workers=4 :smarttubetv:assembleStstableRelease *> build-yourtube.log
Get-Content build-yourtube.log -Tail 14 | Out-Host
if ($LASTEXITCODE) { throw 'Gradle failed. See build-yourtube.log' }

$unsigned = Join-Path $PWD "smarttubetv/build/${folder}outputs/apk/ststable/release"
$metadata = Get-Content "$unsigned/output-metadata.json" -Raw | ConvertFrom-Json
if ($metadata.variantName -cne 'ststableRelease' -or $metadata.applicationId -cne "app.yourtube.$target" -or $metadata.elements.Count -ne 2) {
    throw 'Unexpected Gradle outputs'
}
foreach ($arch in $abis.Keys) {
    $abi = $abis[$arch]
    $name = "${prefix}_stable_${version}_$abi.apk"
    $entries = @($metadata.elements | Where-Object {
        $_.outputFile -ceq $name -and $_.versionName -ceq $version -and $_.versionCode -eq $code -and
        $_.filters.Count -eq 1 -and $_.filters[0].filterType -ceq 'ABI' -and $_.filters[0].value -ceq $abi
    })
    if ($entries.Count -ne 1) { throw "Unexpected $abi output metadata" }
    $leaf = "$public-$arch.apk"
    [pscustomobject]@{
        Target = $target
        Abi = $abi
        Source = Join-Path $unsigned $name
        Staged = Join-Path $stage.FullName $leaf
        Destination = Join-Path $release $leaf
        Backup = Join-Path $stage.FullName "$leaf.bak"
    }
}
}
if ($files.Count -ne 4) {throw "Expected four APKs"}
try {
    $env:YOURTUBE_SIGNING_PASS = [Net.NetworkCredential]::new('', (Get-Content $pw | ConvertTo-SecureString)).Password
    foreach ($file in $files) {
        & "$bt\apksigner.bat" sign --v4-signing-enabled false --ks $key --ks-key-alias yourtube --ks-pass env:YOURTUBE_SIGNING_PASS --out $file.Staged $file.Source
        if ($LASTEXITCODE) { throw "Signing failed for $($file.Abi)" }
    }
} finally {
    Remove-Item Env:YOURTUBE_SIGNING_PASS -ErrorAction SilentlyContinue
}
foreach ($file in $files) {
    $cert = & "$bt\apksigner.bat" verify --print-certs $file.Staged
    if ($LASTEXITCODE) { throw "Invalid signature for $($file.Abi)" }
    $digests = @($cert | Where-Object { $_ -match '^Signer #\d+ certificate SHA-256 digest:' })
    if ($digests.Count -ne 1 -or $digests[0] -ne "Signer #1 certificate SHA-256 digest: $fingerprint") {
        throw "Unexpected signing certificate for $($file.Abi)"
    }
    # Check the actual packaged DEX, not just the patched Java in the build tree.
    $archive = [IO.Compression.ZipFile]::OpenRead($file.Staged)
    try {
        $foundClient = $false
        foreach ($entry in $archive.Entries) {
            if ($entry.FullName -notmatch '^classes[0-9]*\.dex$') { continue }
            $reader = [IO.StreamReader]::new($entry.Open(), [Text.Encoding]::ASCII, $false)
            try { $dex = $reader.ReadToEnd() } finally { $reader.Dispose() }
            if ($dex.Contains('configureToIgnoreCertificate') -or $dex.Contains('Ignore Ssl Certificate')) {
                throw 'Legacy certificate bypass detected in compiled client'
            }
            if ($dex.Contains('Lcom/liskovsoft/sharedutils/okhttp/OkHttpCommons;')) { $foundClient = $true }
            $dex = $null
        }
        if (!$foundClient) { throw 'Expected HTTP client not found. Review the library update before signing off.' }
    } finally {
        $archive.Dispose()
    }
    $info = & "$bt\aapt.exe" dump badging $file.Staged
    $launcher = if ($file.Target -eq "tv") {"^leanback-launchable-activity:"} else {"^launchable-activity:"}
    $expected = "package: name='app.yourtube.$($file.Target)' versionCode='$code' versionName='$version'"
    if ($LASTEXITCODE -or !($info -cmatch ('^' + [regex]::Escape($expected))) -or
            $info -cnotcontains "application-label:'YourTube'" -or $info -cnotcontains "native-code: '$($file.Abi)'" -or
            !($info -match $launcher) -or ($info -match '^application-debuggable')) {
        throw "APK metadata mismatch for $($file.Abi)"
    }
    $info | Select-String "^package:|^application-label:|^leanback-launchable-activity:|^native-code:"
}

$sums = foreach ($file in $files) {
    $hash = (Get-FileHash -Algorithm SHA256 -LiteralPath $file.Staged).Hash.ToLowerInvariant()
    "$hash  $([IO.Path]::GetFileName($file.Destination))"
}
$sums | Set-Content "$($stage.FullName)/SHA256SUMS.txt" -Encoding ascii
$files += [pscustomobject]@{
    Staged = Join-Path $stage.FullName 'SHA256SUMS.txt'
    Destination = Join-Path $release 'SHA256SUMS.txt'
    Backup = Join-Path $stage.FullName 'SHA256SUMS.txt.bak'
}
$published = @()
try {
    foreach ($file in $files) {
        if ([IO.File]::Exists($file.Destination)) {
            [IO.File]::Replace($file.Staged, $file.Destination, $file.Backup)
        } else {
            [IO.File]::Move($file.Staged, $file.Destination)
        }
        $published += $file
    }
} catch {
    foreach ($file in $published) {
        [IO.File]::Move($file.Destination, $file.Staged)
        if ([IO.File]::Exists($file.Backup)) { [IO.File]::Move($file.Backup, $file.Destination) }
    }
    throw
}
foreach ($file in $files) { [IO.File]::Delete($file.Backup) }
[IO.Directory]::Delete($stage.FullName)
$out = $files.Destination
Get-Content "$release/SHA256SUMS.txt"
