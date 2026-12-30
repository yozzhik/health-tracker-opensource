Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$sdk = $env:ANDROID_HOME
if ([string]::IsNullOrWhiteSpace($sdk)) { $sdk = $env:ANDROID_SDK_ROOT }
if ([string]::IsNullOrWhiteSpace($sdk) -or !(Test-Path -LiteralPath $sdk -PathType Container)) {
    throw 'Android SDK root unavailable on the Windows runner.'
}
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
if (![string]::IsNullOrWhiteSpace($env:GITHUB_ENV)) {
    "ANDROID_HOME=$sdk" | Add-Content -LiteralPath $env:GITHUB_ENV -Encoding utf8
    "ANDROID_SDK_ROOT=$sdk" | Add-Content -LiteralPath $env:GITHUB_ENV -Encoding utf8
}
$platform = Join-Path $sdk 'platforms/android-35/android.jar'
$tools = Join-Path $sdk 'build-tools/35.0.0'
$packages = @()
if (!(Test-Path -LiteralPath $platform -PathType Leaf)) { $packages += 'platforms;android-35' }
if (!(Test-Path -LiteralPath (Join-Path $tools 'apksigner.bat') -PathType Leaf) -or
    !(Test-Path -LiteralPath (Join-Path $tools 'aapt.exe') -PathType Leaf)) { $packages += 'build-tools;35.0.0' }
if ($packages.Count) {
    $cmd = Get-Command sdkmanager.bat -ErrorAction SilentlyContinue
    $manager = if ($cmd) { $cmd.Source } else { $null }
    if (!$manager) {
        $latest = Join-Path $sdk 'cmdline-tools/latest/bin/sdkmanager.bat'
        if (Test-Path -LiteralPath $latest -PathType Leaf) { $manager = $latest }
        else {
            $cmdline = Join-Path $sdk 'cmdline-tools'
            if (Test-Path -LiteralPath $cmdline -PathType Container) {
                $candidate = Get-ChildItem -LiteralPath $cmdline -Recurse -Filter 'sdkmanager.bat' -File | Sort-Object FullName -Descending | Select-Object -First 1
                if ($candidate) { $manager = $candidate.FullName }
            }
        }
    }
    if (!$manager -or !(Test-Path -LiteralPath $manager -PathType Leaf)) { throw 'SDK command-line tools unavailable.' }
    & $manager "--sdk_root=$sdk" @packages
    if ($LASTEXITCODE -ne 0) { throw 'SDK package installation failed.' }
}
foreach ($file in @($platform, (Join-Path $tools 'apksigner.bat'), (Join-Path $tools 'aapt.exe'))) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw 'Required Android SDK component missing.' }
}
Write-Output 'Android 35 and Windows build-tools 35.0.0 verified.'
