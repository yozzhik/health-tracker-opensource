param(
    [Parameter(Mandatory)][string]$ApkPath,
    [Parameter(Mandatory)][string]$VersionCode
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/release-tools.ps1"
$code = Get-HealthVersionCode $VersionCode
$expected = $env:EXPECTED_OSS_SIGNER_SHA256
if ($expected -notmatch '^[0-9a-fA-F]{64}$') { throw 'Missing protected OSS certificate fingerprint.' }
if (!(Test-Path -LiteralPath $ApkPath -PathType Leaf)) { throw 'Missing release APK.' }
$tools = Join-Path $env:ANDROID_HOME 'build-tools/35.0.0'
$signer = Join-Path $tools 'apksigner.bat'
$aapt = Join-Path $tools 'aapt.exe'
$lines = @(& $signer verify --print-certs $ApkPath)
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
$digests = @(foreach ($line in $lines) {
    if ($line -match '^Signer #\d+ certificate SHA-256 digest:\s*([0-9a-fA-F]{64})$') { $Matches[1] }
})
if ($digests.Count -ne 1 -or $digests[0].ToLowerInvariant() -cne $expected.ToLowerInvariant()) {
    throw 'APK does not match the protected OSS signing identity.'
}
$badging = @(& $aapt dump badging $ApkPath)
if ($LASTEXITCODE -ne 0 -or $badging.Count -lt 1 -or
    $badging[0] -cnotmatch "^package: name='com\.headachediary\.opensource' versionCode='([0-9]+)' versionName='([^']+)'") {
    throw 'Unexpected Android package metadata.'
}
if ([int]$Matches[1] -ne $code -or $Matches[2] -cne "0.3.$code") { throw 'APK version mismatch.' }
$files = @(jar tf $ApkPath)
if ($LASTEXITCODE -ne 0) { throw 'Could not inventory APK assets.' }
foreach ($name in @('GPL-3.0.txt','APP-NOTICE.md','SOURCE-URL.txt','Apache-2.0.txt','FONT-NOTICES.txt','Manrope-OFL.txt','Unbounded-OFL.txt')) {
    if ($files -cnotcontains "assets/licenses/$name") { throw "Missing APK license asset: $name" }
}
Write-Output 'APK package, version, certificate compatibility and bundled notices verified.'
