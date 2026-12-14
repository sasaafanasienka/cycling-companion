<#
.SYNOPSIS
  Publish a new Velocompanion release to GitHub Releases, where Obtainium picks it up.

.DESCRIPTION
  One command does what used to be done by hand and could drift:
    1. bumps versionCode and the version in build-logic/VeloBuild.kt;
    2. builds both debug APKs;
    3. commits on release/<version>, opens a PR and merges it into main;
    4. tags v<version> and creates the release with both APKs attached.

  Obtainium then offers the update. Nothing is copied into the repository.

.EXAMPLE
  .\scripts\release.ps1 0.3.3
  .\scripts\release.ps1 0.3.3 -Notes "what changed"
  .\scripts\release.ps1 0.3.3 -DryRun
#>
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [ValidatePattern('^\d+\.\d+\.\d+$')]
    [string]$Version,

    [string]$Notes = "",

    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    $buildFile = 'build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt'
    $text = [System.IO.File]::ReadAllText((Resolve-Path $buildFile))
    $codeMatch = [regex]::Match($text, 'const val VERSION_CODE: Int = (\d+)')
    if (-not $codeMatch.Success) { throw "VERSION_CODE not found in $buildFile" }
    $oldCode = [int]$codeMatch.Groups[1].Value
    $newCode = $oldCode + 1

    $current = (git rev-parse --abbrev-ref HEAD).Trim()
    if ($current -ne 'main' -and -not $current.StartsWith('release/')) {
        throw "Release only from main (now on $current). Run: git checkout main; git pull"
    }
    $dirty = (git status --porcelain) -join ''
    if ($dirty.Length -gt 0) {
        throw "Working tree is not clean; commit or stash before releasing."
    }
    $existing = gh release list --limit 100 2>$null
    if ($existing -match ("v" + [regex]::Escape($Version) + "\s")) {
        throw "Release v$Version already exists."
    }

    Write-Host "Version $Version (versionCode $oldCode -> $newCode)" -ForegroundColor Cyan
    if ($DryRun) {
        Write-Host "DryRun: nothing else done." -ForegroundColor Yellow
        return
    }

    $updated = $text `
        -replace 'const val VERSION_CODE: Int = \d+', "const val VERSION_CODE: Int = $newCode" `
        -replace 'const val VERSION_NAME: String = "[^"]+"', "const val VERSION_NAME: String = `"$Version`""
    [System.IO.File]::WriteAllText((Resolve-Path $buildFile), $updated, (New-Object System.Text.UTF8Encoding($false)))

    Write-Host "Building..." -ForegroundColor Cyan
    & .\gradlew.bat assembleDebug --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Build failed." }

    $companionOut = "velocompanion-companion-$Version-debug.apk"
    $primaryOut = "velocompanion-primary-$Version-debug.apk"
    Copy-Item 'companion/build/outputs/apk/debug/companion-debug.apk' $companionOut -Force
    Copy-Item 'primary/build/outputs/apk/debug/primary-debug.apk' $primaryOut -Force

    $branch = "release/$Version"
    git checkout -q -b $branch 2>&1 | Out-Null
    git add -A
    git -c user.name="lead" -c user.email="lead@local" commit -q -m "release: $Version" 2>&1 | Out-Null
    # git writes progress to stderr; with ErrorActionPreference=Stop that aborts the script
    # even when the push succeeded, so native results are read explicitly.
    git push -u origin $branch 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "git push failed for $branch" }

    $body = if ($Notes.Trim().Length -gt 0) { $Notes } else { "Version $Version." }
    $prUrl = (gh pr create --base main --head $branch --title "release: $Version" --body $body 2>&1 | Select-Object -Last 1)
    if ($prUrl -notmatch '/pull/(\d+)') { throw "gh pr create failed: $prUrl" }
    $prNumber = $Matches[1]
    gh pr merge $prNumber --merge 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "gh pr merge failed for PR $prNumber" }
    Write-Host "PR $prNumber merged into main." -ForegroundColor Green

    git checkout -q main 2>&1 | Out-Null
    git pull -q origin main 2>&1 | Out-Null
    gh release create "v$Version" $companionOut $primaryOut --target main --title "Velocompanion $Version" --notes $body 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "gh release create failed for v$Version" }
    Remove-Item $companionOut, $primaryOut -ErrorAction SilentlyContinue

    Write-Host "Done: v$Version published. Obtainium will see the update." -ForegroundColor Green
}
finally {
    Pop-Location
}
