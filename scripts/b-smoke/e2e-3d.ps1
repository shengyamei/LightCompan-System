# 走查 3D：我的页滚动看运维按钮 -> 断网离线兜底 -> 恢复补传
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
  if (-not $ok) { Write-Output ('DUMP-FAIL ' + $name); return }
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
}

# 1) 我的页向下滚动找运维按钮
& $adb shell input tap 1010 2277 | Out-Null
Start-Sleep -Seconds 3
& $adb shell input swipe 540 1900 540 700 400 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input swipe 540 1900 540 700 400 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input swipe 540 1900 540 700 400 | Out-Null
Start-Sleep -Milliseconds 1200
DumpNodes 'd1-profile-bottom'

# 2) 回到今日，断网后刷新 -> 应有离线缓存横幅
& $adb reverse --remove tcp:8080 | Out-Null
& $adb shell input tap 135 2277 | Out-Null
Start-Sleep -Seconds 4
& $adb shell input tap 962 168 | Out-Null
Start-Sleep -Seconds 5
DumpNodes 'd2-offline-today'

# 3) 断网提交一条记录（默认值一键完成）
& $adb shell input tap 285 1895 | Out-Null
Start-Sleep -Seconds 2
DumpNodes 'd3-record-open'
Write-Output 'E2E-3D-PART1 DONE'
