$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'Import-M01LocalEnvironment.ps1')
$previousAcceptance = $env:M01_MYSQL_ACCEPTANCE
$previousMock = $env:M01_MOCK_MAIL_ENABLED
$env:M01_MYSQL_ACCEPTANCE = 'true'
$env:M01_MOCK_MAIL_ENABLED = 'true'
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    mvn '-Dtest=M01MySqlAcceptanceTest' test
    if ($LASTEXITCODE -ne 0) { throw 'MySQL acceptance tests failed. Synthetic records were retained for inspection.' }
} finally {
    Pop-Location
    $env:M01_MYSQL_ACCEPTANCE = $previousAcceptance
    $env:M01_MOCK_MAIL_ENABLED = $previousMock
}
