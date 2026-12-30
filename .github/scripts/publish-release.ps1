param([Parameter(Mandatory)][string]$Confirmation)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/release-tools.ps1"
Assert-TrustedReleaseContext $Confirmation
$code = Get-HealthVersionCode $env:VERSION_CODE
$tag = "v0.3.$code"
if ($tag -ne $env:RELEASE_TAG -or $env:GITHUB_RUN_ID -notmatch '^[0-9]+$') { throw 'Release context mismatch.' }
$expectedDir = Join-Path $env:RUNNER_TEMP "health-release-$env:GITHUB_RUN_ID"
if ($env:RELEASE_DIR -ne $expectedDir -or !(Test-Path -LiteralPath $expectedDir -PathType Container)) { throw 'Invalid release directory.' }
$dir = $expectedDir
$apk = Join-Path $dir $script:HealthApkName
$zip = Join-Path $dir $script:HealthWindowsName

# Re-check both packages immediately before release creation.
Assert-HealthWindowsZip $zip
& "$PSScriptRoot/verify-release-apk.ps1" -ApkPath $apk -VersionCode $code

Write-HealthChecksums $dir
Assert-HealthChecksums $dir
$sums = Join-Path $dir $script:HealthSumsName
Assert-CurrentMain
Assert-ReleaseVersionAvailable $code

$notes = Get-Content -Raw -LiteralPath (Join-Path $env:GITHUB_WORKSPACE 'RELEASE_NOTES.md')
$notes += @"

## Установка
- Windows: распакуйте Open Source ZIP в **отдельную новую папку**, запустите HeadacheDiary.OpenSource.exe. Новый профиль не открывает старый дневник автоматически; для переноса сначала экспортируйте резервную копию из прежней программы, затем импортируйте её вручную.
- Android: отдельное приложение com.headachediary.opensource с новой подписью. Оно устанавливается рядом со старой версией, не обновляет её поверх. Сначала экспортируйте резервную копию из прежней программы, установите OSS APK и вручную импортируйте копию. Не удаляйте старое приложение до проверки данных. Не используйте debug APK для обновления.
- Исходный код этой сборки: $env:RELEASE_SOURCE_URL
- Контрольные суммы обоих файлов: SHA256SUMS.txt.
"@
$notesFile = Join-Path $dir 'release-notes.md'
[IO.File]::WriteAllText($notesFile, $notes, [Text.UTF8Encoding]::new($false))

# One explicit protected dispatch creates and verifies a draft first. A failed
# upload/check leaves it as a draft; it is never automatically deleted/replaced.
& gh release create $tag $apk $zip $sums --repo $script:HealthReleaseRepo --target $env:GITHUB_SHA --title "Дневник головной боли $tag" --notes-file $notesFile --draft
if ($LASTEXITCODE -ne 0) { throw 'Draft creation/upload failed; inspect without deleting or replacing assets.' }

function Assert-ReleaseMetadata {
    param([bool]$Draft)
    $info = gh release view $tag --repo $script:HealthReleaseRepo --json isDraft,tagName,targetCommitish,assets | ConvertFrom-Json
    if ($LASTEXITCODE -ne 0 -or $info.isDraft -ne $Draft -or $info.tagName -cne $tag -or $info.targetCommitish -ne $env:GITHUB_SHA) { throw 'Release metadata mismatch.' }
    $names = @($info.assets | ForEach-Object { $_.name } | Sort-Object)
    $expected = @($script:HealthApkName, $script:HealthWindowsName, $script:HealthSumsName) | Sort-Object
    if (@(Compare-Object $names $expected -CaseSensitive).Count -ne 0) { throw 'Unexpected release asset set.' }
}
Assert-ReleaseMetadata $true
$download = Join-Path $dir 'verify-downloaded'
New-Item -ItemType Directory -Path $download | Out-Null
& gh release download $tag --repo $script:HealthReleaseRepo --dir $download --pattern $script:HealthApkName --pattern $script:HealthWindowsName --pattern $script:HealthSumsName
if ($LASTEXITCODE -ne 0) { throw 'Draft asset verification download failed; leave draft unpublished.' }
Assert-HealthChecksums $download
foreach ($name in @($script:HealthApkName,$script:HealthWindowsName,$script:HealthSumsName)) {
    if ((Get-FileHash -LiteralPath (Join-Path $dir $name) -Algorithm SHA256).Hash -cne
        (Get-FileHash -LiteralPath (Join-Path $download $name) -Algorithm SHA256).Hash) {
        throw "Downloaded asset differs: $name"
    }
}
Assert-CurrentMain
Assert-ReleaseMetadata $true
& gh release edit $tag --repo $script:HealthReleaseRepo --draft=false --latest
if ($LASTEXITCODE -ne 0) { throw 'Publishing failed; inspect release state.' }
Assert-ReleaseMetadata $false
$ref = gh api "repos/$script:HealthReleaseRepo/git/ref/tags/$tag" | ConvertFrom-Json
if ($LASTEXITCODE -ne 0) { throw 'Published tag verification failed.' }
$tagSha = $ref.object.sha
if ($ref.object.type -eq 'tag') {
    $tagObject = gh api "repos/$script:HealthReleaseRepo/git/tags/$tagSha" | ConvertFrom-Json
    if ($LASTEXITCODE -ne 0) { throw 'Annotated tag verification failed.' }
    $tagSha = $tagObject.object.sha
}
if ($tagSha -ne $env:GITHUB_SHA) { throw 'Published tag SHA differs from reviewed source; investigate.' }
Write-Output "Published and verified release $tag from exact source commit."
