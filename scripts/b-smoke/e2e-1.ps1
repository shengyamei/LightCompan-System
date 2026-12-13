# 端到端走查 1：登录 + 五个主页面，UI 树落盘到 tools/shots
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

# 预授权通知权限，避免系统弹窗挡住流程
& $adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS 2>$null | Out-Null
& $adb shell am force-stop $pkg | Out-Null
Start-Sleep -Seconds 2
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 6

DumpNodes '00-start'
TapText 'Allow' | Out-Null
TapText '允许' | Out-Null

TapText '登录'
Start-Sleep -Seconds 5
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

& $adb logcat -d -t 400 2>$null | Select-String -Pattern 'FATAL|AndroidRuntime.*Exception' | ForEach-Object { $_.Line } | Out-File -Encoding utf8 (Join-Path $shots 'logcat-crash.txt')
Write-Output 'E2E-1 DONE'
