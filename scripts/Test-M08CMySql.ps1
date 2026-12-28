param(
    [Parameter(Mandatory)][string]$IntegratedBackend,
    [string]$BaseUrl = 'http://127.0.0.1:8081',
    [string]$MySql = 'C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe',
    [string]$ReportPath
)
$ErrorActionPreference = 'Stop'
if ($BaseUrl -ne 'http://127.0.0.1:8081') { throw 'This fixture targets the isolated loopback server only.' }
if (-not $env:MYSQL_PWD) { throw 'Provide the isolated database password through MYSQL_PWD.' }
$checks = [Collections.Generic.List[string]]::new()
function Assert-CeEqual($Actual, $Expected, [string]$Label) {
    if ($Actual -ne $Expected) { throw "$Label failed. Expected [$Expected], actual [$Actual]." }
    $checks.Add($Label)
    Write-Host "PASS $Label"
}
function Invoke-CeSql([string]$Sql) {
    $rows = & $MySql --host=127.0.0.1 --user=ce_1214 --database=campus_market_ce_1214 --batch --skip-column-names --execute=$Sql
    if ($LASTEXITCODE -ne 0) { throw 'Isolated database query failed.' }
    return $rows -join "`n"
}
function Invoke-CeApi([string]$Method, [string]$Path, $Client, $Body, [int]$ExpectedStatus=200, [string]$ExpectedCode='OK', [switch]$WithoutCsrf) {
    $args = @{ Uri="$BaseUrl/api/v1$Path"; Method=$Method; WebSession=$Client.Session; SkipHttpErrorCheck=$true }
    if ($null -ne $Body) { $args.ContentType='application/json'; $args.Body=($Body | ConvertTo-Json -Compress) }
    if ($Method -ne 'GET' -and -not $WithoutCsrf) { $args.Headers=@{ 'X-CSRF-TOKEN'=$Client.Csrf } }
    $response = Invoke-WebRequest @args
    $json = $response.Content | ConvertFrom-Json
    Assert-CeEqual ([int]$response.StatusCode) $ExpectedStatus "$Method $Path HTTP"
    Assert-CeEqual $json.code $ExpectedCode "$Method $Path code"
    return $json
}
function New-CeClient([string]$Email) {
    $client = [pscustomobject]@{ Session=[Microsoft.PowerShell.Commands.WebRequestSession]::new(); Csrf='' }
    $client.Csrf=(Invoke-CeApi GET '/auth/csrf' $client $null).data.token
    if ($Email) {
        $null=Invoke-CeApi POST '/auth/code' $client @{email=$Email}
        $hash=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($Email))).ToLowerInvariant()
        $mail=Get-Content -Raw -LiteralPath (Join-Path $IntegratedBackend "target/m01-mailbox/$hash.txt")
        if ($mail -notmatch '(?m)^Code: ([0-9]{6})') { throw 'Mock delivery did not contain a verification code.' }
        $null=Invoke-CeApi POST '/auth/login' $client @{email=$Email;code=$Matches[1]}
        $client.Csrf=(Invoke-CeApi GET '/auth/csrf' $client $null).data.token
    }
    return $client
}
function Get-CeOrderSnapshot([long]$Id) {
    return Invoke-CeSql "SELECT JSON_OBJECT('state',o.status,'cancelBy',o.cancel_by,'reason',o.cancel_reason,'item',i.status,'audit',(SELECT COUNT(*) FROM audit_log WHERE target_type='order' AND target_id=o.id),'messages',(SELECT COUNT(*) FROM message WHERE event_key LIKE CONCAT('order:',o.id,':%')),'conversations',(SELECT COUNT(*) FROM conversation WHERE item_id=i.id)) FROM trade_order o JOIN item i ON i.id=o.item_id WHERE o.id=$Id"
}
function Invoke-CeImageUpload($Client, [string]$Path, [string]$Usage) {
    $handler=[Net.Http.HttpClientHandler]::new()
    $handler.CookieContainer=$Client.Session.Cookies
    $http=[Net.Http.HttpClient]::new($handler)
    $form=[Net.Http.MultipartFormDataContent]::new()
    try {
        $http.DefaultRequestHeaders.Add('X-CSRF-TOKEN',$Client.Csrf)
        $file=[Net.Http.ByteArrayContent]::new([IO.File]::ReadAllBytes($Path))
        $file.Headers.ContentType=[Net.Http.Headers.MediaTypeHeaderValue]::new('image/png')
        $form.Add($file,'file',[IO.Path]::GetFileName($Path))
        $form.Add([Net.Http.StringContent]::new($Usage),'usage')
        $response=$http.PostAsync("$BaseUrl/api/v1/uploads",$form).GetAwaiter().GetResult()
        return [pscustomobject]@{StatusCode=[int]$response.StatusCode;Content=$response.Content.ReadAsStringAsync().GetAwaiter().GetResult()}
    } finally { $form.Dispose(); $http.Dispose() }
}

Assert-CeEqual (Invoke-CeSql 'SELECT DATABASE()') 'campus_market_ce_1214' 'isolated MySQL schema'
$guest=New-CeClient ''
$null=Invoke-CeApi GET '/users/me' $guest $null 401 'SESSION_EXPIRED'
$null=Invoke-CeApi POST '/admin/orders/950002/cancel' $guest @{reason='denied'} 401 'SESSION_EXPIRED'
$admin=New-CeClient 'ce_admin@mail.szpu.edu.cn'
$buyer=New-CeClient 'ce_buyer@mail.szpu.edu.cn'
$seller=New-CeClient 'ce_seller@mail.szpu.edu.cn'
Assert-CeEqual (Invoke-CeApi GET '/users/me' $admin $null).data.role 'admin' 'real M01 admin identity'
$before=Get-CeOrderSnapshot 950002
$null=Invoke-CeApi POST '/admin/orders/950002/cancel' $buyer @{reason='denied'} 403 'FORBIDDEN'
$null=Invoke-CeApi POST '/admin/orders/950002/cancel' $admin @{reason='denied'} 403 'CSRF_INVALID' -WithoutCsrf
Assert-CeEqual (Get-CeOrderSnapshot 950002) $before 'forbidden and missing CSRF cause no writes'
$null=Invoke-CeApi POST '/admin/orders/999999/cancel' $admin @{reason='missing'} 404 'ORDER_NOT_FOUND'
$null=Invoke-CeApi POST '/admin/orders/0/cancel' $admin @{reason='invalid'} 400 'INVALID_INPUT'
$null=Invoke-CeApi POST '/admin/orders/950002/cancel' $admin @{reason='   '} 400 'INVALID_INPUT'
$null=Invoke-CeApi POST '/admin/orders/950002/cancel' $admin @{reason=('x'*201)} 400 'INVALID_INPUT'

# Read a real profile through the A-to-B adapter, including privacy checks.
$profile=(Invoke-CeApi GET '/users/910003/profile' $buyer $null).data
Assert-CeEqual $profile.onSale.status 'AVAILABLE' 'real public profile item adapter'
Assert-CeEqual $profile.onSale.items.Count 1 'public profile reads actual on-sale item'
Assert-CeEqual ($profile.user.PSObject.Properties.Name -contains 'email') $false 'public profile hides email'
Assert-CeEqual ($profile.user.PSObject.Properties.Name -contains 'role') $false 'public profile hides role'

# Shared upload endpoint must retain B's invalid-image error instead of returning 500.
$invalid=Join-Path $IntegratedBackend 'target/ce-invalid.png'
[IO.File]::WriteAllBytes($invalid,[byte[]](1,2,3))
$upload=Invoke-CeImageUpload $admin $invalid 'item'
Assert-CeEqual ([int]$upload.StatusCode) 400 'real invalid item image upload HTTP'
Assert-CeEqual (($upload.Content|ConvertFrom-Json).code) 'INVALID_IMAGE' 'real invalid item image upload code'
$valid=Join-Path $IntegratedBackend 'target/ce-valid.png'
$bitmap=[Drawing.Bitmap]::new(2,2)
try { $bitmap.Save($valid,[Drawing.Imaging.ImageFormat]::Png) } finally { $bitmap.Dispose() }
foreach($usage in @('item','avatar')) {
    $uploaded=Invoke-CeImageUpload $admin $valid $usage
    Assert-CeEqual ([int]$uploaded.StatusCode) 201 "real valid $usage image upload HTTP"
    Assert-CeEqual (($uploaded.Content|ConvertFrom-Json).data.usage) $usage "real valid $usage image upload usage"
}

foreach($case in @(@(950001,'on_sale'),@(950002,'on_sale'),@(950003,'off_shelf'),@(950004,'off_shelf'),@(950008,'off_shelf'))) {
    $id=[long]$case[0]
    $response=Invoke-CeApi POST "/admin/orders/$id/cancel" $admin @{reason='  CE live verification  ';actorId=123}
    Assert-CeEqual $response.data.status 'cancelled' "order $id cancelled"
    Assert-CeEqual (Invoke-CeSql "SELECT cancel_by FROM trade_order WHERE id=$id") 'admin' "order $id admin source"
    Assert-CeEqual (Invoke-CeSql "SELECT status FROM item WHERE id=$($id-30000)") $case[1] "order $id B item policy"
    Assert-CeEqual (Invoke-CeSql "SELECT CONCAT(actor_id,':',reason) FROM audit_log WHERE target_type='order' AND target_id=$id AND action='ORDER_CANCELLED'") '910001:CE live verification' "order $id trusted audit and trimmed reason"
    Assert-CeEqual (Invoke-CeSql "SELECT COUNT(*) FROM message WHERE event_key LIKE 'order:${id}:ADMIN_CANCELLED:%' AND msg_type='system_notice'") 2 "order $id actual M05 notices"
}
$committed=Get-CeOrderSnapshot 950002
$null=Invoke-CeApi POST '/admin/orders/950002/cancel' $admin @{reason='repeat'} 409 'ORDER_STATE_CONFLICT'
Assert-CeEqual (Get-CeOrderSnapshot 950002) $committed 'repeat does not write or notify'
foreach($id in @(950005,950009,950010)) {
    $snapshot=Get-CeOrderSnapshot $id
    $null=Invoke-CeApi POST "/admin/orders/$id/cancel" $admin @{reason='terminal'} 409 'ORDER_STATE_CONFLICT'
    Assert-CeEqual (Get-CeOrderSnapshot $id) $snapshot "terminal order $id preserved"
}
foreach($failure in @(@(950006,'ce-audit-failure'),@(950007,'ce-notice-failure'))) {
    $id=[long]$failure[0]
    $snapshot=Get-CeOrderSnapshot $id
    $null=Invoke-CeApi POST "/admin/orders/$id/cancel" $admin @{reason=$failure[1]} 500 'INTERNAL_ERROR'
    Assert-CeEqual (Get-CeOrderSnapshot $id) $snapshot "order $id MySQL rollback of order item conversation messages audit"
}

$thread=Invoke-CeSql 'SELECT id FROM conversation WHERE item_id=920002 AND buyer_id=910002'
foreach($participant in @($buyer,$seller)) {
    $history=(Invoke-CeApi GET "/conversations/$thread/messages" $participant $null).data
    Assert-CeEqual $history.items.Count 1 'participant sees exactly its own system notice'
    Assert-CeEqual $history.items[0].content '订单已由管理员取消。' 'participant reads actual cancellation message'
}
$logs=(Invoke-CeApi GET '/admin/audit-logs?page=1&size=100' $admin $null).data
Assert-CeEqual $logs.items.Count 5 'admin API reads five committed cancellation audits'
$report=[pscustomobject]@{checkedAt=(Get-Date -Format o);baseUrl=$BaseUrl;database='campus_market_ce_1214';passed=$checks.Count;checks=$checks}
if($ReportPath) { $report|ConvertTo-Json -Depth 5|Set-Content -Encoding utf8 -LiteralPath $ReportPath }
Write-Host "Completed $($checks.Count) real MySQL/HTTP checks."
