param([switch]$DatabaseOnly)
$ErrorActionPreference = 'Stop'
# Windows-only local development helper. Never print credential values.
$m01Backend = Split-Path -Parent $PSScriptRoot
foreach ($name in @('DB_URL', 'DB_USERNAME')) {
    if (-not [Environment]::GetEnvironmentVariable($name)) {
        [Environment]::SetEnvironmentVariable($name, [Environment]::GetEnvironmentVariable($name, 'User'))
    }
}
if ($env:DB_URL -notmatch '^jdbc:mysql://127\.0\.0\.1:3306/campus_market(?:\?|$)') {
    throw 'This launcher requires the local campus_market MySQL URL; no connection attempted.'
}
if (-not $env:DB_USERNAME) { throw 'Configure DB_USERNAME for this project first.' }
if (-not $env:DB_PASSWORD) {
    $passwordPath = Join-Path $m01Backend 'target/m01-db-password.dpapi'
    if (-not (Test-Path -LiteralPath $passwordPath)) { throw 'DB_PASSWORD unavailable; see M01 database design for local DPAPI setup.' }
    $securePassword = ConvertTo-SecureString (Get-Content -Raw -LiteralPath $passwordPath).Trim()
    $env:DB_PASSWORD = ([pscredential]::new($env:DB_USERNAME, $securePassword)).GetNetworkCredential().Password
    Remove-Variable securePassword
}
if (-not $DatabaseOnly -and -not $env:M01_VERIFICATION_SECRET) {
    $keyPath = Join-Path $m01Backend 'target/m01-verification-secret.dpapi'
    if (-not (Test-Path -LiteralPath $keyPath)) {
        $null = New-Item -ItemType Directory -Force -Path (Split-Path -Parent $keyPath)
        $bytes = New-Object byte[] 32
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        $generatedKey = ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
        $generatedKey | ConvertFrom-SecureString | Set-Content -Encoding UTF8 -LiteralPath $keyPath
        Remove-Variable generatedKey,bytes
    }
    $secureKey = ConvertTo-SecureString (Get-Content -Raw -LiteralPath $keyPath).Trim()
    $env:M01_VERIFICATION_SECRET = ([pscredential]::new('m01', $secureKey)).GetNetworkCredential().Password
    Remove-Variable secureKey
}
