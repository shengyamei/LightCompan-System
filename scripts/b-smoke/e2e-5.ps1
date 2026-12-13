# 走查 5：导出分享 + 本周回顾 + 稍后 10 分钟通知
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
$pkg = 'org.csu.lightcompanion.app'
$apk = 'd:\LightCompan-Android\app\build\outputs\apk\debug\app-debug.apk'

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
  return ($nf.IndexOf('SnoozeTest') -ge 0)
}

# ========== 阶段 A：导出数据 -> 分享文件 ==========
& $adb install -r $apk | Out-Null
& $adb reverse tcp:8080 tcp:8080 | Out-Null
& $adb shell am force-stop $pkg | Out-Null
Start-Sleep -Seconds 1
& $adb shell am start -n "$pkg/.MainActivity" | Out-Null
Start-Sleep -Seconds 10
& $adb shell input tap 948 2277 | Out-Null
Start-Sleep -Seconds 5
$x = Dumpto 'q0-profile'

# 滚动到底找"导出数据"
$found = $false
for ($i = 0; $i -lt 8 -and -not $found; $i++) {
  $found = HasText $x '导出数据'
  if (-not $found) {
    & $adb shell input swipe 540 1800 540 700 800 | Out-Null
    Start-Sleep -Milliseconds 1000
    $x = Dumpto ('q1-scroll' + $i)
  }
}
Write-Host ('export-btn=' + $found)
if (-not $found) { Write-Output 'E2E-5 ABORT-EXPORT'; return }
TapNode $x '导出数据' | Out-Null
Start-Sleep -Seconds 5
$x = Dumpto 'q2-export-dialog'
Write-Host ('share-btn=' + (HasText $x '分享文件'))
TapNode $x '分享文件' | Out-Null
Start-Sleep -Seconds 5
$x = Dumpto 'q3-chooser'
$docs = @($x); $doc = $docs[-1]
$chooserTexts = @()
foreach ($n in $doc.SelectNodes('//node')) { if (-not [string]::IsNullOrWhiteSpace($n.text)) { $chooserTexts += $n.text } }
Write-Host ('chooser-title=' + (($chooserTexts | Where-Object { $_ -like '*分享我的数据*' }).Count -gt 0))
[System.IO.File]::WriteAllLines((Join-Path $shots 'q3-chooser-texts.txt'), $chooserTexts, (New-Object System.Text.UTF8Encoding($false)))
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1

# ========== 阶段 B：本周回顾 ==========
& $adb shell input tap 540 2277 | Out-Null
Start-Sleep -Seconds 5
$x = Dumpto 'q4-timeline'
Write-Host ('week-tab=' + (HasText $x '本周回顾'))
TapNode $x '本周回顾' | Out-Null
Start-Sleep -Seconds 5
$x = Dumpto 'q5-week-review'
$docs = @($x); $doc = $docs[-1]
$weekTexts = @()
foreach ($n in $doc.SelectNodes('//node')) { if (-not [string]::IsNullOrWhiteSpace($n.text)) { $weekTexts += $n.text } }
[System.IO.File]::WriteAllLines((Join-Path $shots 'q5-week-texts.txt'), $weekTexts, (New-Object System.Text.UTF8Encoding($false)))
Write-Host ('week-nodes=' + $weekTexts.Count)
TapNode $x '今天' | Out-Null
Start-Sleep -Seconds 2

# ========== 阶段 C：稍后 10 分钟 ==========
# 进计划页：今日 Tab -> 我的计划
& $adb shell input tap 100 2277 | Out-Null
Start-Sleep -Seconds 4
$x = Dumpto 'q6-today'
for ($i = 0; $i -lt 4; $i++) {
  if (HasText $x '我的计划') { break }
  & $adb shell input swipe 540 1800 540 900 800 | Out-Null
  Start-Sleep -Milliseconds 1000
  $x = Dumpto ('q6-scroll' + $i)
}
TapNode $x '我的计划' | Out-Null
Start-Sleep -Seconds 5
$x = Dumpto 'q7-plans'

# 新建计划：00:01 + SnoozeTest
TapNode $x '新建' | Out-Null
Start-Sleep -Seconds 2
$x = Dumpto 'q8-dialog'
TapEdit $x 1 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input keyevent 123 | Out-Null
for ($i = 0; $i -lt 8; $i++) { & $adb shell input keyevent 67 | Out-Null }
& $adb shell input text '00:01' | Out-Null
Start-Sleep -Milliseconds 500
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1
$x = Dumpto 'q9-time-filled'
TapEdit $x 0 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input text 'SnoozeTest' | Out-Null
Start-Sleep -Milliseconds 500
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1
$x = Dumpto 'q10-filled'
TapNode $x '创建' | Out-Null
Start-Sleep -Seconds 4
$x = Dumpto 'q11-created'
$cardHit = (Get-Content (Join-Path $shots 'q11-created.txt') -Encoding UTF8 | Select-String -Pattern 'SnoozeTest').Count -gt 0
Write-Host ('snooze-card=' + $cardHit)

# 立即提醒 -> 通知
TapNode $x '检查到期并立即提醒' | Out-Null
Start-Sleep -Seconds 6
$has1 = SaveNotif 'q12-notif-initial'
Write-Host ('notif-initial=' + $has1)

if ($has1) {
  # 展开通知栏点"稍后 10 分钟"
  & $adb shell cmd statusbar expand-notifications | Out-Null
  Start-Sleep -Seconds 3
  $x = Dumpto 'q13-shade'
  Write-Host ('snooze-action=' + (HasText $x '稍后 10 分钟'))
  TapNode $x '稍后 10 分钟' | Out-Null
  Start-Sleep -Seconds 3
  & $adb shell cmd statusbar collapse | Out-Null
  Start-Sleep -Seconds 2
  $has2 = SaveNotif 'q14-notif-snoozed'
  Write-Host ('notif-after-snooze=' + $has2)
  Write-Host ('SNOOZE-CLICKED waiting 10min at ' + (Get-Date -Format 'HH:mm:ss'))
  Start-Sleep -Seconds 610
  $has3 = SaveNotif 'q15-notif-reborn'
  Write-Host ('notif-reborn=' + $has3)
  & $adb shell cmd statusbar expand-notifications | Out-Null
  Start-Sleep -Seconds 3
  Dumpto 'q16-shade-reborn' | Out-Null
  & $adb shell cmd statusbar collapse | Out-Null
} else {
  Write-Host 'NO-INITIAL-NOTIFICATION'
}

# 清理：删除 SnoozeTest 计划卡
$x = Dumpto 'q17-plans-clean'
$docs = @($x); $doc = $docs[-1]
$sy = -1
foreach ($n in $doc.SelectNodes('//node')) {
  if ($n.text -like 'SnoozeTest*' -and $n.bounds -match '\[(\d+),(\d+)\]') { $sy = [int]$matches[2] }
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
Dumpto 'q18-cleaned' | Out-Null
& $adb shell am force-stop $pkg | Out-Null
Write-Output 'E2E-5 DONE'
