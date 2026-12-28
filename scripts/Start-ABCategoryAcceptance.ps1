# Run interactively from the repository root. Starts separate project-only ports 18088 and 5182.
# Does not stop or restart the existing 8080/5173 services. Keep the independent DB password local.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$database = 'campus_market_cross_test'
$check = & mysql --login-path=campus-test "--database=$database" --batch --skip-column-names --execute="SELECT DATABASE(); SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('user_notification','keyword_subscription','wanted_post'); SELECT SUBSTRING_INDEX(CURRENT_USER(),'@',1);"
if ($LASTEXITCODE -ne 0 -or $check.Count -ne 3 -or $check[0].Trim() -ne $database -or $check[1].Trim() -ne '3') {
    throw 'Isolated database or user_notification migration not verified. No service started.'
}
foreach ($port in 18088, 5182) {
    if (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue) {
        throw "Port $port is already in use. Inspect its PID and full command line before proceeding."
    }
}
$backend = Join-Path $root 'backend'
$frontend = Join-Path $root 'frontend'
function Set-TemporaryEnvironment($values) {
    $previous = @{}
    foreach ($name in $values.Keys) {
        $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
        [Environment]::SetEnvironmentVariable($name, $values[$name], 'Process')
    }
    return $previous
}
function Restore-Environment($previous) {
    foreach ($name in $previous.Keys) {
        [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process')
    }
}
$password = Read-Host 'Independent test database JDBC password' -AsSecureString
$previousBackendEnv = $null
try {
    $secretBytes = New-Object byte[] 32
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $random.GetBytes($secretBytes) } finally { $random.Dispose() }
    $backendEnv = @{
        DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_market_cross_test?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
        DB_USERNAME = $check[2].Trim()
        DB_PASSWORD = ([pscredential]::new($check[2].Trim(), $password)).GetNetworkCredential().Password
        M01_VERIFICATION_SECRET = [Convert]::ToBase64String($secretBytes)
        M01_MOCK_MAIL_ENABLED = 'true'
        M01_MOCK_MAILBOX_DIR = './target/ab-category-browser-mailbox'
        UPLOAD_DIR = './target/ab-category-browser-uploads'
        SERVER_PORT = '18088'
        SPRING_PROFILES_ACTIVE = 'dev'
        M04_ORDER_ENABLED = 'true'
        M05_RISK_ENABLED = 'true'
        M10_LOCAL_MODEL_MODE = 'success'
    }
    $previousBackendEnv = Set-TemporaryEnvironment $backendEnv
    $maven = (Get-Command mvn.cmd -ErrorAction Stop).Source
    $backendProcess = Start-Process -FilePath $maven -ArgumentList 'spring-boot:run' -WorkingDirectory $backend -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput (Join-Path $backend 'target/ab-category-browser-backend.out.log') `
        -RedirectStandardError (Join-Path $backend 'target/ab-category-browser-backend.err.log')
} finally {
    if ($previousBackendEnv) { Restore-Environment $previousBackendEnv }
    if ($backendEnv) { $backendEnv['DB_PASSWORD'] = '' }
    if ($secretBytes) { [Array]::Clear($secretBytes, 0, $secretBytes.Length) }
    $password.Dispose()
}
$healthy = $false
for ($attempt = 0; $attempt -lt 45; $attempt++) {
    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:18088/api/v1/health' -TimeoutSec 2
        if ($response.StatusCode -eq 200) { $healthy = $true; break }
    } catch { }
    Start-Sleep -Seconds 1
}
if (-not $healthy) { throw "Project backend did not become healthy on 18088. Wrapper PID: $($backendProcess.Id). Inspect ignored backend/target/ab-category-browser-backend.*.log. No process was stopped." }
$node = (Get-Command node.exe -ErrorAction Stop).Source
$vite = Join-Path $frontend 'node_modules/vite/bin/vite.js'
$viteLogDir = Join-Path $frontend 'node_modules/.cache'
New-Item -ItemType Directory -Path $viteLogDir -Force | Out-Null
$oldViteTarget = [Environment]::GetEnvironmentVariable('VITE_DEV_API_TARGET', 'Process')
try {
    [Environment]::SetEnvironmentVariable('VITE_DEV_API_TARGET', 'http://127.0.0.1:18088', 'Process')
    $frontendProcess = Start-Process -FilePath $node -ArgumentList @($vite,'--host','127.0.0.1','--port','5182','--strictPort') `
        -WorkingDirectory $frontend -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput (Join-Path $viteLogDir 'ab-category-browser-vite.out.log') `
        -RedirectStandardError (Join-Path $viteLogDir 'ab-category-browser-vite.err.log')
} finally { [Environment]::SetEnvironmentVariable('VITE_DEV_API_TARGET', $oldViteTarget, 'Process') }
for ($attempt = 0; $attempt -lt 20; $attempt++) {
    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:5182/' -TimeoutSec 2
        if ($response.StatusCode -eq 200) {
            Write-Host "Backend http://127.0.0.1:18088/api/v1/health (wrapper PID $($backendProcess.Id))"
            Write-Host "Frontend http://127.0.0.1:5182/messages (Vite PID $($frontendProcess.Id))"
            return
        }
    } catch { }
    Start-Sleep -Seconds 1
}
throw "Vite did not become healthy on 5182. PID: $($frontendProcess.Id). No process was stopped."
