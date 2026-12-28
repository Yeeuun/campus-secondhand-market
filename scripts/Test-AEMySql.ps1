# Run locally. The password is held only in this process and removed on exit.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$check = & mysql --login-path=campus-test --database=campus_market_cross_test --batch --skip-column-names --execute="SELECT DATABASE(); SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ai_audit_record' AND COLUMN_NAME='risk_delivery_due_at'; SELECT SUBSTRING_INDEX(CURRENT_USER(),'@',1);"
if ($LASTEXITCODE -ne 0 -or $check.Count -ne 3 -or $check[0].Trim() -ne 'campus_market_cross_test' -or $check[1].Trim() -ne '1') {
    throw 'Isolated database or V013 not verified. No tests started.'
}
$backupDir = Join-Path $root 'database/backups'
if (-not (Get-ChildItem -LiteralPath $backupDir -Filter 'campus_market_cross_test_before_V013_*.sql' -ErrorAction SilentlyContinue | Where-Object Length -gt 1000 | Select-Object -First 1)) {
    throw 'Independent database backup not found. No tests started.'
}
$password = Read-Host 'Independent test database JDBC password' -AsSecureString
try {
    $url = 'jdbc:mysql://127.0.0.1:3306/campus_market_cross_test?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
    $env:AE_MYSQL_URL = $url
    $env:AE_MYSQL_USERNAME = $check[2].Trim()
    $env:AE_MYSQL_PASSWORD = ([pscredential]::new($env:AE_MYSQL_USERNAME, $password)).GetNetworkCredential().Password
    $env:AE_MYSQL_ACCEPTANCE = 'true'
    $env:M11_MYSQL_URL = $url
    $env:M11_MYSQL_USERNAME = $env:AE_MYSQL_USERNAME
    $env:M11_MYSQL_PASSWORD = $env:AE_MYSQL_PASSWORD
    $env:M11_MYSQL_ACCEPTANCE = 'true'
    Push-Location (Join-Path $root 'backend')
    try {
        & mvn '-Dtest=AERecoveryMySqlHttpTest,NotificationMySqlHttpAcceptanceTest' test
        $result = $LASTEXITCODE
    } finally { Pop-Location }
} finally {
    Remove-Item Env:AE_MYSQL_URL,Env:AE_MYSQL_USERNAME,Env:AE_MYSQL_PASSWORD,Env:AE_MYSQL_ACCEPTANCE,Env:M11_MYSQL_URL,Env:M11_MYSQL_USERNAME,Env:M11_MYSQL_PASSWORD,Env:M11_MYSQL_ACCEPTANCE -ErrorAction SilentlyContinue
    $password.Dispose()
}
if ($result -ne 0) { throw "A/E isolated MySQL acceptance failed (exit $result)." }
Write-Host 'A/E MySQL HTTP acceptance passed. Check both Surefire reports for zero skipped tests.'
