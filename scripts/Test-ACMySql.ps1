$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$database = 'campus_market_cross_test'
$check = & mysql --login-path=campus-test "--database=$database" --batch --skip-column-names --execute="SELECT DATABASE(); SELECT SUBSTRING_INDEX(CURRENT_USER(),'@',1);"
if ($LASTEXITCODE -ne 0 -or $check.Count -ne 2 -or $check[0].Trim() -ne $database) {
    throw 'Independent test database not verified. No test started.'
}
$password = Read-Host 'Independent test database JDBC password' -AsSecureString
try {
    $env:AC_MYSQL_URL = 'jdbc:mysql://127.0.0.1:3306/campus_market_cross_test?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
    $env:AC_MYSQL_USER = $check[1].Trim()
    $env:AC_MYSQL_PASSWORD = ([pscredential]::new($env:AC_MYSQL_USER, $password)).GetNetworkCredential().Password
    $env:AC_MYSQL_TEST = 'true'
    Push-Location (Join-Path $root 'backend')
    try { & mvn '-Dtest=ACOrderBlockMySqlTest' test; $result = $LASTEXITCODE }
    finally { Pop-Location }
} finally {
    Remove-Item Env:AC_MYSQL_URL,Env:AC_MYSQL_USER,Env:AC_MYSQL_PASSWORD,Env:AC_MYSQL_TEST -ErrorAction SilentlyContinue
    $password.Dispose()
}
if ($result -ne 0) { throw "A/C isolated MySQL test failed (exit $result)." }
Write-Host 'A/C isolated MySQL order tests completed. Inspect Surefire for executed counts.'
