# 端到端走查 2：adb reverse 通道 + 改服务器地址 + 登录 + 五页面
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'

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
    $cx = ([int]$matches[1] + [int]$matches[3]) / 2
    $cy = ([int]$matches[2] + [int]$matches[4]) / 2
    & $adb shell input tap $cx $cy | Out-Null
    Write-Output ('tap: ' + $t)
  }
}

$rev = (& $adb reverse tcp:8080 tcp:8080) -join ''
Write-Output ('reverse: ' + $rev)

# 点服务器地址输入框（登录页固定位置）
& $adb shell input tap 540 834 | Out-Null
Start-Sleep -Milliseconds 600
& $adb shell input keyevent 123 | Out-Null
for ($i = 0; $i -lt 40; $i++) { & $adb shell input keyevent 67 | Out-Null }
& $adb shell input text 'http://127.0.0.1:8080/' | Out-Null
& $adb shell input keyevent 29 | Out-Null
& $adb shell input keyevent 44 | Out-Null
& $adb shell input keyevent 37 | Out-Null
& $adb shell input text '/' | Out-Null
Start-Sleep -Milliseconds 500
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Milliseconds 500
DumpNodes '01-login-edited'

TapText '登录'
Start-Sleep -Seconds 6
DumpNodes '02-today'

TapText '建议'
Start-Sleep -Seconds 4
DumpNodes '03-suggestions'

TapText '时间线'
Start-Sleep -Seconds 4
DumpNodes '04-timeline'

TapText '兴趣'
Start-Sleep -Seconds 4
DumpNodes '05-interests'

TapText '我的'
Start-Sleep -Seconds 4
DumpNodes '06-profile'

TapText '今日'
Start-Sleep -Seconds 3
TapText '10 秒记录'
Start-Sleep -Seconds 3
DumpNodes '08-record'
TapText '关闭'
Start-Sleep -Seconds 2

TapText '我的计划'
Start-Sleep -Seconds 4
DumpNodes '09-plans'
TapText '关闭'
Start-Sleep -Seconds 1

Write-Output 'E2E-2 DONE'
