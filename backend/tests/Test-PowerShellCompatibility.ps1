param([Parameter(Mandatory=$true)][string]$BackendPath)
$ErrorActionPreference = 'Stop'
function Assert-Condition($Condition, $Message) { if (-not $Condition) { throw $Message } }
$source = Join-Path $BackendPath 'scripts'
foreach ($file in (Get-ChildItem -LiteralPath $source -Filter '*.ps1')) {
    $parseErrors=$null; $tokens=$null
    $null=[Management.Automation.Language.Parser]::ParseFile($file.FullName,[ref]$tokens,[ref]$parseErrors)
    Assert-Condition ($parseErrors.Count -eq 0) ('Syntax error: '+$file.Name)
}
# Every invocation uses fresh copies: never inspect or overwrite real credential files.
$isolated = Join-Path $BackendPath ('target/ps-compatibility/'+[Guid]::NewGuid().ToString('N'))
$null=New-Item -ItemType Directory -Force -Path (Join-Path $isolated 'scripts')
Copy-Item -Path (Join-Path $source '*.ps1') -Destination (Join-Path $isolated 'scripts')
$env:DB_URL='jdbc:mysql://127.0.0.1:3306/campus_market'
$env:DB_USERNAME='synthetic-user'
$env:DB_PASSWORD='synthetic-test-only'
$env:M01_VERIFICATION_SECRET='synthetic-only-key-material-not-a-real-key-0000'
$env:CAMPUSMARKET_SMTP_USERNAME=$null
$env:CAMPUSMARKET_SMTP_AUTH_CODE=$null
$env:CAMPUSMARKET_SMTP_FROM=$null
$global:securePrompt=$false
function Read-Host {
    param([string]$Prompt,[switch]$AsSecureString)
    if ($AsSecureString) { $global:securePrompt=$true; return (ConvertTo-SecureString 'synthetic-test-only' -AsPlainText -Force) }
    return 'sender@example.invalid'
}
$scripts=Join-Path $isolated 'scripts'
$null=& (Join-Path $scripts 'Configure-M01Smtp.ps1') 6>$null
Assert-Condition $global:securePrompt 'Secure input prompt was not used'
$encrypted=Get-Content -Raw -LiteralPath (Join-Path $isolated 'target/m01-smtp.dpapi')
Assert-Condition (-not $encrypted.Contains('synthetic-test-only')) 'Plaintext was saved'
& (Join-Path $scripts 'Import-M01SmtpEnvironment.ps1')
Assert-Condition ($env:CAMPUSMARKET_SMTP_AUTH_CODE -eq 'synthetic-test-only') 'DPAPI round trip failed'
$global:mysqlCalled=$false
function mysql { $global:mysqlCalled=$true; $global:LASTEXITCODE=0 }
function mvn { $global:mockMode=$env:M01_MOCK_MAIL_ENABLED; $global:smtpMode=$env:M01_SMTP_ENABLED; $global:LASTEXITCODE=0 }
& (Join-Path $scripts 'Import-M01LocalEnvironment.ps1') -DatabaseOnly
$fakeDbSecret=ConvertTo-SecureString 'synthetic-db-only' -AsPlainText -Force
$fakeDbSecret | ConvertFrom-SecureString | Set-Content -Encoding UTF8 -LiteralPath (Join-Path $isolated 'target/m01-db-password.dpapi')
$env:DB_PASSWORD=$null
& (Join-Path $scripts 'Import-M01LocalEnvironment.ps1') -DatabaseOnly
Assert-Condition ($env:DB_PASSWORD -eq 'synthetic-db-only') 'MySQL DPAPI import failed'
& (Join-Path $scripts 'Inspect-M01Database.ps1')
Assert-Condition $global:mysqlCalled 'MySQL script did not invoke the test double'
& (Join-Path $scripts 'Start-M01Dev.ps1') -MailMode Mock
Assert-Condition ($global:mockMode -eq 'true' -and $global:smtpMode -eq 'false') 'Mock startup mode failed'
& (Join-Path $scripts 'Start-M01Dev.ps1') -MailMode Smtp
Assert-Condition ($global:mockMode -eq 'false' -and $global:smtpMode -eq 'true') 'SMTP startup mode failed'
& (Join-Path $scripts 'Test-M01SmtpConnection.ps1')
& (Join-Path $scripts 'Test-M01MySql.ps1')
# Exercise key generation and encrypted key reimport with isolated synthetic files.
$env:M01_VERIFICATION_SECRET=$null
& (Join-Path $scripts 'Import-M01LocalEnvironment.ps1')
Assert-Condition ($env:M01_VERIFICATION_SECRET.Length -ge 32) 'HMAC key generation failed'
$env:M01_VERIFICATION_SECRET=$null
& (Join-Path $scripts 'Import-M01LocalEnvironment.ps1')
Assert-Condition ($env:M01_VERIFICATION_SECRET.Length -ge 32) 'HMAC DPAPI import failed'
Write-Output ('PASS: PowerShell '+$PSVersionTable.PSVersion.ToString()+' syntax, secure input, DPAPI, MySQL adapters, SMTP adapters and startup modes')
