$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/release-tools.ps1"

function Assert-Throws {
    param([Parameter(Mandatory)][scriptblock]$Action, [Parameter(Mandatory)][string]$Label)
    $failed = $false
    try { & $Action | Out-Null } catch { $failed = $true }
    if (!$failed) { throw "Expected rejection: $Label" }
}

if ((Get-HealthVersionCode '72') -ne 72 -or (Get-HealthVersionCode '65534') -ne 65534) { throw 'Compatible version rejected.' }
foreach ($value in @('71','0','072','-1','65535','2100000001','abc')) {
    Assert-Throws { Get-HealthVersionCode $value } "invalid version $value"
}
Assert-Throws { Assert-TrustedReleaseContext 'no' } 'missing explicit confirmation'

# Exercise only the pure context guard with simulated metadata; no GitHub call.
$simulated = @{
    GITHUB_ACTIONS = 'true'
    GITHUB_REPOSITORY = 'yozzhik/health-tracker-opensource'
    GITHUB_EVENT_NAME = 'workflow_dispatch'
    GITHUB_REF = 'refs/heads/main'
    GITHUB_WORKFLOW_REF = 'yozzhik/health-tracker-opensource/.github/workflows/release.yml@refs/heads/main'
    GITHUB_SHA = 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa'
    HOSTED_RELEASE_READY = 'true'
}
$previous = @{}
foreach ($key in $simulated.Keys) {
    $previous[$key] = [Environment]::GetEnvironmentVariable($key)
    [Environment]::SetEnvironmentVariable($key, $simulated[$key])
}
try {
    Assert-TrustedReleaseContext 'PUBLISH'
    $env:GITHUB_REF = 'refs/heads/feature'
    Assert-Throws { Assert-TrustedReleaseContext 'PUBLISH' } 'untrusted branch'
    $env:GITHUB_REF = 'refs/heads/main'
    $env:HOSTED_RELEASE_READY = 'false'
    Assert-Throws { Assert-TrustedReleaseContext 'PUBLISH' } 'disabled opt-in'
} finally {
    foreach ($key in $previous.Keys) {
        [Environment]::SetEnvironmentVariable($key, $previous[$key])
    }
}


$fixture = Join-Path ([IO.Path]::GetTempPath()) ("health-release-test-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $fixture | Out-Null
$apk = Join-Path $fixture 'headache-diary.apk'
$zip = Join-Path $fixture 'HeadacheDiary-OpenSource-Windows-x64.zip'
$sums = Join-Path $fixture 'SHA256SUMS.txt'
try {
    [IO.File]::WriteAllText($apk, 'synthetic APK fixture')
    [IO.File]::WriteAllText($zip, 'synthetic ZIP fixture')
    Write-HealthChecksums $fixture
    Assert-HealthChecksums $fixture
    [IO.File]::AppendAllText($apk, 'tampered')
    Assert-Throws { Assert-HealthChecksums $fixture } 'tampered asset'
    Write-HealthChecksums $fixture
    $first = (Get-Content -LiteralPath $sums)[0]
    [IO.File]::WriteAllText($sums, "$first`n$first`n")
    Assert-Throws { Assert-HealthChecksums $fixture } 'duplicate manifest asset'
    Write-HealthChecksums $fixture
    Assert-HealthChecksums $fixture
    Write-Output 'Release tool tests passed: version floor, guard, checksums, tamper and duplicate rejection.'
} finally {
    foreach ($path in @($apk,$zip,$sums)) { if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path } }
    Remove-Item -LiteralPath $fixture
}
