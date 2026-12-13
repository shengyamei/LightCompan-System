# 走查 3J：新建 00:05 计划 -> 检查到期 -> 通知弹出验证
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

# 1) 打开新建对话框
$x = Dumpto 'j1-plans'
TapNode $x '新建' | Out-Null
Start-Sleep -Seconds 2
$x = Dumpto 'j2-add-dialog'

# 2) 填标题（英文避免输入法编码问题）
$edits = @()
foreach ($n in $x.SelectNodes('//node')) {
  if ($n.class -eq 'android.widget.EditText') { $edits += ,$n }
}
Write-Host ('edit count=' + $edits.Count)
if ($edits.Count -ge 2) {
  $b0 = $edits[0].bounds
  if ($b0 -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2); $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
    & $adb shell input tap $cx $cy | Out-Null
    Start-Sleep -Milliseconds 600
    & $adb shell input text 'Test walk' | Out-Null
  }
  Start-Sleep -Milliseconds 500
  $b1 = $edits[1].bounds
  if ($b1 -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2); $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
    & $adb shell input tap $cx $cy | Out-Null
    Start-Sleep -Milliseconds 600
    & $adb shell input keyevent 123 | Out-Null
    for ($i = 0; $i -lt 8; $i++) { & $adb shell input keyevent 67 | Out-Null }
    & $adb shell input text '00:05' | Out-Null
  }
  Start-Sleep -Milliseconds 500
  & $adb shell input keyevent 4 | Out-Null
  Start-Sleep -Milliseconds 800
}
$x = Dumpto 'j3-filled'
TapNode $x '创建' | Out-Null
Start-Sleep -Seconds 4
$x = Dumpto 'j4-created'

# 3) 检查到期并立即提醒
TapNode $x '检查到期并立即提醒' | Out-Null
Start-Sleep -Seconds 5

# 4) 检查通知
$nf = & $adb shell dumpsys notification --noredact 2>$null | Out-String
$idx = $nf.IndexOf('NotificationRecord(0x', $nf.IndexOf('lightcompanion.app'))
if ($idx -lt 0) { $idx = $nf.IndexOf('pkg=org.csu.lightcompanion.app') }
if ($idx -ge 0) {
  $seg = $nf.Substring($idx, [Math]::Min(2500, $nf.Length - $idx))
  [System.IO.File]::WriteAllText((Join-Path $shots 'j5-notification.txt'), $seg, (New-Object System.Text.UTF8Encoding($false)))
  Write-Host 'NOTIF-FOUND'
} else {
  Write-Host 'NOTIF-NONE'
}

# 5) 展开通知栏 dump 文本
& $adb shell cmd statusbar expand-notifications | Out-Null
Start-Sleep -Seconds 3
Dumpto 'j6-shade' | Out-Null
& $adb shell cmd statusbar collapse | Out-Null
Write-Output 'E2E-3J DONE'
