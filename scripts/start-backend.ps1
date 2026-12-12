<#
  启动轻伴后端（开发联调 / 演示用）

  用法示例：
    .\scripts\start-backend.ps1                          # 使用环境变量/默认配置启动
    .\scripts\start-backend.ps1 -Password <MySQL密码>     # 临时指定本机 MySQL 密码（仅当前进程生效，不落盘）
    .\scripts\start-backend.ps1 -Offline                 # 断网降级模式启动（LLM 走本地模板）
    .\scripts\start-backend.ps1 -Password <MySQL密码> -Port 8081

  说明：
  - 密码通过参数传入后仅设置到本次进程环境变量 MYSQL_PASSWORD，不会写入任何文件；
  - 如需长期免密，建议在系统环境变量中配置 MYSQL_PASSWORD（注意不要提交到仓库）。
#>
param(
    [string]$Password,
    [string]$DbUser = 'root',
    [string]$DbHost = 'localhost',
    [string]$DbPort = '3306',
    [string]$Port = '8080',
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'

if ($Password) {
    # 仅注入当前进程环境，命令行传参不落盘
    $env:MYSQL_PASSWORD = $Password
}
$env:MYSQL_USER = $DbUser
$env:MYSQL_HOST = $DbHost
$env:MYSQL_PORT = $DbPort
$env:SERVER_PORT = $Port
if ($Offline) {
    $env:LLM_OFFLINE = 'true'
}

# 切换到项目根目录（脚本所在目录的上一级）
Set-Location (Split-Path -Parent $PSScriptRoot)

Write-Host "[start-backend] 启动参数: host=$DbHost port=$DbPort dbUser=$DbUser serverPort=$Port offline=$($Offline.IsPresent)" -ForegroundColor Cyan
Write-Host "[start-backend] MYSQL_PASSWORD 已设置: $([bool]$env:MYSQL_PASSWORD)" -ForegroundColor Cyan

& .\mvnw.cmd spring-boot:run
