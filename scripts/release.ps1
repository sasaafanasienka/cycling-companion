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
  .\scripts\release.ps1 0.3.5
  .\scripts\release.ps1 0.3.5 -Notes "what changed"
  .\scripts\release.ps1 0.3.5 -DryRun
#>
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [ValidatePattern('^\d+\.\d+\.\d+$')]
    [string]$Version,

    [string]$Notes = "",

    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'

# Native tools write progress to stderr. With ErrorActionPreference=Stop that is a
# terminating error even when the command succeeded, which is how the first version of
# this script died right after a successful push. So native calls run with Continue and
# their exit codes are checked explicitly.
function Invoke-Native {
    param(
        [Parameter(Mandatory = $true)][string]$Command,
        [Parameter(Mandatory = $true)][string[]]$Arguments,
        [switch]$ReturnOutput
    )
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = & $Command @Arguments 2>&1
        $code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $previous
    }
    if ($code -ne 0) {
        throw "$Command $($Arguments -join ' ') failed with exit code $code`n$(@($output) -join "`n")"
    }
    if ($ReturnOutput) { return (@($output) -join "`n") }
}

$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    $buildFile = 'build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt'
    $text = [System.IO.File]::ReadAllText((Resolve-Path $buildFile))
    $codeMatch = [regex]::Match($text, 'const val VERSION_CODE: Int = (\d+)')
    if (-not $codeMatch.Success) { throw "VERSION_CODE not found in $buildFile" }
    $oldCode = [int]$codeMatch.Groups[1].Value
    $newCode = $oldCode + 1

    $current = (Invoke-Native git @('rev-parse','--abbrev-ref','HEAD') -ReturnOutput).Trim()
    if ($current -ne 'main' -and -not $current.StartsWith('release/')) {
        throw "Release only from main (now on $current). Run: git checkout main; git pull"
    }
    if ((Invoke-Native git @('status','--porcelain') -ReturnOutput).Trim().Length -gt 0) {
        throw "Working tree is not clean; commit or stash before releasing."
    }
    $existing = Invoke-Native gh @('release','list','--limit','100') -ReturnOutput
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
    Invoke-Native git @('checkout','-q','-b',$branch)
    Invoke-Native git @('add','-A')
    Invoke-Native git @('-c','user.name=lead','-c','user.email=lead@local','commit','-q','-m',"release: $Version")
    Invoke-Native git @('push','-u','origin',$branch)

    $body = if ($Notes.Trim().Length -gt 0) { $Notes } else { "Version $Version." }
    $prOut = Invoke-Native gh @('pr','create','--base','main','--head',$branch,'--title',"release: $Version",'--body',$body) -ReturnOutput
    $prUrl = ($prOut -split "`n" | Where-Object { $_ -match 'https://.+/pull/\d+' } | Select-Object -Last 1)
    if (-not $prUrl) { throw "gh pr create returned no pull request URL:`n$prOut" }
    $prNumber = ($prUrl -replace '.*/','')
    Invoke-Native gh @('pr','merge',$prNumber,'--merge')
    Write-Host "PR $prNumber merged into main." -ForegroundColor Green

    Invoke-Native git @('checkout','-q','main')
    Invoke-Native git @('pull','-q','origin','main')
    Invoke-Native gh @('release','create',"v$Version",$companionOut,$primaryOut,'--target','main','--title',"Velocompanion $Version",'--notes',$body)
    Remove-Item $companionOut, $primaryOut -ErrorAction SilentlyContinue

    Write-Host "Done: v$Version published. Obtainium will see the update." -ForegroundColor Green
}
finally {
    Pop-Location
}
