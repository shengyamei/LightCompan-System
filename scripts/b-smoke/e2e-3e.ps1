# 走查 3E：断网提交记录入队 -> 恢复网络 -> 验证"已补传"
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
$pkg = 'org.csu.lightcompanion.app'

function Pull($remote, $local) { & $adb pull $remote $local 2>$null | Out-Null }
function DumpNodes([string]$name) {
  $ok = $false
  $raw = ''
  for ($i = 0; $i -lt 4 -and -not $ok; $i++) {
    & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
    Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
    $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
    if ($raw -match '<hierarchy') { $ok = $true } else { Start-Sleep -Seconds 1 }
  }
  if (-not $ok) { Write-Output ('DUMP-FAIL ' + $name); return $null }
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

# 1) 记录页滚到底找"完成记录"
& $adb shell input swipe 540 1900 540 700 400 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input swipe 540 1900 540 700 400 | Out-Null
Start-Sleep -Milliseconds 1200
$x = DumpNodes 'e1-record-bottom'
if ($x -ne $null) { TapNode $x '完成记录' | Out-Null }
Start-Sleep -Seconds 3
DumpNodes 'e2-after-submit'

# 2) 恢复网络并刷新今日
& $adb reverse tcp:8080 tcp:8080 | Out-Null
Start-Sleep -Seconds 1
& $adb shell input tap 962 168 | Out-Null
Start-Sleep -Seconds 9
DumpNodes 'e3-flushed'

Write-Output 'E2E-3E DONE'
