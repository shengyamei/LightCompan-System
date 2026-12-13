# 走查 3G：离线入队 -> 队列落盘 -> 恢复补传（修复 Grab 返回值污染 + 坐标动态获取）
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
$pkg = 'org.csu.lightcompanion.app'

function Pull($remote, $local) { & $adb pull $remote $local 2>$null | Out-Null }
function Grab([string]$name) {
  & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
  Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Host ('DUMP-FAIL ' + $name); return $null }
  [xml]$x = $raw
  $lines = New-Object System.Collections.Generic.List[string]
  foreach ($n in $x.SelectNodes('//node')) {
    $t = $n.text
    $d = $n.'content-desc'
    if (-not [string]::IsNullOrWhiteSpace($t)) { $lines.Add('T|' + $t + '|' + $n.bounds) }
    elseif (-not [string]::IsNullOrWhiteSpace($d)) { $lines.Add('D|' + $d + '|' + $n.bounds) }
  }
  [System.IO.File]::WriteAllLines((Join-Path $shots ($name + '.txt')), $lines, (New-Object System.Text.UTF8Encoding($false)))
  & $adb shell screencap -p /sdcard/s.png | Out-Null
  Pull '/sdcard/s.png' (Join-Path $shots ($name + '.png'))
  Write-Host ('dump: ' + $name + ' nodes=' + $lines.Count)
  return ,$x   # 逗号防止 PowerShell 展开为数组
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

# 1) 断网 + 重启（今日页回到顶部）
& $adb reverse --remove tcp:8080 | Out-Null
& $adb shell am force-stop $pkg | Out-Null
Start-Sleep -Seconds 2
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 9
$x = Grab 'g1-offline-top'
TapNode $x '10 秒记录' | Out-Null
Start-Sleep -Seconds 3

# 2) 记录页滚到底，点完成记录
& $adb shell input swipe 540 1600 540 900 900 | Out-Null
Start-Sleep -Milliseconds 1200
& $adb shell input swipe 540 1600 540 900 900 | Out-Null
Start-Sleep -Seconds 2
$x = Grab 'g2-record-bottom'
TapNode $x '完成记录' | Out-Null
Start-Sleep -Seconds 6
Grab 'g3-after-submit' | Out-Null

# 3) 检查离线队列是否落盘
Write-Host '=== lc_offline.xml ==='
& $adb shell run-as $pkg ls shared_prefs 2>$null

# 4) 恢复网络，回到顶部点刷新
& $adb reverse tcp:8080 tcp:8080 | Out-Null
& $adb shell input swipe 540 700 540 2000 500 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input swipe 540 700 540 2000 500 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input swipe 540 700 540 2000 500 | Out-Null
Start-Sleep -Seconds 2
$x = Grab 'g4-top-online'
TapNode $x '刷新' | Out-Null
Start-Sleep -Seconds 12
Grab 'g5-flushed' | Out-Null

Write-Output 'E2E-3G DONE'
