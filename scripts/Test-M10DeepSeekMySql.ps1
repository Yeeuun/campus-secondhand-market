# Uses the isolated test database and at most two real DeepSeek requests.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$check = & mysql --login-path=campus-test --database=campus_market_cross_test --batch --skip-column-names --execute="SELECT DATABASE(); SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='ai_audit_record' AND COLUMN_NAME='risk_delivery_due_at'; SELECT SUBSTRING_INDEX(CURRENT_USER(),'@',1);"
if ($LASTEXITCODE -ne 0 -or $check.Count -ne 3 -or $check[0].Trim() -ne 'campus_market_cross_test' -or $check[1].Trim() -ne '1') {
    throw 'Isolated database or V013 not verified. No tests started.'
}
$names = @('M10_DEEPSEEK_API_KEY','M10_MYSQL_URL','M10_MYSQL_USERNAME','M10_MYSQL_PASSWORD','M10_DEEPSEEK_ACCEPTANCE')
$previous = @{}
foreach ($name in $names) { $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }
$key = $null
$password = $null
try {
    if ([string]::IsNullOrWhiteSpace($env:M10_DEEPSEEK_API_KEY)) {
        $key = Read-Host 'M10 DeepSeek API key (local only)' -AsSecureString
        $env:M10_DEEPSEEK_API_KEY = ([pscredential]::new('local', $key)).GetNetworkCredential().Password
    }
    if ([string]::IsNullOrWhiteSpace($env:M10_DEEPSEEK_API_KEY)) { throw 'M10 key is required.' }
    $password = Read-Host 'Independent test database JDBC password' -AsSecureString
    $env:M10_MYSQL_URL = 'jdbc:mysql://127.0.0.1:3306/campus_market_cross_test?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
    $env:M10_MYSQL_USERNAME = $check[2].Trim()
    $env:M10_MYSQL_PASSWORD = ([pscredential]::new($env:M10_MYSQL_USERNAME, $password)).GetNetworkCredential().Password
    $env:M10_DEEPSEEK_ACCEPTANCE = 'true'
    Push-Location (Join-Path $root 'backend')
    try {
        & mvn '-Dtest=M10DeepSeekMySqlHttpTest' test
        $result = $LASTEXITCODE
    } finally { Pop-Location }
} finally {
    foreach ($name in $names) { [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process') }
    if ($key) { $key.Dispose() }
    if ($password) { $password.Dispose() }
}
if ($result -ne 0) { throw "M10 real-model acceptance failed (exit $result)." }
Write-Host 'Inspect M10DeepSeekMySqlHttpTest Surefire report for 1 executed test and zero failures, errors or skips.'
