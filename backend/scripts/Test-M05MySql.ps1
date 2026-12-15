$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'Import-M01LocalEnvironment.ps1')
$previousAcceptance = $env:M05_MYSQL_ACCEPTANCE
$env:M05_MYSQL_ACCEPTANCE = 'true'
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    mvn '-Dtest=M05MySqlAcceptanceTest' test
    if ($LASTEXITCODE -ne 0) { throw 'M05 MySQL acceptance failed. Inspect retained synthetic records.' }
} finally {
    Pop-Location
    $env:M05_MYSQL_ACCEPTANCE = $previousAcceptance
}
