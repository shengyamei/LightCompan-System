# Start a throw-away MySQL instance on port 3306 for smoke testing.
# The installed MySQL84 service stays untouched (its datadir D:\Data is not writable by this user).
$ErrorActionPreference = 'Continue'
$bin  = 'C:\Program Files\MySQL\MySQL Server 8.4\bin'
$base = 'C:\Program Files\MySQL\MySQL Server 8.4'
$data = 'C:\Users\30725\lc-mysql-data'
$out  = 'C:\Users\30725\lc-mysql.out'
$err  = 'C:\Users\30725\lc-mysql.err'

function TestPort {
  try {
    $client = New-Object System.Net.Sockets.TcpClient
    $client.Connect('127.0.0.1', 3306)
    $client.Close()
    return $true
  } catch { return $false }
}

if (TestPort) { Write-Output 'ALREADY-LISTENING'; exit 0 }

if (-not (Test-Path (Join-Path $data 'mysql'))) {
  Write-Output 'initializing datadir ...'
  & "$bin\mysqld.exe" --no-defaults --initialize-insecure "--basedir=$base" "--datadir=$data" 2>&1 | Out-String | Write-Output
}
if (-not (Test-Path (Join-Path $data 'mysql'))) { Write-Output 'INIT-FAILED'; exit 1 }

Start-Process -FilePath "$bin\mysqld.exe" `
  -ArgumentList @('--no-defaults', "--basedir=$base", "--datadir=$data", '--port=3306', '--console') `
  -RedirectStandardOutput $out -RedirectStandardError $err -WindowStyle Hidden

$ok = $false
for ($i = 0; $i -lt 45; $i++) {
  Start-Sleep -Seconds 2
  if (TestPort) { $ok = $true; break }
}
if ($ok) {
  Write-Output 'MYSQL-READY on 127.0.0.1:3306 (user root, empty password)'
} else {
  Write-Output 'MYSQL-NOT-LISTENING'
  Get-Content $err -Tail 25 -ErrorAction SilentlyContinue | Out-String | Write-Output
}
