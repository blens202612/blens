<#
.SYNOPSIS
Release helper: bump version -> verify notes -> commit -> tag -> push main + tag.

.DESCRIPTION
Requires a clean worktree and an existing release notes file.
CI runs unit tests and builds the APK after the push; this script never builds locally.

.PARAMETER Version
Version in x.y.z form (e.g. 0.3.0).

.PARAMETER Notes
Optional notes path; defaults to docs/release-notes/v<version>.md

.PARAMETER DryRun
Print planned actions without modifying, committing or pushing.

.EXAMPLE
pwsh ./scripts/release.ps1 -Version 0.3.0
#>
param(
    [Parameter(Mandatory = $true)][string]$Version,
    [string]$Notes,
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'

function Invoke-Git {
    param([Parameter(Mandatory = $true)][string[]]$GitArgs)
    & git @GitArgs
    if ($LASTEXITCODE -ne 0) { throw "git $($GitArgs -join ' ') failed with exit code $LASTEXITCODE" }
}

# Some machines route git through a local proxy that may be offline while direct egress works.
# First try the configured route, then fall back to direct + SChannel without revocation check.
function Push-Ref {
    param([Parameter(Mandatory = $true)][string]$Ref)
    & git push origin $Ref
    if ($LASTEXITCODE -eq 0) { return }
    Write-Output "push $Ref failed on configured route; retrying direct"
    & git -c http.proxy= -c http.sslBackend=schannel -c http.schannelCheckRevoke=false push origin $Ref
    if ($LASTEXITCODE -ne 0) { throw "push $Ref failed on direct route as well" }
}

$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot

if ($Version -notmatch '^\d+\.\d+\.\d+$') { throw "Version must look like 0.3.0 (got: $Version)" }
if (-not (Test-Path (Join-Path $repoRoot 'app/build.gradle.kts'))) {
    throw "app/build.gradle.kts not found; is the script under scripts/?"
}

$dirty = & git status --porcelain
if ($dirty) { throw "Worktree is not clean. Commit or stash first:`n$($dirty -join "`n")" }

$gradlePath = Join-Path $repoRoot 'app/build.gradle.kts'
$content = Get-Content $gradlePath -Raw
$codeMatch = [regex]::Match($content, 'versionCode\s*=\s*(\d+)')
if (-not $codeMatch.Success) { throw "versionCode not found in app/build.gradle.kts" }
$oldCode = $codeMatch.Groups[1].Value
$nextCode = [int]$oldCode + 1
$updated = [regex]::Replace($content, 'versionCode\s*=\s*\d+', "versionCode = $nextCode")
$updated = [regex]::Replace($updated, 'versionName\s*=\s*"[^"]*"', "versionName = `"$Version`"")

$notesPath = if ($Notes) {
    Join-Path $repoRoot $Notes
} else {
    Join-Path $repoRoot "docs/release-notes/v$Version.md"
}
$notesRel = $notesPath.Substring($repoRoot.Length + 1) -replace '\\', '/'
if (-not (Test-Path $notesPath)) {
    throw "Release notes not found: $notesRel. Write them before releasing (templates live in docs/release-notes/)."
}

Write-Output "version: $Version (versionCode $oldCode -> $nextCode)"
Write-Output "notes:   $notesRel"

if ($DryRun) {
    Write-Output "[dry-run] would edit: app/build.gradle.kts"
    Write-Output "[dry-run] would commit: app/build.gradle.kts, $notesRel"
    Write-Output "[dry-run] would run: git tag -a v$Version; git push origin main; git push origin v$Version"
    return
}

Set-Content -Path $gradlePath -Value $updated -NoNewline

Invoke-Git -GitArgs @('add', 'app/build.gradle.kts', $notesRel)
Invoke-Git -GitArgs @('commit', '-m', "chore(release): $Version")
Invoke-Git -GitArgs @('tag', '-a', "v$Version", '-m', "release v$Version")

# This machine reaches GitHub only with the SChannel TLS backend (see docs/RELEASE-PROCESS.md).
& git config --local http.sslBackend schannel

Push-Ref -Ref 'main'
Push-Ref -Ref "v$Version"
Write-Output "Pushed v$Version. CI will run unit tests, build the APK and publish the release."
Write-Output "Watch: https://github.com/blens202612/blens/actions"
