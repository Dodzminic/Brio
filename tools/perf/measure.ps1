# Measures a running Brio without changing it. Use:
#   powershell -File tools\perf\measure.ps1 -ProcessId 1234 -Seconds 30 -Label "home, idle" [-Csv out.csv] [-Regions]
# "Private" is memory only Brio uses; "WorkingSet" is what sits in RAM now (Task Manager shows part of it).
param([int]$ProcessId, [int]$Seconds = 30, [string]$Label = "", [string]$Csv = "", [switch]$Regions)
$ErrorActionPreference = "Stop"
function Get-Jstat { param($id)
    $exe = (Get-Command jstat.exe -ErrorAction SilentlyContinue).Source
    if (-not $exe) { return $null }
    $rows = & $exe -gc $id
    if (-not $rows -or $rows.Count -lt 2) { return $null }
    $names = $rows[0].Trim() -split '\s+'; $values = $rows[1].Trim() -split '\s+'
    $map = @{}; for ($i = 0; $i -lt $names.Count; $i++) { $v = 0.0; [void][double]::TryParse($values[$i], [ref]$v); $map[$names[$i]] = $v }
    $map
}
$cores = [Environment]::ProcessorCount
$p = Get-Process -Id $ProcessId
$cpu0 = $p.TotalProcessorTime.TotalSeconds; $gc0 = Get-Jstat $ProcessId; $watch = [Diagnostics.Stopwatch]::StartNew()
$gpu = @(); $priv = @(); $ws = @()
while ($watch.Elapsed.TotalSeconds -lt $Seconds) {
    try {
        $s = (Get-Counter "\GPU Engine(pid_${ProcessId}_*)\Utilization Percentage" -SampleInterval 1 -MaxSamples 1 -ErrorAction Stop).CounterSamples
        $gpu += ($s | Measure-Object CookedValue -Sum).Sum
    } catch { Start-Sleep -Milliseconds 900 }
    $p.Refresh(); $priv += $p.PrivateMemorySize64 / 1MB; $ws += $p.WorkingSet64 / 1MB
}
$p.Refresh(); $sec = $watch.Elapsed.TotalSeconds; $gc1 = Get-Jstat $ProcessId
$ded = 0; $shr = 0
try { $ded = ((Get-Counter "\GPU Process Memory(pid_${ProcessId}_*)\Dedicated Usage" -ErrorAction Stop).CounterSamples | Measure-Object CookedValue -Sum).Sum / 1MB } catch {}
try { $shr = ((Get-Counter "\GPU Process Memory(pid_${ProcessId}_*)\Shared Usage" -ErrorAction Stop).CounterSamples | Measure-Object CookedValue -Sum).Sum / 1MB } catch {}
$out = [ordered]@{
    Label = $Label; Time = (Get-Date -Format s); Seconds = [math]::Round($sec)
    CpuOneCorePct = [math]::Round(100 * ($p.TotalProcessorTime.TotalSeconds - $cpu0) / $sec, 1)
    CpuWholePct = [math]::Round(100 * ($p.TotalProcessorTime.TotalSeconds - $cpu0) / $sec / $cores, 2)
    GpuPct = [math]::Round((($gpu | Measure-Object -Average).Average), 1)
    PrivateMB = [math]::Round(($priv | Measure-Object -Average).Average); PrivateMaxMB = [math]::Round(($priv | Measure-Object -Maximum).Maximum)
    WorkingSetMB = [math]::Round(($ws | Measure-Object -Average).Average)
    GpuDedicatedMB = [math]::Round($ded); GpuSharedMB = [math]::Round($shr)
    HeapUsedMB = 0; HeapCommittedMB = 0; MetaspaceMB = 0; GcCount = 0; GcMs = 0; Threads = $p.Threads.Count
}
if ($gc1) {
    $out.HeapUsedMB = [math]::Round(($gc1.S0U + $gc1.S1U + $gc1.EU + $gc1.OU) / 1024)
    $out.HeapCommittedMB = [math]::Round(($gc1.S0C + $gc1.S1C + $gc1.EC + $gc1.OC) / 1024)
    $out.MetaspaceMB = [math]::Round($gc1.MC / 1024)
    $out.GcCount = ($gc1.YGC + $gc1.FGC + $gc1.CGC) - ($gc0.YGC + $gc0.FGC + $gc0.CGC)
    $out.GcMs = [math]::Round(1000 * ($gc1.GCT - $gc0.GCT))
}
$row = [pscustomobject]$out; $row
if ($Csv) { $row | Export-Csv $Csv -Append -NoTypeInformation -Encoding UTF8 }
if ($Regions) { & "$PSScriptRoot\regions.ps1" -ProcessId $ProcessId }
