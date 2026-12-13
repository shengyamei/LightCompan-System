# 走查 3A：装包 -> 清数据 -> 登录(127.0.0.1)
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
$pkg = 'org.csu.lightcompanion.app'
$apk = 'd:\LightCompan-Android\app\build\outputs\apk\debug\app-debug.apk'

function Pull($remote, $local) { & $adb pull $remote $local 2>$null | Out-Null }
function DumpNodes([string]$name) {
  & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
  Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Output ('DUMP-FAIL ' + $name); return }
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
  Write-Output ('dump: ' + $name)
}
function TapText([string]$t) {
  & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
  Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Output ('TAP-NODUMP ' + $t); return }
  [xml]$x = $raw
  $node = $null
  foreach ($n in $x.SelectNodes('//node')) { if ($n.text -eq $t -or $n.'content-desc' -eq $t) { $node = $n; break } }
  if ($node -eq $null) { Write-Output ('TAP-MISS ' + $t); return }
  if ($node.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
    $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
    & $adb shell input tap $cx $cy | Out-Null
    Write-Output ('tap: ' + $t)
  }
}

& $adb install -r $apk
& $adb shell pm clear $pkg | Out-Null
& $adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS 2>$null | Out-Null
& $adb reverse tcp:8080 tcp:8080 | Out-Null
Start-Sleep -Seconds 1
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 7
Write-Output 'launched'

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
Start-Sleep -Seconds 8
DumpNodes 'a2-today'
Write-Output 'E2E-3A DONE'
