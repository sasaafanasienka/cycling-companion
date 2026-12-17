param(
    [Parameter(Mandatory = $true)][string]$PrimaryFile,
    [Parameter(Mandatory = $true)][string]$CompanionFile
)

# Merge two manual journal exports and print the OKR-6 notification arithmetic
# and the G6 counts exactly as docs/journal-format-v1.md defines them. This is
# a local tester tool; it does not upload or alter the exported files. G6 also
# needs the two-phone run, a screenshot diff/UI dump and the calls-only filter
# check; this script prints only local journal arithmetic.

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

function Format-Counts {
    param([hashtable]$Map)
    if ($Map.Count -eq 0) { return 'none' }
    return (($Map.GetEnumerator() | Sort-Object Name | ForEach-Object { "{0}={1}" -f $_.Name, $_.Value }) -join ', ')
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

$validKinds = @('posted', 'call', 'missed_call')
$posted = @{}
foreach ($line in $primaryParsed.Lines) {
    if ($line.Event -ne 'notification_posted' -or $line.Session -eq 'none') { continue }
    if (-not $line.Metrics.ContainsKey('kind') -or -not $line.Metrics.ContainsKey('notifId') -or
        -not $line.Metrics.ContainsKey('postedAt')) { continue }
    $kind = $line.Metrics['kind']
    if ($kind -notin $validKinds) { continue }
    $notifId = 0
    if (-not [int]::TryParse($line.Metrics['notifId'], [System.Globalization.NumberStyles]::None, $Invariant, [ref]$notifId)) { continue }
    $at = 0L
    if (-not [long]::TryParse($line.Metrics['postedAt'], [System.Globalization.NumberStyles]::AllowLeadingSign, $Invariant, [ref]$at)) { continue }
    $key = "{0}|{1}|{2}" -f $line.Session, $kind, $notifId
    if (-not $posted.ContainsKey($key) -or $at -lt $posted[$key]) { $posted[$key] = $at }
}

$shown = @{}
foreach ($line in $companionParsed.Lines) {
    if ($line.Event -ne 'notification_shown' -or $line.Session -eq 'none') { continue }
    if (-not $line.Metrics.ContainsKey('kind') -or -not $line.Metrics.ContainsKey('notifId') -or
        -not $line.Metrics.ContainsKey('shownAt')) { continue }
    $kind = $line.Metrics['kind']
    if ($kind -notin $validKinds) { continue }
    $notifId = 0
    if (-not [int]::TryParse($line.Metrics['notifId'], [System.Globalization.NumberStyles]::None, $Invariant, [ref]$notifId)) { continue }
    $at = 0L
    if (-not [long]::TryParse($line.Metrics['shownAt'], [System.Globalization.NumberStyles]::AllowLeadingSign, $Invariant, [ref]$at)) { continue }
    $key = "{0}|{1}|{2}" -f $line.Session, $kind, $notifId
    if (-not $shown.ContainsKey($key) -or $at -lt $shown[$key]) { $shown[$key] = $at }
}

$keys = @(@($posted.Keys) + @($shown.Keys) | Sort-Object -Unique)
$gaps = [System.Collections.Generic.List[long]]::new()
$missingPosted = [System.Collections.Generic.List[string]]::new()
$missingShown = [System.Collections.Generic.List[string]]::new()
$missingOffset = [System.Collections.Generic.List[string]]::new()
foreach ($key in $keys) {
    $session = $key.Split('|')[0]
    if (-not $posted.ContainsKey($key)) { $missingPosted.Add($key); continue }
    if (-not $shown.ContainsKey($key)) { $missingShown.Add($key); continue }
    if (-not $offsets.ContainsKey($session)) {
        if (-not $missingOffset.Contains($session)) { $missingOffset.Add($session) }
        continue
    }
    $offset = $offsets[$session].Offset
    $gaps.Add([long](($shown[$key] + $offset) - $posted[$key]))
}
$sortedGaps = @($gaps | Sort-Object)
$p95 = $null
$rank = 0
if ($sortedGaps.Count -gt 0) {
    $rank = [int][math]::Floor((95 * $sortedGaps.Count + 99) / 100)
    $p95 = [long]$sortedGaps[$rank - 1]
}
$okr6Pass = ($null -ne $p95) -and ($p95 -le 3000)

$postedKinds = @{}
foreach ($line in $primaryParsed.Lines) {
    if ($line.Event -ne 'notification_posted' -or $line.Session -eq 'none') { continue }
    $kind = $line.Metrics['kind']
    if ($kind -in $validKinds) {
        if ($postedKinds.ContainsKey($kind)) { $postedKinds[$kind]++ } else { $postedKinds[$kind] = 1 }
    }
}
$shownKinds = @{}
foreach ($line in $companionParsed.Lines) {
    if ($line.Event -ne 'notification_shown' -or $line.Session -eq 'none') { continue }
    $kind = $line.Metrics['kind']
    if ($kind -in $validKinds) {
        if ($shownKinds.ContainsKey($kind)) { $shownKinds[$kind]++ } else { $shownKinds[$kind] = 1 }
    }
}
$hiddenReasons = @{}
foreach ($line in $companionParsed.Lines) {
    if ($line.Event -ne 'notification_hidden' -or $line.Session -eq 'none') { continue }
    $reason = $line.Metrics['reason']
    if ($reason) {
        if ($hiddenReasons.ContainsKey($reason)) { $hiddenReasons[$reason]++ } else { $hiddenReasons[$reason] = 1 }
    }
}
$filteredBySession = @{}
foreach ($line in $primaryParsed.Lines) {
    if ($line.Event -ne 'filtered') { continue }
    $count = 0
    if (-not [int]::TryParse($line.Metrics['count'], [System.Globalization.NumberStyles]::None, $Invariant, [ref]$count)) { continue }
    $session = $line.Session
    if (-not $filteredBySession.ContainsKey($session) -or $count -gt $filteredBySession[$session]) {
        $filteredBySession[$session] = $count
    }
}

Write-Output ("Merged lines: {0} (malformed: {1}, link-level session=none: {2})" -f $all.Count, $malformed, $linkLines.Count)
Write-Output ("OKR-6 notification samples (session+kind+notifId): {0}" -f $sortedGaps.Count)
Write-Output ("OKR-6 gaps ms (sorted): {0}" -f ($sortedGaps -join ', '))
if ($null -eq $p95) {
    Write-Output "OKR-6 p95 (nearest-rank): n/a (no paired posted/shown sample)"
} else {
    $band = if ($p95 -le 1000) { 'Excellent (<= 1000 ms)' } elseif ($p95 -le 2000) { 'Good (<= 2000 ms)' } elseif ($p95 -le 3000) { 'Passable (<= 3000 ms)' } else { 'FAIL (> 3000 ms)' }
    Write-Output ("OKR-6 p95 (nearest-rank, rank {0} of {1}): {2} ms (Passable <= 3000 ms): {3}; band: {4}" -f `
        $rank, $sortedGaps.Count, $p95, $(if ($okr6Pass) { 'PASS' } else { 'FAIL' }), $band)
}
Write-Output ("Offsets chosen (lowest rtt per session): {0}" -f (($offsets.GetEnumerator() | Sort-Object Name | ForEach-Object { "{0}: offset={1} rtt={2}" -f $_.Name, $_.Value.Offset, $_.Value.Rtt }) -join '; '))
Write-Output ("notification_posted kinds (primary): {0}" -f (Format-Counts $postedKinds))
Write-Output ("notification_shown kinds (companion): {0}" -f (Format-Counts $shownKinds))
Write-Output ("notification_hidden reasons (companion): {0}" -f (Format-Counts $hiddenReasons))
Write-Output ("Filtered count by session (primary cumulative max): {0}" -f $(if ($filteredBySession.Count -eq 0) { 'none' } else { (($filteredBySession.GetEnumerator() | Sort-Object Name | ForEach-Object { "{0}={1}" -f $_.Name, $_.Value }) -join ', ') }))
if ($missingPosted.Count -gt 0) { Write-Output ("Missing notification_posted for: {0}" -f ($missingPosted -join ', ')) }
if ($missingShown.Count -gt 0) { Write-Output ("Missing notification_shown for: {0}" -f ($missingShown -join ', ')) }
if ($missingOffset.Count -gt 0) { Write-Output ("Missing time_sync offset for sessions: {0}" -f ($missingOffset -join ', ')) }
Write-Output "Local arithmetic only: G6 also requires the two-phone run, a screenshot diff/UI dump for overlays and the calls-only filter check; JVM, script or fixture output is not G6 evidence."
Write-Output "The real OKR-6 / G6 sample remains open until it is run on two real phones."
