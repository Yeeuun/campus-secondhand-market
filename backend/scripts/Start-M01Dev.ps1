$ErrorActionPreference = 'Stop'
# Credentials must already exist in this process environment; never guess/reset DB passwords.
if (-not $env:DB_PASSWORD) { throw 'Set DB_USERNAME and DB_PASSWORD in your local shell first. See docs/m01.' }
if (-not $env:M01_VERIFICATION_SECRET) {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $env:M01_VERIFICATION_SECRET = [Convert]::ToBase64String($bytes)
    Write-Host 'Generated an in-memory development HMAC key; do not use this launcher in production.'
}
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:M01_MOCK_MAIL_ENABLED = 'true'
Push-Location (Split-Path -Parent $PSScriptRoot)
try { mvn spring-boot:run } finally { Pop-Location }
