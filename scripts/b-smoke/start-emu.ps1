$sdk = 'C:\Users\30725\AppData\Local\Android\Sdk'
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$emu = Join-Path $sdk 'emulator\emulator.exe'

$running = (& $adb devices) -join "`n"
if ($running -match 'emulator-\d+\s+device') {
  Write-Output 'EMU-ALREADY-RUNNING'
} else {
  Start-Process -FilePath $emu -ArgumentList @('-avd', 'Medium_Phone_API_37.0', '-no-snapshot-load', '-no-boot-anim') -WindowStyle Minimized | Out-Null
  Write-Output 'EMU-STARTED'
}
& $adb start-server | Out-Null

$ready = $false
for ($i = 0; $i -lt 100; $i++) {
  Start-Sleep -Seconds 3
  $state = (& $adb get-state 2>$null) -join ''
  if ($state -match 'device') {
    $boot = ((& $adb shell getprop sys.boot_completed 2>$null) -join '').Trim()
    if ($boot -eq '1') { $ready = $true; break }
  }
}
if ($ready) {
  Write-Output 'EMU-READY'
  & $adb shell wm size
  & $adb shell wm density
} else {
  Write-Output 'EMU-TIMEOUT'
}
& $adb devices
