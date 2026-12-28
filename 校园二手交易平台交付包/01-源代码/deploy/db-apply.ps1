#Requires -Version 7.0
<#
.SYNOPSIS
    把 database/migrations 里未应用的增量脚本，按文件名顺序应用到目标库，并登记到 schema_version。

.DESCRIPTION
    基线 01_schema.sql 冻结后永不修改；之后所有结构变更都以
    V<yyyyMMdd>_<序号>__描述.sql 命名放进 database/migrations/，由本脚本逐个应用。
    只会执行 schema_version 里没有记录的版本，所以重复运行是安全的。

.PARAMETER Container
    数据库跑在 docker 里时填容器名（如 campusmarket-db-1），脚本改用 docker exec 执行。

.PARAMETER DryRun
    只打印将要执行哪些文件，不改库。
#>
[CmdletBinding()]
param(
    [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot),
    [string]$Container,
    [string]$DbName = 'campus_market_sprint2',
    [string]$MysqlUser = 'root',
    [string]$MysqlHost = '127.0.0.1',
    [int]$MysqlPort = 3306,
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$migrationsDir = Join-Path $RepoRoot 'database\migrations'
if (-not (Test-Path -LiteralPath $migrationsDir)) { throw "找不到 $migrationsDir" }

# 密码从 deploy/env/local.env 读，不接受命令行明文
$envFile = Join-Path $RepoRoot 'deploy\env\local.env'
$dbPassword = $env:MYSQL_PWD
if (Test-Path -LiteralPath $envFile) {
    foreach ($line in Get-Content -LiteralPath $envFile) {
        $t = $line.Trim()
        if ($t -eq '' -or $t.StartsWith('#')) { continue }
        $i = $t.IndexOf('='); if ($i -lt 1) { continue }
        $k = $t.Substring(0, $i).Trim(); $v = $t.Substring($i + 1).Trim()
        if ($v.Length -ge 2 -and $v.StartsWith('"') -and $v.EndsWith('"')) { $v = $v.Substring(1, $v.Length - 2) }
        if ($k -eq 'DB_PASSWORD') { $dbPassword = $v }
        if ($k -eq 'DB_USERNAME') { $MysqlUser = $v }
        if ($k -eq 'DB_URL' -and $v -match '//([^:]+):(\d+)/([^?]+)') {
            $MysqlHost = $Matches[1]; $MysqlPort = [int]$Matches[2]; $DbName = $Matches[3]
        }
    }
}

$mysqlExe = 'D:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'
if (-not (Test-Path -LiteralPath $mysqlExe)) {
    $c = Get-Command mysql -ErrorAction SilentlyContinue
    if ($c) { $mysqlExe = $c.Source } else { throw '找不到 mysql 客户端' }
}

function Invoke-Sql([string]$sql, [switch]$Raw) {
    if ($Container) {
        $dockerArgs = @('exec', '-i', '-e', "MYSQL_PWD=$dbPassword", $Container, 'mysql',
                        '-u', $MysqlUser, '--default-character-set=utf8mb4', $DbName)
        if (-not $Raw) { $dockerArgs += @('-N', '-B') }
        $sql | & docker @dockerArgs
    }
    else {
        $env:MYSQL_PWD = $dbPassword
        $base = @('--protocol=TCP', '-h', $MysqlHost, '-P', "$MysqlPort", '-u', $MysqlUser, '--connect-timeout=8', '--default-character-set=utf8mb4', $DbName)
        if (-not $Raw) { $base += @('-N', '-B') }
        $sql | & $mysqlExe @base
    }
    if ($LASTEXITCODE -ne 0) { throw "SQL 执行失败（退出码 $LASTEXITCODE）" }
}

# 确保登记表存在（老环境可能还没有）
Invoke-Sql "CREATE TABLE IF NOT EXISTS schema_version (version varchar(64) NOT NULL, applied_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(version)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;" | Out-Null

$applied = @{}
$rows = Invoke-Sql 'SELECT version FROM schema_version;'
foreach ($r in $rows) { if ($r.Trim()) { $applied[$r.Trim()] = $true } }

$files = Get-ChildItem -LiteralPath $migrationsDir -Filter '*.sql' -File | Sort-Object Name
$pending = @($files | Where-Object { -not $applied.ContainsKey($_.BaseName) })

Write-Host "目标库：$DbName（$(if($Container){"docker:$Container"}else{"$MysqlHost`:$MysqlPort"})）"
Write-Host "已应用版本：$($applied.Count) 个；待应用：$($pending.Count) 个"
if ($pending.Count -eq 0) { Write-Host '没有待应用的变更 ✅' -ForegroundColor Green; return }

foreach ($f in $pending) {
    Write-Host "  → $($f.Name)"
    if ($DryRun) { continue }
    $sqlText = Get-Content -LiteralPath $f.FullName -Raw
    Invoke-Sql -sql $sqlText -Raw | Out-Null
    $ver = $f.BaseName -replace "'", "''"
    Invoke-Sql "INSERT INTO schema_version(version) VALUES('$ver');" | Out-Null
    Write-Host "    已应用并登记" -ForegroundColor Green
}

if ($DryRun) { Write-Host '（DryRun：未改动数据库）' -ForegroundColor Yellow }
else { Write-Host "完成，共应用 $($pending.Count) 个变更 ✅" -ForegroundColor Green }
