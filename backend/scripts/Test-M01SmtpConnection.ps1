$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'Import-M01SmtpEnvironment.ps1')
$previous = $env:M01_SMTP_CONNECTION_TEST
$env:M01_SMTP_CONNECTION_TEST = 'true'
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    mvn '-Dtest=SmtpConnectionTest' test
    if ($LASTEXITCODE -ne 0) { throw 'SMTP 连接认证未通过；没有发送邮件。请检查本机配置及网络。' }
} finally { Pop-Location; $env:M01_SMTP_CONNECTION_TEST = $previous }
