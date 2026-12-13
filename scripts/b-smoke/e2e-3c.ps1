# 走查 3C：建议/时间线/兴趣/我的 逐页 dump + 重启保持登录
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
function TapAt([int]$x, [int]$y, [string]$label) {
  & $adb shell input tap $x $y | Out-Null
  Write-Output ('tap: ' + $label + ' @' + $x + ',' + $y)
}

# 底部 Tab 中心坐标（1080x2400）：今日135/建议360/时间线580/兴趣800/我的1010，y=2277
TapAt 360 2277 '建议'
Start-Sleep -Seconds 6
DumpNodes 'c1-suggestions'

TapAt 580 2277 '时间线'
Start-Sleep -Seconds 5
DumpNodes 'c2-timeline'

TapAt 800 2277 '兴趣'
Start-Sleep -Seconds 5
DumpNodes 'c3-interests'

TapAt 1010 2277 '我的'
Start-Sleep -Seconds 5
DumpNodes 'c4-profile'

# 重启：验证 token + baseUrl 持久化（patch-d）
& $adb shell am force-stop $pkg | Out-Null
Start-Sleep -Seconds 3
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 8
DumpNodes 'c5-relaunch'

Write-Output 'E2E-3C DONE'
