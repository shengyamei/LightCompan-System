# 走查 6B：补测记录页滚动提交 + 我的页滚动 + 横屏时间线（正确 Tab 坐标）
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

# 1) 记录页：进入 -> 慢速滚动到"完成记录" -> 提交
& $adb shell input tap 108 2277 | Out-Null; Start-Sleep -Seconds 3
$x = Dumpto 'v1-today'
TapNode $x '10 秒记录' | Out-Null
Start-Sleep -Seconds 4
$x = Dumpto 'v2-record'
$found = HasText $x '完成记录'
for ($i = 0; $i -lt 5 -and -not $found; $i++) {
  & $adb shell input swipe 540 1900 540 900 900 | Out-Null
  Start-Sleep -Milliseconds 1200
  $x = Dumpto ('v2-scroll' + $i)
  $found = HasText $x '完成记录'
}
Write-Host ('finish-btn=' + $found)
if ($found) {
  TapNode $x '完成记录' | Out-Null
  Start-Sleep -Seconds 5
  $x = Dumpto 'v3-submitted'
  Write-Host ('back-today=' + (HasText $x '今日状态'))
}

# 2) 时间线：删除最新一条状态记录（第一个删除按钮）
& $adb shell input tap 540 2277 | Out-Null; Start-Sleep -Seconds 4
$x = Dumpto 'v4-timeline'
$docs = @($x); $doc = $docs[-1]
$firstDel = $null
foreach ($n in $doc.SelectNodes('//node')) {
  if ($n.text -eq '删除' -and $n.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') { $firstDel = $matches[0]; break }
}
if ($firstDel -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
  $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
  $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
  & $adb shell input tap $cx $cy | Out-Null
  Write-Host ('tap delete @' + $cx + ',' + $cy)
  Start-Sleep -Seconds 3
}
Dumpto 'v5-clean' | Out-Null

# 3) 我的页：滚动到"演示与运维"
& $adb shell input tap 972 2277 | Out-Null; Start-Sleep -Seconds 4
$x = Dumpto 'v6-profile-top'
$found = HasText $x '演示与运维'
for ($i = 0; $i -lt 4 -and -not $found; $i++) {
  & $adb shell input swipe 540 1900 540 700 800 | Out-Null
  Start-Sleep -Milliseconds 1000
  $x = Dumpto ('v6-scroll' + $i)
  $found = HasText $x '演示与运维'
}
Write-Host ('ops-section=' + $found)

# 4) 横屏：时间线（Tab 实际在 y≈957）
& $adb shell settings put system accelerometer_rotation 0 | Out-Null
& $adb shell settings put system user_rotation 1 | Out-Null
Start-Sleep -Seconds 4
& $adb shell input tap 1200 957 | Out-Null
Start-Sleep -Seconds 3
$x = Dumpto 'v7-landscape-timeline'
Write-Host ('land-timeline=' + (HasText $x '本周回顾'))
& $adb shell input tap 232 957 | Out-Null
Start-Sleep -Seconds 3
Dumpto 'v8-landscape-today' | Out-Null

# 5) 恢复竖屏
& $adb shell settings put system user_rotation 0 | Out-Null
& $adb shell settings put system accelerometer_rotation 1 | Out-Null
Start-Sleep -Seconds 3
Dumpto 'v9-restored' | Out-Null
Write-Output 'E2E-6B DONE'
