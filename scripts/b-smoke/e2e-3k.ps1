# 走查 3K：删除错建计划 -> 重建 00:05 -> 真实到期通知验证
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

# 1) 删除第一张错建的卡（第一张卡的"删除"）
$x = Dumpto 'k1-before-delete'
TapNode $x '删除' | Out-Null
Start-Sleep -Seconds 2
Dumpto 'k2-after-delete' | Out-Null

# 2) 新建：先改时间（时间框靠上不受键盘影响，先定位它）
$x = Dumpto 'k3-plans'
TapNode $x '新建' | Out-Null
Start-Sleep -Seconds 2
$x = Dumpto 'k4-dialog'
TapEdit $x 1 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input keyevent 123 | Out-Null
for ($i = 0; $i -lt 8; $i++) { & $adb shell input keyevent 67 | Out-Null }
& $adb shell input text '00:05' | Out-Null
Start-Sleep -Milliseconds 500
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1

# 3) 再填标题（键盘已收，dialog 回原位）
$x = Dumpto 'k5-time-filled'
TapEdit $x 0 | Out-Null
Start-Sleep -Milliseconds 800
& $adb shell input text 'Walk demo' | Out-Null
Start-Sleep -Milliseconds 500
& $adb shell input keyevent 4 | Out-Null
Start-Sleep -Seconds 1
$x = Dumpto 'k6-filled'
TapNode $x '创建' | Out-Null
Start-Sleep -Seconds 4
$x = Dumpto 'k7-created'

# 4) 检查到期并立即提醒
TapNode $x '检查到期并立即提醒' | Out-Null
Start-Sleep -Seconds 5

# 5) 检查通知
$nf = & $adb shell dumpsys notification --noredact 2>$null | Out-String
$pos = $nf.IndexOf('pkg=org.csu.lightcompanion.app')
if ($pos -ge 0) {
  $seg = $nf.Substring([Math]::Max(0, $pos - 300), [Math]::Min(2500, $nf.Length - [Math]::Max(0, $pos - 300)))
  [System.IO.File]::WriteAllText((Join-Path $shots 'k8-notification.txt'), $seg, (New-Object System.Text.UTF8Encoding($false)))
  Write-Host 'NOTIF-FOUND'
} else {
  Write-Host 'NOTIF-NONE'
}

& $adb shell cmd statusbar expand-notifications | Out-Null
Start-Sleep -Seconds 3
Dumpto 'k9-shade' | Out-Null
& $adb shell cmd statusbar collapse | Out-Null
Write-Output 'E2E-3K DONE'
