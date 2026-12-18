param(
    [Parameter(Mandatory)][string]$IntegratedSource,
    [string]$MySql = 'C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe'
)
$ErrorActionPreference = 'Stop'
$database = 'campus_market_ce_1214'
if (-not $env:MYSQL_PWD) { throw 'Provide the isolated local test account password through MYSQL_PWD.' }
$connection = @('--host=127.0.0.1','--user=ce_1214',"--database=$database",'--batch','--skip-column-names')
$tables = & $MySql @connection --execute='SHOW TABLES'
if ($LASTEXITCODE -ne 0) { throw 'Cannot connect to the isolated database.' }
if ($tables) { throw 'This initializer requires an empty isolated database.' }
$projectRoot = Split-Path -Parent $PSScriptRoot
$files = @(
    'database/migrations/drafts/V001__m01_auth.sql',
    'database/migrations/drafts/V002__m05_messages.sql',
    'database/migrations/drafts/V003__m01_bio.sql',
    'database/migrations/drafts/V004__m05_system_notice.sql',
    'database/migrations/drafts/V005__m01_m05_timestamps.sql',
    'database/migrations/drafts/V006__m02_m03_item.sql',
    'database/local-test/m04/02_trade_order.sql'
)
$sql = ($files | ForEach-Object { Get-Content -Raw -LiteralPath (Join-Path $IntegratedSource $_) }) -join "`n"
$sql += "`n" + (Get-Content -Raw -LiteralPath (Join-Path $projectRoot 'database/migrations/V001__create_category_and_audit_log.sql'))
$sql += "`n" + (Get-Content -Raw -LiteralPath (Join-Path $projectRoot 'database/local-test/m08-ce/seed.sql'))
& $MySql @connection --execute=$sql
if ($LASTEXITCODE -ne 0) { throw 'Schema or fixture initialization failed. Inspect the isolated database before retrying.' }
Write-Output "Initialized $database from A/B/C draft schemas and E's schema."
