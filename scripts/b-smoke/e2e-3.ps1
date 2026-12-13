# 端到端走查 3：装新包 -> 清数据 -> 登录(127.0.0.1) -> 五页面 -> 重启保持登录
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
$pkg = 'org.csu.lightcompanion.app'
$apk = 'd:\LightCompan-Android\app\build\outputs\apk\debug\app-debug.apk'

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

function TapText([string]$t) {
  & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
  Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Output ('TAP-NODUMP ' + $t); return }
  [xml]$x = $raw
  $node = $null
  foreach ($n in $x.SelectNodes('//node')) {
    if ($n.text -eq $t -or $n.'content-desc' -eq $t) { $node = $n; break }
  }
  if ($node -eq $null) { Write-Output ('TAP-MISS ' + $t); return }
  if ($node.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
    $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
    & $adb shell input tap $cx $cy | Out-Null
    Write-Output ('tap: ' + $t + ' @' + $cx + ',' + $cy)
  }
}

& $adb install -r $apk
& $adb shell pm clear $pkg | Out-Null
& $adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS 2>$null | Out-Null
& $adb reverse tcp:8080 tcp:8080 | Out-Null
start-sleep -Seconds 1
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 7

& $adb shell input tap 540 834 | Out-Null
Start-Sleep -Milliseconds 700
& $adb shell input keyevent 123 | Out-Null
for ($i = 0; $i -lt 40; $i++) { & $adb shell input keyevent 67 | Out-Null }
& $adb shell input text 'http://127.0.0.1:8080/' | Out-Null
& $adb shell input keyevent 29 | Out-Null
& $adb shell input keyevent 44 | Out-Null
& $adb shell input keyevent 37 | Out-Null
& $adb shell input text '/' | Out-Null
Start-Sleep -Milliseconds 500
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Milliseconds 600
DumpNodes 'a1-login'

TapText '登录'
Start-Sleep -Seconds 7
DumpNodes 'a2-today'

TapText '建议'
Start-Sleep -Seconds 7
DumpNodes 'a3-suggestions'

TapText '时间线'
Start-Sleep -Seconds 5
DumpNodes 'a4-timeline'

TapText '兴趣'
Start-Sleep -Seconds 6
DumpNodes 'a5-interests'

TapText '我的'
Start-Sleep -Seconds 5
DumpNodes 'a6-profile'

# 重启验证：token 与 baseUrl 是否恢复
& $adb shell am force-stop $pkg | Out-Null
Start-Sleep -Seconds 2
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 7
DumpNodes 'a7-relaunch'

Write-Output 'E2E-3 DONE'
