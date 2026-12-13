$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'Import-M01LocalEnvironment.ps1')
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:M01_MOCK_MAIL_ENABLED = 'true'
Push-Location (Split-Path -Parent $PSScriptRoot)
try { mvn spring-boot:run } finally { Pop-Location }
