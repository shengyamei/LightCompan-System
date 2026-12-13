# 走查 3I：通知验证 - 计划页"检查到期并立即提醒" -> 检查通知栏
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
$pkg = 'org.csu.lightcompanion.app'

function Pull($remote, $local) { & $adb pull $remote $local 2>$null | Out-Null }
function Grab([string]$name) {
  & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
  Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Host ('DUMP-FAIL ' + $name); return $null }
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
  return ,$x
}
function TapNode([object]$x, [string]$t) {
  if ($x -eq $null) { Write-Host ('TAP-NULL ' + $t); return $false }
  $doc = $x
  if ($x -is [array]) { $doc = $x[-1] }
  foreach ($n in $doc.SelectNodes('//node')) {
    if ($n.text -eq $t -or $n.'content-desc' -eq $t) {
      if ($n.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
        $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
        $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
        & $adb shell input tap $cx $cy | Out-Null
        Write-Host ('tap: ' + $t + ' @' + $cx + ',' + $cy)
        return $true
      }
    }
  }
  Write-Host ('TAP-MISS ' + $t)
  return $false
}

& $adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS 2>$null | Out-Null

# 1) 进计划页
$x = Grab 'i1-today'
TapNode $x '我的计划' | Out-Null
Start-Sleep -Seconds 4
$x = Grab 'i2-plans'

# 2) 点"检查到期并立即提醒"
TapNode $x '检查到期并立即提醒' | Out-Null
Start-Sleep -Seconds 4

# 3) 检查通知栏
Write-Host '=== notifications ==='
$nf = & $adb shell dumpsys notification --noredact 2>$null | Out-String
$idx = $nf.IndexOf('org.csu.lightcompanion')
if ($idx -ge 0) {
  $seg = $nf.Substring([Math]::Max(0, $idx - 200), [Math]::Min(3000, $nf.Length - [Math]::Max(0, $idx - 200)))
  [System.IO.File]::WriteAllText((Join-Path $shots 'i3-notifications.txt'), $seg, (New-Object System.Text.UTF8Encoding($false)))
  Write-Host 'NOTIFICATION-FOUND'
} else {
  Write-Host 'NOTIFICATION-NONE'
}

# 4) 下拉通知栏截图确认
& $adb shell cmd statusbar expand-notifications | Out-Null
Start-Sleep -Seconds 3
& $adb shell screencap -p /sdcard/n.png | Out-Null
Pull '/sdcard/n.png' (Join-Path $shots 'i4-shade.png')
& $adb shell cmd statusbar collapse | Out-Null
Write-Output 'E2E-3I DONE'
