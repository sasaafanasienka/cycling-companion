param(
    [Parameter(Mandatory = $true)][string]$PrimaryFile,
    [Parameter(Mandatory = $true)][string]$CompanionFile
)

# Merge two manual journal exports and print the OKR-5 command arithmetic
# exactly as docs/journal-format-v1.md defines it: companion `tap` and primary
# `applied` paired by session and cmdId, with the session's lowest-RTT
# time_sync offset and a nearest-rank p95. This is a local tester tool; it does
# not upload or alter the exported files. G7 also requires the two-phone run
# with three players, dumpsys audio and the dependency check.

$ErrorActionPreference = 'Stop'
$Invariant = [System.Globalization.CultureInfo]::InvariantCulture

function Parse-JournalText {
    param([string]$Path, [string]$ExpectedDevice)
    $result = [System.Collections.Generic.List[object]]::new()
    $malformed = 0
    $index = 0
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
        $metrics = @{}
        foreach ($key in $fields.Keys) {
            if ($key -in @('wall', 'mono', 'device', 'session', 'event')) { continue }
            $metrics[$key] = $fields[$key]
        }
        $result.Add([pscustomobject]@{
            Wall    = $fields['wall']
            Mono    = $mono
            Device  = $fields['device']
            Session = $session
            Event   = $fields['event']
            Metrics = $metrics
            Index   = $index
        })
        $index++
    }
    return [pscustomobject]@{ Lines = $result; Malformed = $malformed }
}

$primaryParsed = Parse-JournalText -Path $PrimaryFile -ExpectedDevice 'primary'
$companionParsed = Parse-JournalText -Path $CompanionFile -ExpectedDevice 'companion'
$all = @($primaryParsed.Lines) + @($companionParsed.Lines)
$linkLines = @($all | Where-Object { $_.Session -eq 'none' })
$malformed = $primaryParsed.Malformed + $companionParsed.Malformed

# Lowest-rtt time_sync offset per session (docs/journal-format-v1.md 3.1).
$offsets = @{}
foreach ($line in $companionParsed.Lines) {
    if ($line.Session -eq 'none' -or $line.Event -ne 'time_sync') { continue }
    if (-not $line.Metrics.ContainsKey('offset') -or -not $line.Metrics.ContainsKey('rtt')) { continue }
    $offset = 0L
    $rtt = 0L
    if (-not [long]::TryParse($line.Metrics['offset'], [System.Globalization.NumberStyles]::AllowLeadingSign, $Invariant, [ref]$offset)) { continue }
    if (-not [long]::TryParse($line.Metrics['rtt'], [System.Globalization.NumberStyles]::AllowLeadingSign, $Invariant, [ref]$rtt)) { continue }
    if (-not $offsets.ContainsKey($line.Session) -or $rtt -lt $offsets[$line.Session].Rtt) {
        $offsets[$line.Session] = [pscustomobject]@{ Offset = $offset; Rtt = $rtt }
    }
}

# Companion tap: earliest mono per (session, cmdId); only ride-scoped lines with
# the fixed decimal cmdId byte 0..255.
$taps = @{}
foreach ($line in $companionParsed.Lines) {
    if ($line.Session -eq 'none' -or $line.Event -ne 'tap') { continue }
    if (-not $line.Metrics.ContainsKey('cmdId')) { continue }
    $cmdId = 0
    if (-not [int]::TryParse($line.Metrics['cmdId'], [System.Globalization.NumberStyles]::None, $Invariant, [ref]$cmdId)) { continue }
    if ($cmdId -lt 0 -or $cmdId -gt 255) { continue }
    $key = "{0}|{1}" -f $line.Session, $cmdId
    if (-not $taps.ContainsKey($key) -or $line.Mono -lt $taps[$key]) { $taps[$key] = $line.Mono }
}

# Primary applied: earliest mono per (session, cmdId).
$applied = @{}
foreach ($line in $primaryParsed.Lines) {
    if ($line.Session -eq 'none' -or $line.Event -ne 'applied') { continue }
    if (-not $line.Metrics.ContainsKey('cmdId')) { continue }
    $cmdId = 0
    if (-not [int]::TryParse($line.Metrics['cmdId'], [System.Globalization.NumberStyles]::None, $Invariant, [ref]$cmdId)) { continue }
    if ($cmdId -lt 0 -or $cmdId -gt 255) { continue }
    $key = "{0}|{1}" -f $line.Session, $cmdId
    if (-not $applied.ContainsKey($key) -or $line.Mono -lt $applied[$key]) { $applied[$key] = $line.Mono }
}

$keys = @()
foreach ($key in @(@($taps.Keys) + @($applied.Keys) | Sort-Object -Unique)) {
    $parts = $key.Split('|')
    $keys += [pscustomobject]@{ Key = $key; Session = $parts[0]; CmdId = [int]$parts[1] }
}
$keys = @($keys | Sort-Object Session, CmdId)

$gaps = [System.Collections.Generic.List[long]]::new()
$missingTap = [System.Collections.Generic.List[string]]::new()
$missingApplied = [System.Collections.Generic.List[string]]::new()
$missingOffset = [System.Collections.Generic.List[string]]::new()
foreach ($entry in $keys) {
    $key = $entry.Key
    $session = $entry.Session
    $label = "{0}:{1}" -f $entry.Session, $entry.CmdId
    if (-not $taps.ContainsKey($key)) { $missingTap.Add($label); continue }
    if (-not $applied.ContainsKey($key)) { $missingApplied.Add($label); continue }
    if (-not $offsets.ContainsKey($session)) {
        if (-not $missingOffset.Contains($session)) { $missingOffset.Add($session) }
        continue
    }
    $offset = $offsets[$session].Offset
    $gaps.Add([long]($applied[$key] - ($taps[$key] + $offset)))
}
$sortedGaps = @($gaps | Sort-Object)
$p95 = $null
$rank = 0
if ($sortedGaps.Count -gt 0) {
    $rank = [int][math]::Floor((95 * $sortedGaps.Count + 99) / 100)
    $p95 = [long]$sortedGaps[$rank - 1]
}
$passable = ($null -ne $p95) -and ($p95 -le 500)
$good = ($null -ne $p95) -and ($p95 -le 300)
$excellent = ($null -ne $p95) -and ($p95 -le 150)

Write-Output ("Merged lines: {0} (malformed: {1}, link-level session=none: {2})" -f $all.Count, $malformed, $linkLines.Count)
Write-Output ("OKR-5 command pairs (session+cmdId): {0}" -f $sortedGaps.Count)
Write-Output ("OKR-5 gaps ms (sorted): {0}" -f ($sortedGaps -join ', '))
if ($null -eq $p95) {
    Write-Output "OKR-5 p95 (nearest-rank): n/a (no paired tap/applied sample)"
} else {
    $band = if ($p95 -le 150) { 'Excellent (<= 150 ms)' } elseif ($p95 -le 300) { 'Good (<= 300 ms)' } elseif ($p95 -le 500) { 'Passable (<= 500 ms)' } else { 'FAIL (> 500 ms)' }
    Write-Output ("OKR-5 p95 (nearest-rank, rank {0} of {1}): {2} ms (Passable <= 500 ms): {3}; band: {4}" -f `
        $rank, $sortedGaps.Count, $p95, $(if ($passable) { 'PASS' } else { 'FAIL' }), $band)
}
Write-Output ("Bands: Passable <= 500 ms: {0}; Good <= 300 ms: {1}; Excellent <= 150 ms: {2}" -f `
    $(if ($passable) { 'PASS' } else { 'FAIL' }), $(if ($good) { 'PASS' } else { 'FAIL' }), $(if ($excellent) { 'PASS' } else { 'FAIL' }))
Write-Output ("Offsets chosen (lowest rtt per session): {0}" -f (($offsets.GetEnumerator() | Sort-Object Name | ForEach-Object { "{0}: offset={1} rtt={2}" -f $_.Name, $_.Value.Offset, $_.Value.Rtt }) -join '; '))
if ($missingTap.Count -gt 0) { Write-Output ("Missing companion tap for: {0}" -f ($missingTap -join ', ')) }
if ($missingApplied.Count -gt 0) { Write-Output ("Missing primary applied for: {0}" -f ($missingApplied -join ', ')) }
if ($missingOffset.Count -gt 0) { Write-Output ("Missing time_sync offset for sessions: {0}" -f ($missingOffset -join ', ')) }
Write-Output "Local arithmetic only: G7 also requires the two-phone run with three players x four commands, dumpsys audio and the companion dependency check; JVM, script or fixture output is not G7 evidence."
Write-Output "The real OKR-5 / G7 sample remains open until a person runs it on two real phones."
