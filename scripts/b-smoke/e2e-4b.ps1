# 走查 4B：当前已在时间线页 -> 记录活动 -> 保存 -> 删除
$ErrorActionPreference = 'Continue'
$adb = 'C:\Users\30725\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'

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

# 1) 滚动直到"记录活动"出现
$x = Dumpto 'o1-timeline'
$found = $false
for ($i = 0; $i -lt 6 -and -not $found; $i++) {
  $docs = @($x); $doc = $docs[-1]
  foreach ($n in $doc.SelectNodes('//node')) { if ($n.text -eq '记录活动') { $found = $true; break } }
  if (-not $found) {
    & $adb shell input swipe 540 1800 540 800 600 | Out-Null
    Start-Sleep -Milliseconds 1200
    $x = Dumpto ('o2-scroll' + $i)
  }
}
Write-Host ('record-act-btn=' + $found)
if (-not $found) { Write-Output 'E2E-4B ABORT'; return }

# 2) 打开弹层
TapNode $x '记录活动' | Out-Null
Start-Sleep -Seconds 2
$x = Dumpto 'o3-dialog'
$docs = @($x); $doc = $docs[-1]
$edits = @()
foreach ($n in $doc.SelectNodes('//node')) { if ($n.class -eq 'android.widget.EditText') { $edits += ,$n } }
Write-Host ('edit count=' + $edits.Count)
if ($edits.Count -ge 1) {
  if ($edits[0].bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2); $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
    & $adb shell input tap $cx $cy | Out-Null
    Start-Sleep -Milliseconds 600
    & $adb shell input keyevent 123 | Out-Null
    for ($i = 0; $i -lt 12; $i++) { & $adb shell input keyevent 67 | Out-Null }
    & $adb shell input text 'Brisk walk' | Out-Null
    & $adb shell input keyevent 4 | Out-Null
    Start-Sleep -Milliseconds 800
  }
}
$x = Dumpto 'o4-filled'
TapNode $x '保存' | Out-Null
Start-Sleep -Seconds 4
$x = Dumpto 'o5-created'

# 3) 删除刚创建的活动
$docs = @($x); $doc = $docs[-1]
$actY = -1
foreach ($n in $doc.SelectNodes('//node')) {
  if ($n.text -like 'Brisk*' -and $n.bounds -match '\[(\d+),(\d+)\]') { $actY = [int]$matches[2] }
}
Write-Host ('brisk y=' + $actY)
if ($actY -ge 0) {
  $best = $null; $bestDist = 999999
  foreach ($n in $doc.SelectNodes('//node')) {
    if ($n.text -eq '删除' -and $n.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
      $ny = [int]$matches[2]
      $d = [Math]::Abs($ny - $actY)
      if ($d -lt $bestDist) { $bestDist = $d; $best = $matches[0] }
    }
  }
  if ($best -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $cx = [int]((([int]$matches[1]) + ([int]$matches[3])) / 2)
    $cy = [int]((([int]$matches[2]) + ([int]$matches[4])) / 2)
    & $adb shell input tap $cx $cy | Out-Null
    Write-Host ('tap delete @' + $cx + ',' + $cy)
  }
}
Start-Sleep -Seconds 4
Dumpto 'o6-deleted' | Out-Null
Write-Output 'E2E-4B DONE'
