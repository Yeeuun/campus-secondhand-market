# Run in an interactive PowerShell. Credentials stay in this process only.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$database = 'campus_market_cross_test'
$check = & mysql --login-path=campus-test "--database=$database" --batch --skip-column-names --execute="SELECT DATABASE(); SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('user_block','credit_score_log','m05_risk_event','ai_audit_record','review');"
if ($LASTEXITCODE -ne 0 -or $check.Count -ne 2 -or $check[0].Trim() -ne $database -or $check[1].Trim() -ne '5') {
    throw 'Isolated database or required migrations not verified. No test was started.'
}
$username = Read-Host 'Independent test database username'
$password = Read-Host 'Independent test database password' -AsSecureString
try {
    $env:AD_MYSQL_USERNAME = $username
    $env:AD_MYSQL_PASSWORD = ([pscredential]::new($username, $password)).GetNetworkCredential().Password
    $env:AD_MYSQL_ACCEPTANCE = 'true'
    Push-Location (Join-Path $root 'backend')
    try {
        & mvn '-Dtest=ADMySqlHttpAcceptanceTest' test
        $result = $LASTEXITCODE
    } finally { Pop-Location }
} finally {
    Remove-Item Env:AD_MYSQL_USERNAME,Env:AD_MYSQL_PASSWORD,Env:AD_MYSQL_ACCEPTANCE -ErrorAction SilentlyContinue
    $password.Dispose()
}
if ($result -ne 0) { throw "A/D isolated MySQL HTTP acceptance failed (exit $result)." }
