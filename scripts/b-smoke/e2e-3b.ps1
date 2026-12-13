# 走查 3B：修正输入方式后重新登录（整串 input text，不用 keyevent 输字母）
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
  & $adb shell uiautomator dump /sdcard/ui2.xml 2>$null | Out-Null
  Pull '/sdcard/ui2.xml' (Join-Path $shots 'ui2.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui2.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Output ('TAP-NODUMP ' + $t); return }
  [xml]$x = $raw
  foreach ($n in $x.SelectNodes('//node')) {
    if ($n.text -eq $t -or $n.'content-desc' -eq $t) {
      if ($n.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
        $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
        $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
        & $adb shell input tap $cx $cy | Out-Null
        Write-Output ('tap: ' + $t + ' @' + $cx + ',' + $cy)
        return
      }
    }
  }
  Write-Output ('TAP-MISS ' + $t)
}

& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 3

# 点服务器地址输入框（bounds 63,743 起），清空后整串输入
& $adb shell input tap 540 830 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input keyevent 123 | Out-Null
for ($i = 0; $i -lt 45; $i++) { & $adb shell input keyevent 67 | Out-Null }
& $adb shell input text 'http://127.0.0.1:8080/api/' | Out-Null
Start-Sleep -Milliseconds 600
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Milliseconds 800
DumpNodes 'b1-url'

TapText '登录'
Start-Sleep -Seconds 9
DumpNodes 'b2-today'
Write-Output 'E2E-3B DONE'
