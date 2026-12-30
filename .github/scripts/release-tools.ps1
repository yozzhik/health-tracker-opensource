Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$script:HealthReleaseRepo = 'yozzhik/health-tracker-opensource'
$script:HealthApkName = 'headache-diary.apk'
$script:HealthWindowsName = 'HeadacheDiary-OpenSource-Windows-x64.zip'
$script:HealthSumsName = 'SHA256SUMS.txt'

function Get-HealthVersionCode {
    param([Parameter(Mandatory)][string]$Value)
    if ($Value -notmatch '^[1-9][0-9]{0,9}$') { throw 'Version code must be a positive decimal integer.' }
    $code = 0L
    if (![long]::TryParse($Value, [ref]$code) -or $code -le 71 -or $code -gt 65534) {
        throw 'Version code must exceed legacy maximum 71 and fit both Android versionCode and Windows assembly version fields.'
    }
    return [int]$code
}

function Assert-TrustedReleaseContext {
    param([Parameter(Mandatory)][string]$Confirmation)
    if ($env:GITHUB_ACTIONS -ne 'true' -or
        $env:GITHUB_REPOSITORY -ne $script:HealthReleaseRepo -or
        $env:GITHUB_EVENT_NAME -ne 'workflow_dispatch' -or
        $env:GITHUB_REF -ne 'refs/heads/main' -or
        $env:GITHUB_WORKFLOW_REF -ne "$script:HealthReleaseRepo/.github/workflows/release.yml@refs/heads/main" -or
        $env:GITHUB_SHA -notmatch '^[0-9a-f]{40}$' -or
        $env:HOSTED_RELEASE_READY -ne 'true' -or
        $Confirmation -cne 'PUBLISH') {
        throw 'Release requires the explicitly opted-in trusted main workflow and exact PUBLISH confirmation.'
    }
}

function Assert-CurrentMain {
    $sha = gh api "repos/$script:HealthReleaseRepo/commits/main" --jq '.sha'
    if ($LASTEXITCODE -ne 0 -or $sha -ne $env:GITHUB_SHA) { throw 'main changed after dispatch; stop without publishing.' }
}

function Assert-ReleaseVersionAvailable {
    param([Parameter(Mandatory)][int]$Code)
    $refs = @(gh api "repos/$script:HealthReleaseRepo/git/matching-refs/tags/v0.3." --jq '.[].ref')
    if ($LASTEXITCODE -ne 0) { throw 'Could not inventory tags.' }
    $releases = @(gh api --paginate "repos/$script:HealthReleaseRepo/releases?per_page=100" --jq '.[].tag_name')
    if ($LASTEXITCODE -ne 0) { throw 'Could not inventory releases.' }
    $highest = 71L
    foreach ($value in @($refs) + @($releases)) {
        if ($value -match '^(?:refs/tags/)?v0\.3\.([0-9]+)$') {
            $number = 0L
            if ([long]::TryParse($Matches[1], [ref]$number)) { $highest = [Math]::Max($highest, $number) }
        }
    }
    if ($Code -le $highest) { throw "Version code must exceed existing release/tag maximum ($highest)." }
}

function Write-HealthChecksums {
    param([Parameter(Mandatory)][string]$Directory)
    $lines = foreach ($name in @($script:HealthApkName, $script:HealthWindowsName)) {
        $path = Join-Path $Directory $name
        if (!(Test-Path -LiteralPath $path -PathType Leaf) -or (Get-Item -LiteralPath $path).Length -le 0) { throw "Missing or empty asset: $name" }
        $digest = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant()
        "$digest  $name"
    }
    [IO.File]::WriteAllText((Join-Path $Directory $script:HealthSumsName), ($lines -join "`n") + "`n", [Text.Encoding]::ASCII)
}

function Assert-HealthChecksums {
    param([Parameter(Mandatory)][string]$Directory)
    $lines = @(Get-Content -LiteralPath (Join-Path $Directory $script:HealthSumsName))
    if ($lines.Count -ne 2) { throw 'Expected exactly two checksum lines.' }
    $found = @{}
    foreach ($line in $lines) {
        if ($line -cnotmatch '^([0-9a-f]{64})  (headache-diary\.apk|HeadacheDiary-OpenSource-Windows-x64\.zip)$') {
            throw 'Invalid checksum manifest entry.'
        }
        $digest = $Matches[1]; $name = $Matches[2]
        if ($found.ContainsKey($name)) { throw 'Duplicate checksum asset name.' }
        $found[$name] = $true
        $path = Join-Path $Directory $name
        if (!(Test-Path -LiteralPath $path -PathType Leaf) -or (Get-Item -LiteralPath $path).Length -le 0) { throw "Missing asset: $name" }
        if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant() -cne $digest) { throw "Checksum mismatch: $name" }
    }
    if (!$found.ContainsKey($script:HealthApkName) -or !$found.ContainsKey($script:HealthWindowsName)) { throw 'Incomplete checksum manifest.' }
}


function Assert-HealthWindowsZip {
    param([Parameter(Mandatory)][string]$ZipPath)
    # Inspect the actual ZIP rather than trusting its name. Synthetic preview and
    # legacy profiles must never be included in the distributable package.
    $archive = [IO.Compression.ZipFile]::OpenRead($ZipPath)
    try {
        $entries = @($archive.Entries | ForEach-Object { $_.FullName.Replace([char]92,[char]47) })
        foreach ($name in @('HeadacheDiary.OpenSource.exe','licenses/GPL-3.0.txt','licenses/APP-NOTICE.md','licenses/SOURCE-URL.txt','licenses/Apache-2.0.txt','licenses/FONT-NOTICES.txt','licenses/Manrope-OFL.txt','licenses/Unbounded-OFL.txt')) {
            if ($entries -cnotcontains $name) { throw "Missing Windows package entry: $name" }
        }
        if ($entries -contains 'HeadacheDiary.exe' -or @($entries | Where-Object { $_ -match '(?i)(^|/)(diary\.json|example\.json|last_crash\.txt)$|\.(db|db3|sqlite|sqlite3|keystore|jks|pfx|p12)$' }).Count) {
            throw 'Legacy executable, diary or signing material in Windows ZIP.'
        }
        if (@($entries | Where-Object { $_ -match '^licenses/runtime/.+-LICENSE\.txt$' }).Count -lt 2 -or
            @($entries | Where-Object { $_ -match '^licenses/runtime/.+-THIRD-PARTY-NOTICES\.txt$' }).Count -lt 1) {
            throw 'Missing runtime license notices.'
        }
    } finally { $archive.Dispose() }
}
