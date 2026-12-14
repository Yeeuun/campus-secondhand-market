$ErrorActionPreference = 'Stop'
if (-not $env:CAMPUSMARKET_SMTP_USERNAME -or -not $env:CAMPUSMARKET_SMTP_AUTH_CODE) {
    $path = Join-Path (Split-Path -Parent $PSScriptRoot) 'target/m01-smtp.dpapi'
    if (-not (Test-Path -LiteralPath $path)) { throw '请先在本机运行 Configure-M01Smtp.ps1；不要发送凭据到聊天。' }
    $secure = ConvertTo-SecureString (Get-Content -Raw -LiteralPath $path).Trim()
    $plain = ([pscredential]::new('smtp', $secure)).GetNetworkCredential().Password
    $settings = $plain | ConvertFrom-Json
    if (-not $env:CAMPUSMARKET_SMTP_USERNAME) { $env:CAMPUSMARKET_SMTP_USERNAME = $settings.username }
    if (-not $env:CAMPUSMARKET_SMTP_AUTH_CODE) { $env:CAMPUSMARKET_SMTP_AUTH_CODE = $settings.authorization }
    Remove-Variable secure,plain,settings
}
if (-not $env:CAMPUSMARKET_SMTP_FROM) { $env:CAMPUSMARKET_SMTP_FROM = $env:CAMPUSMARKET_SMTP_USERNAME }
