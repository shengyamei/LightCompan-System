# 走查 3F：离线验证（重启避开 keep-alive）
#  1) 断网 + 重启 -> 今日页应显示"离线数据 · 更新于"
#  2) 断网提交记录 -> 入队 + 自动关闭
#  3) 恢复网络刷新 -> 应显示"已补传 1 条离线记录"
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
$pkg = 'org.csu.lightcompanion.app'

function Pull($remote, $local) { & $adb pull $remote $local 2>$null | Out-Null }
function Grab([string]$name) {
  & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
  Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Output ('DUMP-FAIL ' + $name); return $null }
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
  Write-Output ('dump: ' + $name + ' nodes=' + $lines.Count)
  return $x
}
function TapNode([object]$x, [string]$t) {
  foreach ($n in $x.SelectNodes('//node')) {
    if ($n.text -eq $t -or $n.'content-desc' -eq $t) {
      if ($n.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
        $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
        $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
        & $adb shell input tap $cx $cy | Out-Null
        Write-Output ('tap: ' + $t + ' @' + $cx + ',' + $cy)
        return $true
      }
    }
  }
  Write-Output ('TAP-MISS ' + $t)
  return $false
}

# 1) 断网 + 重启
& $adb reverse --remove tcp:8080 | Out-Null
& $adb shell am force-stop $pkg | Out-Null
Start-Sleep -Seconds 2
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 9
Grab 'f1-offline-relaunch' | Out-Null

# 2) 断网提交记录（慢滑到底，等静止后点）
& $adb shell input tap 285 1895 | Out-Null
Start-Sleep -Seconds 3
& $adb shell input swipe 540 1600 540 900 900 | Out-Null
Start-Sleep -Milliseconds 1200
& $adb shell input swipe 540 1600 540 900 900 | Out-Null
Start-Sleep -Seconds 2
$x = Grab 'f2-record-bottom'
if ($x -ne $null) { TapNode $x '完成记录' | Out-Null }
Start-Sleep -Seconds 6
Grab 'f3-after-offline-submit' | Out-Null

# 3) 恢复网络 -> 刷新 -> 应显示已补传
& $adb reverse tcp:8080 tcp:8080 | Out-Null
Start-Sleep -Seconds 1
& $adb shell input tap 962 168 | Out-Null
Start-Sleep -Seconds 12
Grab 'f4-flushed' | Out-Null

Write-Output 'E2E-3F DONE'
