$base = 'http://127.0.0.1:8080/api'
try { $h = Invoke-RestMethod "$base/admin/health" -TimeoutSec 5 } catch { Write-Output 'BACKEND-DOWN'; return }
Write-Output ('health: ' + ($h.data | ConvertTo-Json -Compress))
$login = Invoke-RestMethod "$base/auth/login" -Method Post -ContentType 'application/json' -Body '{"account":"demo","password":"123456"}'
$token = $login.data.token
if (-not $token) { Write-Output 'NO-TOKEN'; return }
$hd = @{ Authorization = "Bearer $token" }
try {
  $r1 = Invoke-RestMethod "$base/admin/offline?enabled=true" -Method Post -Headers $hd
  Write-Output ('offline-on: ' + $r1.code + ' ' + ($r1.data | ConvertTo-Json -Compress))
  $r1b = Invoke-RestMethod "$base/admin/offline?enabled=false" -Method Post -Headers $hd
  Write-Output ('offline-off: ' + $r1b.code + ' ' + ($r1b.data | ConvertTo-Json -Compress))
} catch { Write-Output ('offline FAIL: ' + $_.Exception.Message) }
try {
  $r2 = Invoke-RestMethod "$base/admin/jobs/score-all" -Method Post -Headers $hd
  Write-Output ('score-all: ' + $r2.code + ' ' + $r2.data)
} catch { Write-Output ('score-all FAIL: ' + $_.Exception.Message) }
try {
  $r4 = Invoke-RestMethod "$base/device/demo" -Method Delete -Headers $hd
  Write-Output ('device-demo-clear: ' + $r4.code)
} catch { Write-Output ('device-demo-clear FAIL: ' + $_.Exception.Message) }
try {
  $r3 = Invoke-RestMethod "$base/admin/demo/reset" -Method Post -Headers $hd
  Write-Output ('demo-reset: ' + $r3.code + ' ' + $r3.data)
} catch { Write-Output ('demo-reset FAIL: ' + $_.Exception.Message) }
