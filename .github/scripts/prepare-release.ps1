param(
    [Parameter(Mandatory)][string]$VersionCode,
    [Parameter(Mandatory)][string]$Confirmation
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/release-tools.ps1"
Assert-TrustedReleaseContext $Confirmation
$code = Get-HealthVersionCode $VersionCode
Assert-CurrentMain
Assert-ReleaseVersionAvailable $code
if ([string]::IsNullOrWhiteSpace($env:GITHUB_ENV) -or
    [string]::IsNullOrWhiteSpace($env:GITHUB_WORKSPACE) -or
    [string]::IsNullOrWhiteSpace($env:RUNNER_TEMP) -or
    $env:GITHUB_RUN_ID -notmatch '^[0-9]+$') {
    throw 'Missing trusted runner context.'
}
$tag = "v0.3.$code"
$dir = Join-Path $env:RUNNER_TEMP "health-release-$env:GITHUB_RUN_ID"
if (Test-Path -LiteralPath $dir) { throw 'Release staging directory already exists; refuse overwrite.' }
New-Item -ItemType Directory -Path $dir | Out-Null
$sourceUrl = "https://github.com/$script:HealthReleaseRepo/tree/$env:GITHUB_SHA"
$sourceInfo = @"
Corresponding source: $sourceUrl
Source archive: https://github.com/$script:HealthReleaseRepo/archive/$env:GITHUB_SHA.zip
Release tag: $tag
GPL-3.0-only applies to the application's own code; third-party components keep their licenses.
"@
foreach ($relative in @('SOURCE-URL.txt','app/src/main/assets/licenses/SOURCE-URL.txt')) {
    $target = Join-Path $env:GITHUB_WORKSPACE $relative
    [IO.File]::WriteAllText($target, $sourceInfo.TrimEnd() + "`n", [Text.UTF8Encoding]::new($false))
}
@(
    "VERSION_CODE=$code"
    "RELEASE_TAG=$tag"
    "RELEASE_DIR=$dir"
    "RELEASE_SOURCE_URL=$sourceUrl"
) | Add-Content -LiteralPath $env:GITHUB_ENV -Encoding utf8
Write-Output "Prepared trusted build for $tag; nothing published."
