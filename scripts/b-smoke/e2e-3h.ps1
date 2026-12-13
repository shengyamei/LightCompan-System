# 走查 3H：适配验证 - 深色模式 / 大字号 / 小屏
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'

function Pull($remote, $local) { & $adb pull $remote $local 2>$null | Out-Null }
function Grab([string]$name) {
  & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
  Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Host ('DUMP-FAIL ' + $name); return }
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
}

# 1) 深色模式
& $adb shell cmd uimode night yes | Out-Null
Start-Sleep -Seconds 4
Grab 'h1-dark'
& $adb shell cmd uimode night no | Out-Null
Start-Sleep -Seconds 3

# 2) 大字号 1.3
& $adb shell settings put system font_scale 1.3 | Out-Null
Start-Sleep -Seconds 4
Grab 'h2-font13'

# 3) 小屏 720x1280（叠加在 1.3 字号上，最极端）
& $adb shell wm size 720x1280 | Out-Null
& $adb shell wm density 320 | Out-Null
Start-Sleep -Seconds 5
Grab 'h3-small'

# 恢复
& $adb shell wm size reset | Out-Null
& $adb shell wm density reset | Out-Null
& $adb shell settings put system font_scale 1.0 | Out-Null
Start-Sleep -Seconds 3
Write-Output 'E2E-3H DONE'
