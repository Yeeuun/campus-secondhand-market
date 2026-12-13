$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'Import-M01LocalEnvironment.ps1') -DatabaseOnly
if (-not $env:DB_PASSWORD) { throw 'Set DB_PASSWORD locally. This script does not guess credentials.' }
$dbUser = if ($env:DB_USERNAME) { $env:DB_USERNAME } else { 'campus_market' }
$previousPassword = $env:MYSQL_PWD
try {
    # Avoid password command-line arguments and never print credentials. Local MySQL only.
    $env:MYSQL_PWD = $env:DB_PASSWORD
    mysql --host=127.0.0.1 --port=3306 --user=$dbUser --connect-timeout=5 --execute="SELECT VERSION(); SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='campus_market'; SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA='campus_market'; SELECT TABLE_NAME,COLUMN_NAME,COLUMN_TYPE,IS_NULLABLE,COLUMN_DEFAULT FROM information_schema.COLUMNS WHERE TABLE_SCHEMA='campus_market' AND TABLE_NAME IN ('user','email_verification_code') ORDER BY TABLE_NAME,ORDINAL_POSITION;"
    if ($LASTEXITCODE -ne 0) { throw 'MySQL inspection failed; no data or schema has been modified.' }
} finally { $env:MYSQL_PWD = $previousPassword }
