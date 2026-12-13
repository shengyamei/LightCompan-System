# Start the backend jar against the throw-away MySQL instance.
# Overrides the two blocking issues in the current repo config:
#   1) characterEncoding=utf8mb4 is rejected by mysql-connector-j 26.x
#   2) local root user has an empty password in the throw-away instance
$ErrorActionPreference = 'Continue'
$root = 'd:\LightCompan-System'
$jar  = Join-Path $root 'target\lightcompanion-system-0.0.1-SNAPSHOT.jar'
$out  = Join-Path $root 'target\boot.out.log'
$err  = Join-Path $root 'target\boot.err.log'

function TestPort([int]$p) {
  try {
    $client = New-Object System.Net.Sockets.TcpClient
    $client.Connect('127.0.0.1', $p)
    $client.Close()
    return $true
  } catch { return $false }
}

if (-not (Test-Path $jar)) { Write-Output ('JAR-MISSING ' + $jar); exit 1 }
if (TestPort 8080) { Write-Output 'BACKEND-ALREADY-LISTENING'; exit 0 }

$java = $null
$cmd = Get-Command java -ErrorAction SilentlyContinue
if ($cmd) { $java = $cmd.Source }
if (-not $java) {
  $candidates = @(
    'C:\Program Files\Eclipse Adoptium\jdk-17.0.20.1-hotspot\bin\java.exe',
    'C:\Program Files\Java\jdk-17\bin\java.exe'
  )
  foreach ($c in $candidates) { if (Test-Path $c) { $java = $c; break } }
}
if (-not $java) { Write-Output 'JAVA-NOT-FOUND'; exit 1 }
Write-Output ('java = ' + $java)

$url = 'jdbc:mysql://127.0.0.1:3306/lightcompanion?useUnicode=true&characterEncoding=UTF-8&connectionTimeZone=Asia/Shanghai&createDatabaseIfNotExist=true&sslMode=DISABLED&allowPublicKeyRetrieval=true'

$javaArgs = @(
  '-jar', $jar,
  "--spring.datasource.url=$url",
  '--spring.datasource.username=root',
  '--spring.datasource.password=',
  '--app.llm.offline=true'
)

Start-Process -FilePath $java -ArgumentList $javaArgs -RedirectStandardOutput $out -RedirectStandardError $err -WindowStyle Hidden

$ok = $false
for ($i = 0; $i -lt 60; $i++) {
  Start-Sleep -Seconds 2
  if (TestPort 8080) { $ok = $true; break }
}
if ($ok) {
  Write-Output 'BACKEND-READY on http://127.0.0.1:8080'
} else {
  Write-Output 'BACKEND-NOT-LISTENING'
  Get-Content $err -Tail 30 -ErrorAction SilentlyContinue | Out-String | Write-Output
  Get-Content $out -Tail 30 -ErrorAction SilentlyContinue | Out-String | Write-Output
}
