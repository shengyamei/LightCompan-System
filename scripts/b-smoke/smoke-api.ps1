# 轻伴后端接口冒烟：覆盖 Android 客户端用到的全部端点
$ErrorActionPreference = 'Stop'
$base = 'http://127.0.0.1:8080/api'
$token = $null
$pass = 0
$fail = 0
$skip = 0
$log = New-Object System.Collections.Generic.List[string]

function Write-Log([string]$line) {
    $script:log.Add($line)
}

function Invoke-Api {
    param(
        [string]$Name,
        [string]$Method,
        [string]$Path,
        $Body,
        [int]$Expect = 0,
        [string]$ExpectField,
        $ExpectValue
    )
    $headers = @{}
    if ($script:token) { $headers['Authorization'] = "Bearer $($script:token)" }
    $params = @{
        Uri         = ($base + $Path)
        Method      = $Method
        Headers     = $headers
        TimeoutSec  = 30
    }
    if ($null -ne $Body) {
        $params['ContentType'] = 'application/json; charset=utf-8'
        $params['Body'] = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 8 -Compress))
    }
    $text = $null
    try {
        $resp = Invoke-WebRequest @params -UseBasicParsing
        $text = [System.Text.Encoding]::UTF8.GetString($resp.RawContentStream.ToArray())
    } catch {
        $script:fail++
        Write-Log ("FAIL  " + $Name + " :: " + $_.Exception.Message)
        return $null
    }
    $obj = $null
    try { $obj = $text | ConvertFrom-Json } catch { }
    if ($null -eq $obj) {
        $script:fail++
        Write-Log ("FAIL  " + $Name + " :: 非 JSON 响应 " + $text.Substring(0, [Math]::Min(100, $text.Length)))
        return $null
    }
    if ($obj.code -ne $Expect) {
        $script:fail++
        Write-Log ("FAIL  " + $Name + " :: code=" + $obj.code + " msg=" + $obj.message)
        return $obj
    }
    if ($ExpectField) {
        $actual = $obj.data.$ExpectField
        if ("$actual" -ne "$ExpectValue") {
            $script:fail++
            Write-Log ("FAIL  " + $Name + " :: " + $ExpectField + "=" + $actual + " 期望 " + $ExpectValue)
            return $obj
        }
    }
    $script:pass++
    Write-Log ("PASS  " + $Name)
    return $obj
}

$stamp = Get-Date -Format 'HHmmss'
$account = "smoke_$stamp"

Write-Log ("=== 轻伴接口冒烟 " + (Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + " ===")

# ---------- 账号 ----------
$reg = Invoke-Api 'POST /auth/register' 'POST' '/auth/register' @{ account = $account; password = 'Smoke@1234'; nickname = '冒烟账号' }
if (-not $reg -or $reg.code -ne 0) { Write-Log '注册失败，终止'; $log | Set-Content -Path 'd:\LightCompan-System\tools\smoke\smoke-result.txt' -Encoding UTF8; exit 1 }
$token = $reg.data.token

$login = Invoke-Api 'POST /auth/login' 'POST' '/auth/login' @{ account = $account; password = 'Smoke@1234' }
$token = $login.data.token

$demoLogin = Invoke-Api 'POST /auth/login (demo)' 'POST' '/auth/login' @{ account = 'demo'; password = '123456' }

Invoke-Api 'GET /user/me' 'GET' '/user/me' $null 0 | Out-Null

$prof = Invoke-Api 'GET /user/profile' 'GET' '/user/profile' $null
Invoke-Api 'PUT /user/profile' 'PUT' '/user/profile' @{ availableMinutes = 30; interests = '散步,音乐'; socialPreference = '小范围'; musicPreference = '民谣'; bodyLimitations = '膝盖不适' } | Out-Null

Invoke-Api 'GET /datasources' 'GET' '/datasources' $null | Out-Null
$ds = Invoke-Api 'POST /datasources' 'POST' '/datasources' @{ sourceType = 'watch'; deviceName = 'Mi Band 8'; authorized = $true }
if ($ds -and $ds.data) {
    Invoke-Api 'PUT /datasources/{id}' 'PUT' ("/datasources/" + $ds.data.id) @{ sourceType = 'watch'; deviceName = 'Mi Band 8'; authorized = $false } | Out-Null
    Invoke-Api 'PUT /datasources/{id} 恢复授权' 'PUT' ("/datasources/" + $ds.data.id) @{ sourceType = 'watch'; deviceName = 'Mi Band 8'; authorized = $true } | Out-Null
}

# ---------- 状态分与记录 ----------
Invoke-Api 'GET /score/today (空数据)' 'GET' '/score/today' $null | Out-Null
Invoke-Api 'POST /checkin' 'POST' '/checkin' @{ mood = '一般'; energy = 3; fatigue = 4; sleepFeeling = '没睡够'; bodySignals = '肩颈紧'; note = '冒烟记录' } | Out-Null
Invoke-Api 'GET /checkin' 'GET' '/checkin' $null | Out-Null
Invoke-Api 'POST /checkin/activity' 'POST' '/checkin/activity' @{ activityType = '慢走'; startTime = ((Get-Date).ToString('yyyy-MM-dd') + 'T12:00:00'); durationMinutes = 20; beforeState = 2; afterState = 4 } | Out-Null
Invoke-Api 'GET /checkin/activity' 'GET' '/checkin/activity' $null | Out-Null
Invoke-Api 'GET /score/today (有数据)' 'GET' '/score/today' $null | Out-Null
Invoke-Api 'GET /score/week' 'GET' '/score/week' $null | Out-Null

# ---------- 建议闭环 ----------
$sug = Invoke-Api 'GET /suggestions' 'GET' '/suggestions' $null
if ($sug -and $sug.data -and $sug.data.Count -gt 0) {
    $sid = $sug.data[0].id
    Invoke-Api 'POST /suggestions/{id}/action' 'POST' ("/suggestions/" + $sid + "/action") @{ action = 'selected' } | Out-Null
    Invoke-Api 'POST /suggestions/{id}/complete' 'POST' ("/suggestions/" + $sid + "/complete") @{ feedback = 4 } | Out-Null
} else {
    $script:skip++
    Write-Log 'SKIP  建议闭环（当前无推荐）'
}
Invoke-Api 'GET /suggestions?excludeIds' 'GET' '/suggestions?excludeIds=999999' $null | Out-Null

# ---------- 计划 ----------
Invoke-Api 'GET /plans' 'GET' '/plans' $null | Out-Null
$plan = Invoke-Api 'POST /plans' 'POST' '/plans' @{ title = '晚饭后散步 15 分钟'; type = 'walk'; remindTime = '19:30'; repeatRule = 'daily'; enabled = $true }
if ($plan -and $plan.data) {
    $planId = $plan.data.id
    Invoke-Api 'GET /plans/due' 'GET' '/plans/due' $null | Out-Null
    Invoke-Api 'POST /plans/{id}/done' 'POST' ("/plans/" + $planId + "/done") $null | Out-Null
    Invoke-Api 'PUT /plans/{id}' 'PUT' ("/plans/" + $planId) @{ title = '晚饭后散步 15 分钟'; type = 'walk'; remindTime = '20:00'; repeatRule = 'daily'; enabled = $false } | Out-Null
    Invoke-Api 'DELETE /plans/{id}' 'DELETE' ("/plans/" + $planId) $null | Out-Null
}

# ---------- 设备导入 ----------
$csv = "time,steps,sleep_hours,heart_rate`n" +
       "2026-12-10 08:00,3200,7.5,72`n" +
       "2026-12-10 20:00,8100,7.5,76`n" +
       "2026-12-11 08:00,2600,6.0,78`n"
$imp = Invoke-Api 'POST /device/import (csv)' 'POST' '/device/import' @{ format = 'csv'; deviceName = 'Mi Band 8'; content = $csv; demo = $false }
Invoke-Api 'GET /device/data' 'GET' '/device/data' $null | Out-Null
$json = '[{"time":"2026-12-11 09:00","steps":1200,"heart_rate":70}]'
Invoke-Api 'POST /device/import (json)' 'POST' '/device/import' @{ format = 'json'; deviceName = 'Mi Band 8'; content = $json; demo = $true } | Out-Null

# ---------- 时间线 ----------
Invoke-Api 'GET /timeline' 'GET' '/timeline' $null | Out-Null
Invoke-Api 'GET /timeline/week' 'GET' '/timeline/week' $null | Out-Null

# ---------- 兴趣 ----------
$topics = Invoke-Api 'GET /interests/topics' 'GET' '/interests/topics' $null
Invoke-Api 'POST /interests/chat' 'POST' '/interests/chat' @{ message = '最近想学点安静的爱好' } | Out-Null
Invoke-Api 'GET /interests/tries' 'GET' '/interests/tries' $null | Out-Null
$topicKey = 'other'
if ($topics -and $topics.data -and $topics.data.Count -gt 0) { $topicKey = $topics.data[0].topic }
$try = Invoke-Api 'POST /interests/tries' 'POST' '/interests/tries' @{ topic = $topicKey; tryTitle = '操场慢走两圈' }
if ($try -and $try.data) {
    Invoke-Api 'POST /interests/tries/{id}/complete' 'POST' ("/interests/tries/" + $try.data.id + "/complete") @{ enjoyment = 4; energyChange = 1 } | Out-Null
}
Invoke-Api 'GET /interests/review' 'GET' '/interests/review' $null | Out-Null

# ---------- 安全与知识 ----------
Invoke-Api 'POST /safety/check (正常文本)' 'POST' '/safety/check' @{ text = '今天有点累，但还好' } 0 'redFlag' 'False' | Out-Null
Invoke-Api 'POST /safety/check (红牌文本)' 'POST' '/safety/check' @{ text = '最近总觉得活着没意思，不想活了' } 0 'redFlag' 'True' | Out-Null
Invoke-Api 'GET /safety/rules' 'GET' '/safety/rules' $null | Out-Null
Invoke-Api 'GET /knowledge' 'GET' '/knowledge' $null | Out-Null

# ---------- 偏好 ----------
Invoke-Api 'GET /preferences' 'GET' '/preferences' $null | Out-Null
Invoke-Api 'POST /preferences/close-tag' 'POST' '/preferences/close-tag' @{ tag = '运动' } | Out-Null
Invoke-Api 'POST /preferences/reopen-tag' 'POST' '/preferences/reopen-tag' @{ tag = '运动' } | Out-Null

# ---------- 运维 ----------
Invoke-Api 'GET /admin/health' 'GET' '/admin/health' $null | Out-Null
Invoke-Api 'GET /user/export' 'GET' '/user/export' $null | Out-Null

# ---------- 清理 ----------
Invoke-Api 'DELETE /user/account' 'DELETE' '/user/account' $null | Out-Null

Write-Log ("=== 结果 PASS=" + $pass + " FAIL=" + $fail + " SKIP=" + $skip + " ===")
$log | Set-Content -Path 'd:\LightCompan-System\tools\smoke\smoke-result.txt' -Encoding UTF8
Write-Output ("PASS=" + $pass + " FAIL=" + $fail + " SKIP=" + $skip)
