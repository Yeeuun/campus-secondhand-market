# Interactive application-level acceptance. Run in a fresh PowerShell window.
# JDBC does not consume mysql_config_editor login paths. Enter the isolated
# database account manually; this script never reads DPAPI files.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$database = 'campus_market_cross_test'
$fixture = & mysql --login-path=campus-test --default-character-set=utf8mb4 "--database=$database" --batch --skip-column-names --execute="SELECT IF(DATABASE()='campus_market_cross_test' AND EXISTS(SELECT 1 FROM conversation WHERE item_title LIKE 'M05 audit %'),1,0);"
if ($LASTEXITCODE -ne 0 -or "$fixture".Trim() -ne '1') {
    throw 'Isolated database or synthetic fixture not verified.'
}
$username = Read-Host 'Independent test database username'
$password = Read-Host 'Independent test database password' -AsSecureString
try {
    $env:DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_market_cross_test?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
    $env:DB_USERNAME = $username
    $env:DB_PASSWORD = ([pscredential]::new($username, $password)).GetNetworkCredential().Password
    $env:M05_MYSQL_ACCEPTANCE = 'true'
    Push-Location (Join-Path $root 'backend')
    try {
        & mvn '-Dtest=M05MySqlAuditAcceptanceTest' test
        $result = $LASTEXITCODE
    } finally {
        Pop-Location
    }
} finally {
    Remove-Item Env:DB_URL,Env:DB_USERNAME,Env:DB_PASSWORD,Env:M05_MYSQL_ACCEPTANCE -ErrorAction SilentlyContinue
    $password.Dispose()
}
if ($result -ne 0) { throw "M05 MySQL acceptance failed (exit $result)." }
