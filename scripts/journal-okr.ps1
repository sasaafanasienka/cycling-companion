param(
    [Parameter(Mandatory = $true)][string]$PrimaryFile,
    [Parameter(Mandatory = $true)][string]$CompanionFile
)

# Merge two manual journal exports and print the OKR-1 / OKR-4 / OKR-2 bands
# exactly as docs/journal-format-v1.md defines them. This is a local tester
# tool; it does not upload or alter the exported files.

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
$rideLines = @($all | Where-Object { $_.Session -ne 'none' })
$malformed = $primaryParsed.Malformed + $companionParsed.Malformed

# Lowest-rtt time_sync offset per session.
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

$rideSessions = @(
    $rideLines |
        Where-Object { $_.Device -eq 'primary' -and $_.Event -eq 'session_start' } |
        ForEach-Object { $_.Session } |
        Sort-Object -Unique
)

$withoutReconnect = 0
foreach ($session in $rideSessions) {
    $hasReconnect = @($rideLines | Where-Object {
        $_.Session -eq $session -and $_.Device -eq 'primary' -and $_.Event -eq 'reconnect'
    }).Count -gt 0
    if (-not $hasReconnect) { $withoutReconnect++ }
}
$share = if ($rideSessions.Count -eq 0) { 0.0 } else {
    [double]$withoutReconnect / [double]$rideSessions.Count * 100.0
}
$okr1Pass = ($rideSessions.Count -ge 20) -and ($share -ge 80.0)

$gaps = [System.Collections.Generic.List[long]]::new()
$missingFirst = [System.Collections.Generic.List[string]]::new()
$missingOffset = [System.Collections.Generic.List[string]]::new()
foreach ($session in $rideSessions) {
    $start = $rideLines | Where-Object {
        $_.Session -eq $session -and $_.Device -eq 'primary' -and $_.Event -eq 'session_start'
    } | Select-Object -First 1
    $first = $rideLines | Where-Object {
        $_.Session -eq $session -and $_.Device -eq 'companion' -and $_.Event -eq 'first_frame'
    } | Sort-Object Mono, Index | Select-Object -First 1
    if ($null -eq $first) { $missingFirst.Add($session); continue }
    if (-not $offsets.ContainsKey($session)) { $missingOffset.Add($session); continue }
    $offset = $offsets[$session].Offset
    $gap = ($first.Mono + $offset) - $start.Mono
    $gaps.Add([long]$gap)
}
$sortedGaps = @($gaps | Sort-Object)
$p95 = $null
if ($sortedGaps.Count -gt 0) {
    $rank = [int][math]::Floor((95 * $sortedGaps.Count + 99) / 100)
    $p95 = [long]$sortedGaps[$rank - 1]
}
$okr4Pass = ($sortedGaps.Count -ge 20) -and ($null -ne $p95) -and ($p95 -le 4000)

# OKR-2: companion draw + position_draw sample-to-draw latency, nearest-rank p95.
$okr2Latencies = [System.Collections.Generic.List[long]]::new()
$positionLatencies = [System.Collections.Generic.List[long]]::new()
foreach ($line in $companionParsed.Lines) {
    if ($line.Session -eq 'none') { continue }
    if ($line.Event -ne 'draw' -and $line.Event -ne 'position_draw') { continue }
    if (-not $line.Metrics.ContainsKey('latencyMs')) { continue }
    $latency = 0L
    if (-not [long]::TryParse($line.Metrics['latencyMs'], [System.Globalization.NumberStyles]::AllowLeadingSign, $Invariant, [ref]$latency)) { continue }
    $okr2Latencies.Add($latency)
    if ($line.Event -eq 'position_draw') { $positionLatencies.Add($latency) }
}
$okr2Sorted = @($okr2Latencies | Sort-Object)
$positionSorted = @($positionLatencies | Sort-Object)
$okr2P95 = $null
$positionP95 = $null
if ($okr2Sorted.Count -gt 0) {
    $okr2Rank = [int][math]::Floor((95 * $okr2Sorted.Count + 99) / 100)
    $okr2P95 = [long]$okr2Sorted[$okr2Rank - 1]
}
if ($positionSorted.Count -gt 0) {
    $positionRank = [int][math]::Floor((95 * $positionSorted.Count + 99) / 100)
    $positionP95 = [long]$positionSorted[$positionRank - 1]
}
$okr2Pass = ($okr2Sorted.Count -gt 0) -and ($null -ne $okr2P95) -and ($okr2P95 -le 2000)
$positionPass = ($positionSorted.Count -gt 0) -and ($null -ne $positionP95) -and ($positionP95 -le 2000)

Write-Output ("Merged lines: {0} (malformed: {1}, link-level session=none: {2})" -f $all.Count, $malformed, $linkLines.Count)
Write-Output ("Rides (primary session_start): {0}" -f $rideSessions.Count)
Write-Output ("OKR-1 rides without manual reconnect: {0}/{1} = {2}% (Passable >= 80% with >= 20 rides): {3}" -f `
    $withoutReconnect, $rideSessions.Count, $share.ToString('0.0', $Invariant), $(if ($okr1Pass) { 'PASS' } else { 'FAIL' }))
Write-Output ("OKR-4 measured cold starts: {0} (required >= 20)" -f $sortedGaps.Count)
Write-Output ("OKR-4 gaps ms (sorted): {0}" -f ($sortedGaps -join ', '))
if ($null -eq $p95) {
    Write-Output "OKR-4 p95 (nearest-rank): n/a"
} else {
    Write-Output ("OKR-4 p95 (nearest-rank, rank {0} of {1}): {2} ms (Good minimum <= 4000 ms): {3}" -f `
        [int][math]::Floor((95 * $sortedGaps.Count + 99) / 100), $sortedGaps.Count, $p95, $(if ($okr4Pass) { 'PASS' } else { 'FAIL' }))
}
Write-Output ("Offsets chosen (lowest rtt per session): {0}" -f (($offsets.GetEnumerator() | Sort-Object Name | ForEach-Object { "{0}: offset={1} rtt={2}" -f $_.Name, $_.Value.Offset, $_.Value.Rtt }) -join '; '))
Write-Output ("OKR-2 measured latencies (draw + position_draw): {0}" -f $okr2Sorted.Count)
if ($null -eq $okr2P95) {
    Write-Output ("OKR-2 p95 (nearest-rank): n/a (Passable <= 2000 ms): {0}" -f $(if ($okr2Pass) { 'PASS' } else { 'FAIL' }))
} else {
    Write-Output ("OKR-2 p95 (nearest-rank, rank {0} of {1}): {2} ms (Passable <= 2000 ms): {3}" -f `
        [int][math]::Floor((95 * $okr2Sorted.Count + 99) / 100), $okr2Sorted.Count, $okr2P95, $(if ($okr2Pass) { 'PASS' } else { 'FAIL' }))
}
Write-Output ("OKR-2 position_draw latencies: {0}" -f $positionSorted.Count)
if ($null -eq $positionP95) {
    Write-Output ("OKR-2 position_draw p95 (nearest-rank): n/a (Passable <= 2000 ms): {0}" -f $(if ($positionPass) { 'PASS' } else { 'FAIL' }))
} else {
    Write-Output ("OKR-2 position_draw p95 (nearest-rank, rank {0} of {1}): {2} ms (Passable <= 2000 ms): {3}" -f `
        [int][math]::Floor((95 * $positionSorted.Count + 99) / 100), $positionSorted.Count, $positionP95, $(if ($positionPass) { 'PASS' } else { 'FAIL' }))
}
if ($missingFirst.Count -gt 0) { Write-Output ("Missing first_frame for sessions: {0}" -f ($missingFirst -join ', ')) }
if ($missingOffset.Count -gt 0) { Write-Output ("Missing time_sync offset for sessions: {0}" -f ($missingOffset -join ', ')) }
