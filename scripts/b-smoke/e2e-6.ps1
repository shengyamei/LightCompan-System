# 走查 6：1080x2400/420dpi 五页复核 + 记录流程 + 横屏适配
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
$pkg = 'org.csu.lightcompanion.app'

function Pull($remote, $local) { & $adb pull $remote $local 2>$null | Out-Null }
function Dumpto([string]$name) {
  & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
  Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Host ('DUMP-FAIL ' + $name); return $null }
  [xml]$x = $raw
  $lines = New-Object System.Collections.Generic.List[string]
  foreach ($n in $x.SelectNodes('//node')) {
    $t = $n.text
    $d = $n.'content-desc'
    if (-not [string]::IsNullOrWhiteSpace($t)) { $lines.Add('T|' + $t + '|' + $n.class + '|' + $n.bounds) }
    elseif (-not [string]::IsNullOrWhiteSpace($d)) { $lines.Add('D|' + $d + '|' + $n.class + '|' + $n.bounds) }
  }
  [System.IO.File]::WriteAllLines((Join-Path $shots ($name + '.txt')), $lines, (New-Object System.Text.UTF8Encoding($false)))
  Write-Host ('dump: ' + $name + ' nodes=' + $lines.Count)
  return ,$x
}
function TapNode([object]$x, [string]$t) {
  if ($x -eq $null) { Write-Host ('TAP-NULL ' + $t); return $false }
  $doc = $x
  if ($x -is [array]) { $doc = $x[-1] }
  foreach ($n in $doc.SelectNodes('//node')) {
    if ($n.text -eq $t -or $n.'content-desc' -eq $t) {
      if ($n.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
        $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
        $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
        & $adb shell input tap $cx $cy | Out-Null
        Write-Host ('tap: ' + $t + ' @' + $cx + ',' + $cy)
        return $true
      }
    }
  }
  Write-Host ('TAP-MISS ' + $t)
  return $false
}
function HasText([object]$x, [string]$t) {
  if ($x -eq $null) { return $false }
  $docs = @($x); $doc = $docs[-1]
  foreach ($n in $doc.SelectNodes('//node')) { if ($n.text -eq $t -or $n.'content-desc' -eq $t) { return $true } }
  return $false
}

# 0) 干净启动
& $adb shell am force-stop $pkg | Out-Null
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 9

# 1) 五页复核（1080x2400：Tab 中心 x=108/324/540/756/972, y=2277）
& $adb shell input tap 108 2277 | Out-Null; Start-Sleep -Seconds 3
$x = Dumpto 'w1-today'
Write-Host ('today-ok=' + (HasText $x '今日状态'))
& $adb shell input tap 324 2277 | Out-Null; Start-Sleep -Seconds 3
$x = Dumpto 'w2-suggestions'
Write-Host ('sugg-ok=' + ((HasText $x '换一批') -or (HasText $x '选它')))
& $adb shell input tap 540 2277 | Out-Null; Start-Sleep -Seconds 3
$x = Dumpto 'w3-timeline'
Write-Host ('timeline-ok=' + (HasText $x '本周回顾'))
& $adb shell input tap 756 2277 | Out-Null; Start-Sleep -Seconds 3
$x = Dumpto 'w4-interests'
Write-Host ('interests-ok=' + (HasText $x '兴趣探索'))
& $adb shell input tap 972 2277 | Out-Null; Start-Sleep -Seconds 3
$x = Dumpto 'w5-profile'
Write-Host ('profile-ok=' + (HasText $x '演示与运维'))

# 2) 记录流程：今日 -> 10 秒记录 -> 完成记录
& $adb shell input tap 108 2277 | Out-Null; Start-Sleep -Seconds 3
$x = Dumpto 'w6-today2'
TapNode $x '10 秒记录' | Out-Null
Start-Sleep -Seconds 4
$x = Dumpto 'w7-record'
Write-Host ('record-page=' + (HasText $x '完成记录'))
TapNode $x '完成记录' | Out-Null
Start-Sleep -Seconds 5
$x = Dumpto 'w8-done'
Write-Host ('back-today=' + (HasText $x '今日状态'))

# 3) 删除刚建的状态记录（时间线最新一条）
& $adb shell input tap 540 2277 | Out-Null; Start-Sleep -Seconds 3
$x = Dumpto 'w9-timeline2'
$docs = @($x); $doc = $docs[-1]
$best = $null
foreach ($n in $doc.SelectNodes('//node')) {
  if ($n.text -eq '删除' -and $n.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $best = $matches[0]
    if ($best) { break }
  }
}
if ($best -and $best -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
  $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
  $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
  & $adb shell input tap $cx $cy | Out-Null
  Write-Host ('tap first delete @' + $cx + ',' + $cy)
  Start-Sleep -Seconds 3
}
Dumpto 'w10-timeline-clean' | Out-Null

# 4) 横屏：今日页 + 时间线页
& $adb shell settings put system accelerometer_rotation 0 | Out-Null
& $adb shell settings put system user_rotation 1 | Out-Null
Start-Sleep -Seconds 4
& $adb shell input tap 240 1035 | Out-Null
Start-Sleep -Seconds 3
$x = Dumpto 'w11-landscape-today'
Write-Host ('land-today=' + (HasText $x '今日状态'))
& $adb shell input tap 1200 1035 | Out-Null
Start-Sleep -Seconds 3
$x = Dumpto 'w12-landscape-timeline'
Write-Host ('land-timeline=' + (HasText $x '本周回顾'))

# 5) 恢复竖屏
& $adb shell settings put system user_rotation 0 | Out-Null
& $adb shell settings put system accelerometer_rotation 1 | Out-Null
Start-Sleep -Seconds 3
Dumpto 'w13-restored' | Out-Null
Write-Output 'E2E-6 DONE'
