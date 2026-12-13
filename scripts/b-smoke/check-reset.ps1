$base = 'http://127.0.0.1:8080/api'
$login = Invoke-RestMethod "$base/auth/login" -Method Post -ContentType 'application/json' -Body '{"account":"demo","password":"123456"}'
$token = $login.data.token
$hd = @{ Authorization = "Bearer $token" }
try {
  Invoke-RestMethod "$base/admin/demo/reset" -Method Post -Headers $hd
  Write-Output 'reset: ok'
} catch {
  $resp = $_.Exception.Response
  if ($resp -ne $null) {
    $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
    $body = $reader.ReadToEnd()
    Write-Output ('reset body: ' + $body)
  } else {
    Write-Output ('reset err: ' + $_.Exception.Message)
  }
}
# 恢复离线模式，保持临时栈可用
try { $r = Invoke-RestMethod "$base/admin/offline?enabled=true" -Method Post -Headers $hd; Write-Output ('offline restored: ' + $r.code) } catch { Write-Output 'offline restore FAIL' }
