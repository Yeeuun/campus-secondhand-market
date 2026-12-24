# Run interactively from the repository root. Uses only campus_market_cross_test.
# Password stays in this PowerShell process and is removed after Maven exits.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$database = 'campus_market_cross_test'
$check = & mysql --login-path=campus-test "--database=$database" --batch --skip-column-names --execute="SELECT DATABASE(); SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='user_notification'; SELECT SUBSTRING_INDEX(CURRENT_USER(),'@',1);"
if ($LASTEXITCODE -ne 0 -or $check.Count -ne 3 -or $check[0].Trim() -ne $database -or $check[1].Trim() -ne '1') {
    throw 'Isolated database or user_notification migration not verified. No test started.'
}
$backup = Get-ChildItem -LiteralPath (Join-Path $root 'database/backups') -Filter 'campus_market_cross_test_before_AB_*.sql' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if ($null -eq $backup -or $backup.Length -lt 1000) {
    throw 'Independent database backup is missing. No test started.'
}
$password = Read-Host 'Independent test database JDBC password' -AsSecureString
try {
    $env:M11_MYSQL_URL = 'jdbc:mysql://127.0.0.1:3306/campus_market_cross_test?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
    $env:M11_MYSQL_USERNAME = $check[2].Trim()
    $env:M11_MYSQL_PASSWORD = ([pscredential]::new($env:M11_MYSQL_USERNAME, $password)).GetNetworkCredential().Password
    $env:M11_MYSQL_ACCEPTANCE = 'true'
    Push-Location (Join-Path $root 'backend')
    try {
        & mvn '-Dtest=NotificationMySqlHttpAcceptanceTest#tcABRealPublishAndWantedContact' test
        $result = $LASTEXITCODE
    } finally { Pop-Location }
} finally {
    Remove-Item Env:M11_MYSQL_URL,Env:M11_MYSQL_USERNAME,Env:M11_MYSQL_PASSWORD,Env:M11_MYSQL_ACCEPTANCE -ErrorAction SilentlyContinue
    $password.Dispose()
}
if ($result -ne 0) { throw "A/B isolated MySQL HTTP acceptance failed (exit $result)." }
Write-Host 'A/B isolated MySQL HTTP acceptance passed. Inspect backend/target/surefire-reports for the actual assertions.'
