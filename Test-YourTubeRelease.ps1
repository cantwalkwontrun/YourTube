# Local checks only. Does not sign, install or contact a device.
[CmdletBinding()]
param(
    [string]$Java8Home = $env:JAVA8_HOME,
    [string]$AndroidRuntime = "$HOME/.m2/repository/org/robolectric/android-all-instrumented/9-robolectric-4913185-2-i1"
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command java).Source)
if (!$Java8Home) {
    $Java8Home = Get-ChildItem "$env:ProgramFiles/Java/jre1.8*" -Directory |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName
}
$java8 = "$Java8Home/bin/java.exe"
if (!(Test-Path -LiteralPath $java8 -PathType Leaf)) { throw 'Set JAVA8_HOME or pass -Java8Home to the local Java 8 runtime.' }
if (!(Test-Path -LiteralPath "$AndroidRuntime/android-all-instrumented-9-robolectric-4913185-2-i1.jar")) {
    throw 'Pass -AndroidRuntime with the cached Robolectric API 28 runtime directory.'
}
$tasks = @(
    '--offline', '--console', 'plain', '--max-workers=4', '--continue',
    '--init-script', 'gradle/yourtube-offline-tests.gradle',
    "-Dyourtube.test.java=$java8", "-Dyourtube.test.android=$AndroidRuntime",
    ':common:testStstableReleaseUnitTest', ':smarttubetv:testStstableReleaseUnitTest',
    ':youtubeapi:testStstableReleaseUnitTest', '--tests', '*ReceiverCommandTest',
    '--tests', '*ReceiverRegressionTest', '--tests', '*LoungeServiceTest', '--tests', '*VideoDurationParserTest', '--tests', '*DeArrowBrandingTest', '--tests', '*PlaylistMutationTest', '--tests', '*AvatarUrlsTest', '--tests', '*SponsorOriginTest',
    '--tests', '*AutoplayMetadataTest',
    ':common:lintStstableRelease', ':smarttubetv:lintStstableRelease'
)
New-Item -ItemType Directory -Force build | Out-Null
& .\gradlew.bat @tasks *> build/yourtube-checks.log
if ($LASTEXITCODE) {
    Get-Content build/yourtube-checks.log -Tail 18
    throw 'Check build/yourtube-checks.log for the failed Gradle task.'
}
foreach ($module in 'common','smarttubetv','MediaServiceCore/youtubeapi') {
    $total = 0
    foreach ($file in Get-ChildItem "$module/build/test-results/testStstableReleaseUnitTest/TEST-*.xml") {
        $suite = ([xml](Get-Content -Raw -LiteralPath $file.FullName)).testsuite
        if ([int]$suite.failures -or [int]$suite.errors -or [int]$suite.skipped) { throw "Review $($file.Name)" }
        $total += [int]$suite.tests
    }
    if (!$total) { throw "No test results for $module" }
    Write-Host "$module passed $total tests"
}
$client = javap -p -classpath SharedModules/sharedutils/build/intermediates/javac/release/classes com.liskovsoft.sharedutils.okhttp.OkHttpCommons
if ($LASTEXITCODE -or !($client -match 'setupBuilder') -or ($client -match 'configureToIgnoreCertificate')) {
    throw 'Shared client certificate policy check failed'
}
$phone = $tasks[0..8] + @('-PyourtubeMobile',':smarttubetv:testStstableReleaseUnitTest',':smarttubetv:lintStstableRelease')
& .\gradlew.bat @phone *> build/yourtube-mobile-checks.log
if ($LASTEXITCODE) { throw 'Check build/yourtube-mobile-checks.log' }
$results = 'smarttubetv/build/mobile/test-results/testStstableReleaseUnitTest'
if (!(Test-Path "$results/TEST-*PhoneDownloadsTest.xml")) { throw 'Missing mobile tests' }
$total = 0
foreach ($file in Get-ChildItem "$results/TEST-*.xml") {
    $suite = ([xml](Get-Content -Raw -LiteralPath $file.FullName)).testsuite
    if ([int]$suite.failures -or [int]$suite.errors -or [int]$suite.skipped) { throw "Review $($file.Name)" }
    $total += [int]$suite.tests
}
if (!$total) {throw 'No mobile test results'}
Write-Host "Mobile passed $total tests"
foreach ($script in 'Test-YourTube','Test-Precision','Test-AppPrefs','Test-Search','Test-SponsorProfiles','Test-SponsorJson') {
    & pwsh -NoProfile -File "./$script.ps1" *> "build/$script.log"
    if ($LASTEXITCODE) { throw "Check build/$script.log for the failure." }
    Write-Host "$script passed"
}
