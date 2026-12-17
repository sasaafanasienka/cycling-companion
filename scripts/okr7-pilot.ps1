param(
    [Parameter(Mandatory = $true)][string]$PrimaryFile,
    [Parameter(Mandatory = $true)][string]$CompanionFile,
    [int]$RiderCount = 0,
    [int]$Weeks = 0
)

# Compute the OKR-7 pilot share from local session journals: the share of rides
# (a session with a primary session_start) that have at least one companion
# `tap` line, i.e. at least one command from the bars. E05 media commands emit
# `tap`; E04 does not emit any. This is a local tester tool; it does not upload
# or alter the exported files. The pilot stays open until E05 exists and 5-8
# riders have used the build for 4 weeks.

$ErrorActionPreference = 'Stop'
$Invariant = [System.Globalization.CultureInfo]::InvariantCulture

function Parse-JournalText {
    param([string]$Path, [string]$ExpectedDevice)
    $result = [System.Collections.Generic.List[object]]::new()
    $malformed = 0
    foreach ($raw in [System.IO.File]::ReadAllLines($Path, [System.Text.Encoding]::UTF8)) {
        $line = $raw.TrimEnd("`r")
        if ([string]::IsNullOrWhiteSpace($line)) { continue }
        $parts = $line.Split('|')
        if ($parts.Count -lt 5) { $malformed++; continue }
        $fields = @{}
        $ok = $true
        foreach ($part in $parts) {
            $eq = $part.IndexOf('=')
            if ($eq -le 0) { $ok = $false; break }
            $key = $part.Substring(0, $eq)
            $value = $part.Substring($eq + 1)
            if ($fields.ContainsKey($key)) { $ok = $false; break }
            $fields[$key] = $value
        }
        if (-not $ok) { $malformed++; continue }
        if (-not ($fields.ContainsKey('wall') -and $fields.ContainsKey('mono') -and
                  $fields.ContainsKey('device') -and $fields.ContainsKey('session') -and
                  $fields.ContainsKey('event'))) { $malformed++; continue }
        $mono = 0L
        if (-not [long]::TryParse($fields['mono'], [System.Globalization.NumberStyles]::AllowLeadingSign, $Invariant, [ref]$mono)) {
            $malformed++; continue
        }
        if ($fields['device'] -ne 'primary' -and $fields['device'] -ne 'companion') { $malformed++; continue }
        if ($ExpectedDevice -and $fields['device'] -ne $ExpectedDevice) { $malformed++; continue }
        $session = $fields['session']
        if ($session -ne 'none' -and $session -notmatch '^[0-9a-f]{16}$') { $malformed++; continue }
        if ([string]::IsNullOrEmpty($fields['event'])) { $malformed++; continue }
        $result.Add([pscustomobject]@{
            Device  = $fields['device']
            Session = $session
            Event   = $fields['event']
        })
    }
    return [pscustomobject]@{ Lines = $result; Malformed = $malformed }
}

$primaryParsed = Parse-JournalText -Path $PrimaryFile -ExpectedDevice 'primary'
$companionParsed = Parse-JournalText -Path $CompanionFile -ExpectedDevice 'companion'
$all = @($primaryParsed.Lines) + @($companionParsed.Lines)
$linkLines = @($all | Where-Object { $_.Session -eq 'none' })
$malformed = $primaryParsed.Malformed + $companionParsed.Malformed

$rideSessions = @(
    $primaryParsed.Lines |
        Where-Object { $_.Event -eq 'session_start' -and $_.Session -ne 'none' } |
        ForEach-Object { $_.Session } |
        Sort-Object -Unique
)
$tapSessions = @{}
foreach ($line in $companionParsed.Lines) {
    if ($line.Event -eq 'tap' -and $line.Session -ne 'none') { $tapSessions[$line.Session] = $true }
}
$ridesWithCommand = 0
foreach ($session in $rideSessions) {
    if ($tapSessions.ContainsKey($session)) { $ridesWithCommand++ }
}
$share = if ($rideSessions.Count -eq 0) { 0.0 } else {
    [double]$ridesWithCommand / [double]$rideSessions.Count * 100.0
}
$passable = ($rideSessions.Count -gt 0) -and ($share -ge 30.0)
$good = ($rideSessions.Count -gt 0) -and ($share -ge 50.0)
$excellent = ($rideSessions.Count -gt 0) -and ($share -ge 70.0)

Write-Output ("Merged lines: {0} (malformed: {1}, link-level session=none: {2})" -f $all.Count, $malformed, $linkLines.Count)
Write-Output ("Rides (primary session_start): {0}" -f $rideSessions.Count)
Write-Output ("Rides with at least one companion tap (command from the bars): {0}" -f $ridesWithCommand)
Write-Output ("OKR-7 share: {0}/{1} = {2}%" -f $ridesWithCommand, $rideSessions.Count, $share.ToString('0.0', $Invariant))
Write-Output ("Bands: Passable >= 30%: {0}; Good >= 50%: {1}; Excellent >= 70%: {2}" -f `
    $(if ($passable) { 'PASS' } else { 'FAIL' }), $(if ($good) { 'PASS' } else { 'FAIL' }), $(if ($excellent) { 'PASS' } else { 'FAIL' }))
if ($RiderCount -gt 0) {
    Write-Output ("Declared pilot riders: {0} (5-8 required): {1}" -f $RiderCount, $(if ($RiderCount -ge 5 -and $RiderCount -le 8) { 'PASS' } else { 'FAIL' }))
} else {
    Write-Output "Declared pilot riders: not supplied (confirm 5-8 riders outside the journal)"
}
if ($Weeks -gt 0) {
    Write-Output ("Declared pilot weeks: {0} (at least 4 required): {1}" -f $Weeks, $(if ($Weeks -ge 4) { 'PASS' } else { 'FAIL' }))
} else {
    Write-Output "Declared pilot weeks: not supplied (confirm 4 weeks outside the journal)"
}
Write-Output "Declared rider count and weeks are tester declarations, not journal evidence; keep the enrollment list with the pilot files."
Write-Output "OKR-7 pilot is OPEN: E05 media commands must exist and emit companion tap lines; then 5-8 riders use the build for 4 weeks with local session journals. JVM, fixture or script output is not the pilot result."
