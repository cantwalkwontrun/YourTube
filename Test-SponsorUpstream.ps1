# Run before a release. Inspect any changed sources before explicitly renewing the baseline.
[CmdletBinding()]
param([switch]$RenewBaseline)
$ErrorActionPreference = 'Stop'
$baseline = Join-Path $PSScriptRoot 'sponsor-upstream.json'
$files = @(
    'SponsorBlock/master/config.json.example',
    'SponsorBlock/master/src/config.ts',
    'SponsorBlock/master/src/utils/skipRule.type.ts',
    'SponsorBlockServer/master/src/routes/getSkipSegments.ts',
    'SponsorBlockServer/master/src/routes/getSkipSegmentsByHash.ts',
    'SponsorBlockServer/master/src/routes/postSkipSegments.ts'
)
$hashes = [ordered]@{}
$sha = [Security.Cryptography.SHA256]::Create()
try {
    foreach ($file in $files) {
        $response = Invoke-WebRequest -UseBasicParsing -Uri "https://raw.githubusercontent.com/ajayyy/$file" -MaximumRedirection 0 -TimeoutSec 20
        if ($response.StatusCode -ne 200 -or $response.RawContentStream.Length -lt 100) {
            throw "Could not check $file"
        }
        $response.RawContentStream.Position = 0
        $hashes[$file] = [BitConverter]::ToString($sha.ComputeHash($response.RawContentStream)).Replace('-', '').ToLowerInvariant()
    }
} finally {
    $sha.Dispose()
}
if ($RenewBaseline) {
    [IO.File]::WriteAllText($baseline, ($hashes | ConvertTo-Json), [Text.UTF8Encoding]::new($false))
} else {
    $expected = Get-Content -LiteralPath $baseline -Raw | ConvertFrom-Json
    $changed = @($files | Where-Object { $expected.$_ -ne $hashes[$_] })
    if ($changed.Count) {
        throw "Review these SponsorBlock sources for compatibility before release: $($changed -join ', ')"
    }
    Write-Output "All $($files.Count) SponsorBlock extension and API sources match the reviewed snapshot."
}