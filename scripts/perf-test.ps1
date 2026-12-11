#requires -Version 5.1
<#
LightCompan module C performance test (perf-test v1.0).

Measures per-request latency for the local-first chain (rules + templates), because
the product promise is that the main path stays usable without the LLM. By default
the script switches the LLM offline before measuring and restores it afterwards.

Scenarios:
  score.today          GET  /api/score/today
  suggestions          GET  /api/suggestions
  safety.check         POST /api/safety/check
  ai.status            GET  /api/ai/status
  insights.assoc       GET  /api/insights/associations?days=14

Usage:
  powershell -ExecutionPolicy Bypass -File scripts/perf-test.ps1
  powershell -ExecutionPolicy Bypass -File scripts/perf-test.ps1 -Iterations 50 -MaxP95Ms 200 -SkipOffline

Output: per-scenario min/avg/p95/max (ms). Exit 0 if every p95 <= MaxP95Ms, else 1.
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [int]$Iterations = 30,
    [int]$Warmup = 3,
    [int]$MaxP95Ms = 300,
    [switch]$SkipOffline
)

$ErrorActionPreference = "Stop"
$script:token = $null

function Invoke-Api {
    param(
        [string]$Method,
        [string]$Path,
        $Body = $null,
        [bool]$Auth = $true,
        [int]$TimeoutSec = 60
    )
    $headers = @{}
    if ($Auth -and $script:token) { $headers["Authorization"] = "Bearer $($script:token)" }
    $uri = "$BaseUrl$Path"
    if ($null -ne $Body) {
        $json = $Body | ConvertTo-Json -Depth 10 -Compress
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($json)
        return Invoke-RestMethod -Uri $uri -Method $Method -Headers $headers -Body $bytes `
            -ContentType "application/json; charset=utf-8" -TimeoutSec $TimeoutSec
    }
    return Invoke-RestMethod -Uri $uri -Method $Method -Headers $headers -TimeoutSec $TimeoutSec
}

function Measure-Scenario {
    param([string]$Name, [string]$Method, [string]$Path, $Body = $null)
    for ($i = 0; $i -lt $Warmup; $i++) {
        Invoke-Api $Method $Path $Body | Out-Null
    }
    $durations = New-Object System.Collections.Generic.List[double]
    for ($i = 0; $i -lt $Iterations; $i++) {
        $sw = [System.Diagnostics.Stopwatch]::StartNew()
        $r = Invoke-Api $Method $Path $Body
        $sw.Stop()
        if ($r.code -ne 0) { throw "$Name returned code $($r.code)" }
        $durations.Add($sw.Elapsed.TotalMilliseconds)
    }
    $sorted = $durations | Sort-Object
    $p95Index = [Math]::Ceiling(0.95 * $sorted.Count) - 1
    $avg = ($durations | Measure-Object -Average).Average
    [pscustomobject]@{
        Scenario = $Name
        Count    = $Iterations
        MinMs    = [Math]::Round($sorted[0], 1)
        AvgMs    = [Math]::Round($avg, 1)
        P95Ms    = [Math]::Round($sorted[$p95Index], 1)
        MaxMs    = [Math]::Round($sorted[$sorted.Count - 1], 1)
    }
}

Write-Host "LightCompan module C perf test -> $BaseUrl (iterations=$Iterations, warmup=$Warmup)" -ForegroundColor Cyan

$login = Invoke-Api POST "/api/auth/login" @{ account = "demo"; password = "123456" } $false
if ($login.code -ne 0) { throw "login failed: $($login.message)" }
$script:token = $login.data.token

$offlineSwitched = $false
if (-not $SkipOffline) {
    $off = Invoke-Api POST "/api/admin/offline?enabled=true" $null
    $offlineSwitched = ($off.code -eq 0 -and $off.data.llmOffline -eq $true)
    if (-not $offlineSwitched) { throw "failed to switch LLM offline" }
    Write-Host "LLM switched offline for local-path measurement" -ForegroundColor DarkGray
}

$rows = New-Object System.Collections.ArrayList
try {
    [void]$rows.Add((Measure-Scenario "score.today"    GET  "/api/score/today"))
    [void]$rows.Add((Measure-Scenario "suggestions"    GET  "/api/suggestions"))
    [void]$rows.Add((Measure-Scenario "safety.check"   POST "/api/safety/check" @{ text = "今天有点累，但整体还行" }))
    [void]$rows.Add((Measure-Scenario "ai.status"      GET  "/api/ai/status"))
    [void]$rows.Add((Measure-Scenario "insights.assoc" GET  "/api/insights/associations?days=14"))
} finally {
    if ($offlineSwitched) {
        try { Invoke-Api POST "/api/admin/offline?enabled=false" $null | Out-Null } catch { }
    }
}

Write-Host ""
$rows | Format-Table -AutoSize | Out-String | Write-Host

$over = @($rows | Where-Object { $_.P95Ms -gt $MaxP95Ms })
if ($over.Count -gt 0) {
    Write-Host ("FAIL: {0} scenario(s) exceeded p95 threshold {1} ms" -f $over.Count, $MaxP95Ms) -ForegroundColor Red
    exit 1
}
Write-Host ("PASS: all scenarios p95 <= {0} ms" -f $MaxP95Ms) -ForegroundColor Green
exit 0
