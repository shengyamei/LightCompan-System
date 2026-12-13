# 走查 5D：稍后 10 分钟通知复测（等待 11 分钟，避开 force-stop 清通知）
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
$pkg = 'org.csu.lightcompanion.app'

function Pull($remote, $local) { & $adb pull $remote $local 2>$null | Out-Null }
function Dumpto([string]$name) {
  & $adb shell uiautomator dump /sdcard/ui.xml 2>$null | Out-Null
  Pull '/sdcard/ui.xml' (Join-Path $shots 'ui.xml')
  $raw = [System.IO.File]::ReadAllText((Join-Path $shots 'ui.xml'), [System.Text.Encoding]::UTF8)
  if ($raw -notmatch '<hierarchy') { Write-Host ('DUMP-FAIL ' + $name); return $null }
  [xml]$x = $raw
  $lines = New-Object System.Collections.Generic.List[string]
  foreach ($n in $x.SelectNodes('//node')) {
    $t = $n.text
    $d = $n.'content-desc'
    if (-not [string]::IsNullOrWhiteSpace($t)) { $lines.Add('T|' + $t + '|' + $n.class + '|' + $n.bounds) }
    elseif (-not [string]::IsNullOrWhiteSpace($d)) { $lines.Add('D|' + $d + '|' + $n.class + '|' + $n.bounds) }
  }
  [System.IO.File]::WriteAllLines((Join-Path $shots ($name + '.txt')), $lines, (New-Object System.Text.UTF8Encoding($false)))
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
function TapEdit([object]$x, [int]$idx) {
  $docs = @($x)
  $doc = $docs[-1]
  $edits = @()
  foreach ($n in $doc.SelectNodes('//node')) { if ($n.class -eq 'android.widget.EditText') { $edits += ,$n } }
  if ($edits.Count -le $idx) { Write-Host ('EDIT-MISS ' + $idx); return $false }
  if ($edits[$idx].bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
    $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
    & $adb shell input tap $cx $cy | Out-Null
    Write-Host ('tap edit#' + $idx + ' @' + $cx + ',' + $cy)
    return $true
  }
  return $false
}
function HasText([object]$x, [string]$t) {
  if ($x -eq $null) { return $false }
  $docs = @($x); $doc = $docs[-1]
  foreach ($n in $doc.SelectNodes('//node')) { if ($n.text -eq $t -or $n.'content-desc' -eq $t) { return $true } }
  return $false
}
function SaveNotif([string]$name) {
  $nf = & $adb shell dumpsys notification --noredact 2>$null | Out-String
  [System.IO.File]::WriteAllText((Join-Path $shots ($name + '.txt')), $nf, (New-Object System.Text.UTF8Encoding($false)))
  return ($nf.IndexOf('SnoozeTest3') -ge 0)
}

# 1) 启动 -> 计划页
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 8
& $adb shell input tap 100 2277 | Out-Null
Start-Sleep -Seconds 4
$x = Dumpto 's1-today'
for ($i = 0; $i -lt 4; $i++) {
  if (HasText $x '我的计划') { break }
  & $adb shell input swipe 540 1800 540 900 800 | Out-Null
  Start-Sleep -Milliseconds 1000
  $x = Dumpto ('s1-scroll' + $i)
}
TapNode $x '我的计划' | Out-Null
Start-Sleep -Seconds 5
$x = Dumpto 's2-plans'

# 2) 新建 00:01 SnoozeTest3
TapNode $x '新建' | Out-Null
Start-Sleep -Seconds 2
$x = Dumpto 's3-dialog'
TapEdit $x 1 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input keyevent 123 | Out-Null
for ($i = 0; $i -lt 8; $i++) { & $adb shell input keyevent 67 | Out-Null }
& $adb shell input text '00:01' | Out-Null
Start-Sleep -Milliseconds 500
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1
$x = Dumpto 's4-time-filled'
TapEdit $x 0 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input text 'SnoozeTest3' | Out-Null
Start-Sleep -Milliseconds 500
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1
$x = Dumpto 's5-filled'
TapNode $x '创建' | Out-Null
Start-Sleep -Seconds 4
$x = Dumpto 's6-created'

# 3) 立即提醒 -> 通知
TapNode $x '检查到期并立即提醒' | Out-Null
Start-Sleep -Seconds 6
$has1 = SaveNotif 's7-notif-initial'
Write-Host ('notif-initial=' + $has1)

if (-not $has1) { Write-Output 'E2E-5D ABORT-NO-NOTIF'; return }

# 4) 展开 -> 点稍后 10 分钟
& $adb shell cmd statusbar expand-notifications | Out-Null
Start-Sleep -Seconds 3
$x = Dumpto 's8-shade'
Write-Host ('snooze-action=' + (HasText $x '稍后 10 分钟'))
TapNode $x '稍后 10 分钟' | Out-Null
$clickAt = Get-Date -Format 'HH:mm:ss'
Write-Host ('SNOOZE-CLICKED at ' + $clickAt)
Start-Sleep -Seconds 3
& $adb shell cmd statusbar collapse | Out-Null
Start-Sleep -Seconds 2
$has2 = SaveNotif 's9-notif-snoozed'
Write-Host ('notif-after-snooze=' + $has2)
# 记录排队中的闹钟
& $adb shell dumpsys alarm > (Join-Path $shots 's10-alarms.txt') 2>$null

# 5) 等 11 分钟（整 660 秒）再查
Write-Host ('waiting 630s until ~' + (Get-Date).AddSeconds(660).ToString('HH:mm:ss'))
Start-Sleep -Seconds 630
$has3 = SaveNotif 's11-notif-reborn'
Write-Host ('notif-reborn=' + (SaveNotif 's11b-notif-reborn2'))
if ($has3) {
  & $adb shell cmd statusbar expand-notifications | Out-Null
  Start-Sleep -Seconds 3
  Dumpto 's12-shade-reborn' | Out-Null
  & $adb shell cmd statusbar collapse | Out-Null
}

# 6) 清理：删除 SnoozeTest3 计划卡
$x = Dumpto 's13-plans-clean'
$docs = @($x); $doc = $docs[-1]
$sy = -1
foreach ($n in $doc.SelectNodes('//node')) {
  if ($n.text -like 'SnoozeTest3*' -and $n.bounds -match '\[(\d+),(\d+)\]') { $sy = [int]$matches[2] }
}
Write-Host ('snooze-y=' + $sy)
if ($sy -ge 0) {
  $best = $null; $bestDist = 999999
  foreach ($n in $doc.SelectNodes('//node')) {
    if ($n.text -eq '删除' -and $n.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
      $ny = [int]$matches[2]
      $dd = [Math]::Abs($ny - $sy)
      if ($dd -lt $bestDist) { $bestDist = $dd; $best = $matches[0] }
    }
  }
  if ($best -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
    $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
    & $adb shell input tap $cx $cy | Out-Null
    Write-Host ('tap delete @' + $cx + ',' + $cy)
  }
}
Start-Sleep -Seconds 3
Dumpto 's14-cleaned' | Out-Null
& $adb shell am force-stop $pkg | Out-Null
Write-Output 'E2E-5D DONE'
