param([ValidateSet('Mock','Smtp')][string]$MailMode='Mock')
$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'Import-M01LocalEnvironment.ps1')
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:M01_MOCK_MAIL_ENABLED = if ($MailMode -eq 'Mock') { 'true' } else { 'false' }
$env:M01_SMTP_ENABLED = if ($MailMode -eq 'Smtp') { 'true' } else { 'false' }
if ($MailMode -eq 'Smtp') { & (Join-Path $PSScriptRoot 'Import-M01SmtpEnvironment.ps1') }
Push-Location (Split-Path -Parent $PSScriptRoot)
try { mvn spring-boot:run } finally { Pop-Location }
