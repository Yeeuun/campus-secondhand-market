$ErrorActionPreference = 'Stop'
$m01Backend = Split-Path -Parent $PSScriptRoot
$account = Read-Host 'SMTP 邮箱地址（From 使用相同地址）'
if ($account -notmatch '^[^\s@<>]+@[^\s@<>]+\.[^\s@<>]+$') { throw '请输入单个合法邮箱地址' }
$authorization = Read-Host 'SMTP 授权码（隐藏输入，不是邮箱登录密码）' -AsSecureString
if ($authorization.Length -eq 0) { throw '授权码不能为空' }
$credential = [pscredential]::new($account, $authorization)
$payload = @{ username=$account; authorization=$credential.GetNetworkCredential().Password } | ConvertTo-Json
$securePayload = ConvertTo-SecureString $payload -AsPlainText -Force
$null = New-Item -ItemType Directory -Force -Path (Join-Path $m01Backend 'target')
$securePayload | ConvertFrom-SecureString | Set-Content -Encoding UTF8 -LiteralPath (Join-Path $m01Backend 'target/m01-smtp.dpapi')
Remove-Variable authorization,credential,payload,securePayload,account
Write-Host 'SMTP 配置已使用当前 Windows 用户 DPAPI 加密保存；未输出凭据。'
