$sdk = 'C:\Users\30725\AppData\Local\Android\Sdk'
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$shots = 'd:\LightCompan-System\tools\shots'
if (-not (Test-Path $shots)) { New-Item -ItemType Directory -Force -Path $shots | Out-Null }

function Shot([string]$name) {
  & $adb shell screencap -p /sdcard/s.png | Out-Null
  & $adb pull /sdcard/s.png (Join-Path $shots $name) | Out-Null
  Write-Output ('shot: ' + $name)
}

try { $h = Invoke-RestMethod 'http://127.0.0.1:8080/api/admin/health' -TimeoutSec 5; Write-Output ('backend: ' + $h.data.status) } catch { Write-Output 'backend: DOWN' }

& $adb install -r 'd:\LightCompan-Android\app\build\outputs\apk\debug\app-debug.apk'
& $adb shell am start -n org.csu.lightcompanion.app/.MainActivity | Out-Null
Start-Sleep -Seconds 7
Shot '01-login.png'
