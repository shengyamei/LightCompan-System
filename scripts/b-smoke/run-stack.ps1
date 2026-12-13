# Start throw-away MySQL + backend in one long-lived process tree (run in a background terminal).
$ErrorActionPreference = 'Continue'
$bin  = 'C:\Program Files\MySQL\MySQL Server 8.4\bin'
$base = 'C:\Program Files\MySQL\MySQL Server 8.4'
$data = 'C:\Users\30725\lc-mysql-data'
$root = 'd:\LightCompan-System'
$jar  = Join-Path $root 'target\lightcompanion-system-0.0.1-SNAPSHOT.jar'

function TestPort([int]$p) {
  try {
    $client = New-Object System.Net.Sockets.TcpClient
    $client.Connect('127.0.0.1', $p)
    $client.Close()
    return $true
  } catch { return $false }
}

# ---------- MySQL ----------
if (-not (TestPort 3306)) {
  if (-not (Test-Path (Join-Path $data 'mysql'))) {
    Write-Output 'init datadir'
    & "$bin\mysqld.exe" --no-defaults --initialize-insecure "--basedir=$base" "--datadir=$data" 2>&1 | Out-String | Write-Output
  }
  $mysqlArgs = @(
    '--no-defaults',
    ('--basedir="' + $base + '"'),
    ('--datadir="' + $data + '"'),
    '--port=3306',
    '--console'
  )
  Start-Process -FilePath "$bin\mysqld.exe" -ArgumentList $mysqlArgs `
    -RedirectStandardOutput 'C:\Users\30725\lc-mysql.out' `
    -RedirectStandardError 'C:\Users\30725\lc-mysql.err' -WindowStyle Hidden | Out-Null
  for ($i = 0; $i -lt 45; $i++) { Start-Sleep -Seconds 2; if (TestPort 3306) { break } }
}
if (TestPort 3306) { Write-Output 'MYSQL-READY' } else {
  Write-Output 'MYSQL-FAILED'
  Get-Content 'C:\Users\30725\lc-mysql.err' -Tail 15 -ErrorAction SilentlyContinue | Out-String | Write-Output
}

# ---------- backend ----------
if (-not (TestPort 8080)) {
  $javaArgs = @(
    '-jar', $jar,
    '--spring.datasource.url=jdbc:mysql://127.0.0.1:3306/lightcompanion?useUnicode=true&characterEncoding=UTF-8&connectionTimeZone=Asia/Shanghai&createDatabaseIfNotExist=true&sslMode=DISABLED&allowPublicKeyRetrieval=true',
    '--spring.datasource.username=root',
    '--spring.datasource.password=',
    '--app.llm.offline=true'
  )
  Start-Process -FilePath 'java' -ArgumentList $javaArgs `
    -RedirectStandardOutput (Join-Path $root 'target\boot.out.log') `
    -RedirectStandardError (Join-Path $root 'target\boot.err.log') -WindowStyle Hidden | Out-Null
  for ($i = 0; $i -lt 60; $i++) { Start-Sleep -Seconds 2; if (TestPort 8080) { break } }
}
if (TestPort 8080) { Write-Output 'BACKEND-READY' } else {
  Write-Output 'BACKEND-FAILED'
  Get-Content (Join-Path $root 'target\boot.err.log') -Tail 15 -ErrorAction SilentlyContinue | Out-String | Write-Output
}

# ---------- keep the process tree alive ----------
while ($true) {
  Start-Sleep -Seconds 30
  $mysql = TestPort 3306
  $boot  = TestPort 8080
  Write-Output ("heartbeat mysql=" + $mysql + " backend=" + $boot)
  if (-not $mysql -and -not $boot) { break }
}
