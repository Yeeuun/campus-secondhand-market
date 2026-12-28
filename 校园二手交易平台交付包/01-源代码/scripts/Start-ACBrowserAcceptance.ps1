# Interactive isolated browser environment. Never stops existing processes.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$database = 'campus_market_cross_test'
$check = & mysql --login-path=campus-test "--database=$database" --batch --skip-column-names --execute="SELECT DATABASE(); SELECT SUBSTRING_INDEX(CURRENT_USER(),'@',1);"
if ($LASTEXITCODE -ne 0 -or $check.Count -ne 2 -or $check[0].Trim() -ne $database) { throw 'Independent test database not verified.' }
foreach ($port in 18081, 5175) {
    if (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue) { throw "Port $port is in use. No process was stopped." }
}
$password = Read-Host 'Independent test database JDBC password' -AsSecureString
$keySecret = $null
$previous = @{}
try {
    if (-not $env:DEEPSEEK_API_KEY) { $keySecret = Read-Host 'DeepSeek API key (local only)' -AsSecureString }
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $bytes = New-Object byte[] 32
    try { $random.GetBytes($bytes) } finally { $random.Dispose() }
    $values = @{
        DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_market_cross_test?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
        DB_USERNAME = $check[1].Trim()
        DB_PASSWORD = ([pscredential]::new($check[1].Trim(), $password)).GetNetworkCredential().Password
        M01_VERIFICATION_SECRET = [Convert]::ToBase64String($bytes)
        M01_MOCK_MAIL_ENABLED = 'true'
        M01_MOCK_MAILBOX_DIR = './target/ac-browser-mailbox'
        UPLOAD_DIR = './target/ac-browser-uploads'
        SERVER_PORT = '18081'
        SPRING_PROFILES_ACTIVE = 'dev,deepseek'
        M04_ORDER_ENABLED = 'true'
        VITE_DEV_API_TARGET = 'http://127.0.0.1:18081'
    }
    if ($keySecret) { $values['DEEPSEEK_API_KEY'] = ([pscredential]::new('local', $keySecret)).GetNetworkCredential().Password }
    foreach ($name in $values.Keys) {
        $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
        [Environment]::SetEnvironmentVariable($name, $values[$name], 'Process')
    }
    $backend = Join-Path $root 'backend'
    $frontend = Join-Path $root 'frontend'
    $maven = (Get-Command mvn.cmd -ErrorAction Stop).Source
    $backendProcess = Start-Process -FilePath $maven -ArgumentList 'spring-boot:run' -WorkingDirectory $backend -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput (Join-Path $backend 'target/ac-browser-backend.out.log') -RedirectStandardError (Join-Path $backend 'target/ac-browser-backend.err.log')
    $healthy = $false
    for ($i=0; $i -lt 60; $i++) {
        try { $r = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:18081/api/v1/health' -TimeoutSec 2; if ($r.StatusCode -eq 200) { $healthy = $true; break } } catch { }
        Start-Sleep -Seconds 1
    }
    if (-not $healthy) { throw "Backend failed health check. Wrapper PID $($backendProcess.Id). Inspect backend/target/ac-browser-backend.*.log." }
    $node = (Get-Command node.exe -ErrorAction Stop).Source
    $vite = Join-Path $frontend 'node_modules/vite/bin/vite.js'
    $frontendProcess = Start-Process -FilePath $node -ArgumentList @($vite,'--host','127.0.0.1','--port','5175','--strictPort') -WorkingDirectory $frontend -WindowStyle Hidden -PassThru
    for ($i=0; $i -lt 20; $i++) {
        try { $r = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:5175/' -TimeoutSec 2; if ($r.StatusCode -eq 200) {
            Write-Host "Backend http://127.0.0.1:18081 (wrapper PID $($backendProcess.Id))"
            Write-Host "Frontend http://127.0.0.1:5175/messages (Vite PID $($frontendProcess.Id))"
            return
        } } catch { }
        Start-Sleep -Seconds 1
    }
    throw "Vite failed health check. PID $($frontendProcess.Id)."
} finally {
    foreach ($name in $previous.Keys) { [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process') }
    if ($values) { $values['DB_PASSWORD'] = ''; $values['DEEPSEEK_API_KEY'] = '' }
    if ($bytes) { [Array]::Clear($bytes, 0, $bytes.Length) }
    $password.Dispose()
    if ($keySecret) { $keySecret.Dispose() }
}
