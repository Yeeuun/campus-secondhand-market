<#
.SYNOPSIS
  M02（商品发布与三态管理）/ M03（检索与收藏）回归脚本，用于 ABC 集成环境。

.DESCRIPTION
  只通过 HTTP 调用，不直接读写数据库。需要已登录的 Session Cookie 与 CSRF Token，
  由联调负责人提供，脚本不实现登录流程、不保存任何账号口令。

  获取方式：浏览器登录后，开发者工具 → Application → Cookies 复制 JSESSIONID；
  再访问 GET /api/v1/auth/csrf 取 token。

  脚本会创建 1 条测试商品并在结束时下架（不物理删除），发表与收藏用例复用同一账号。

.EXAMPLE
  powershell -File scripts/m02_m03_regression.ps1 `
    -BaseUrl http://127.0.0.1:8080 `
    -Cookie "JSESSIONID=XXXX" -CsrfToken "YYYY" -CategoryId 1 `
    -ImagePath .\test.jpg
#>
param(
    [string]$BaseUrl = "http://127.0.0.1:8080",
    [Parameter(Mandatory = $true)][string]$Cookie,
    [Parameter(Mandatory = $true)][string]$CsrfToken,
    [int]$CategoryId = 1,
    [string]$ImagePath = "",
    [string]$OtherCookie = "",
    [string]$Keyword = "回归"
)

$ErrorActionPreference = "Stop"
$script:pass = 0
$script:fail = 0
$script:rows = @()

function Invoke-Api {
    param(
        [string]$Method,
        [string]$Path,
        $Body = $null,
        [switch]$Anonymous,
        [string]$CookieValue = ""
    )
    $headers = @{ "Accept" = "application/json" }
    if (-not $Anonymous) { $headers["X-CSRF-TOKEN"] = $CsrfToken }
    $effective = if ($Anonymous) { "" } elseif ($CookieValue -ne "") { $CookieValue } else { $Cookie }
    if ($effective -ne "") { $headers["Cookie"] = $effective }

    $request = @{
        Uri             = "$BaseUrl$Path"
        Method          = $Method
        Headers         = $headers
        UseBasicParsing = $true
    }
    if ($null -ne $Body) {
        $json = $Body | ConvertTo-Json -Depth 6 -Compress
        $request["Body"] = [Text.Encoding]::UTF8.GetBytes($json)
        $request["ContentType"] = "application/json; charset=utf-8"
    }

    try {
        $response = Invoke-WebRequest @request
        return @{
            Status = [int]$response.StatusCode
            Json   = ($response.Content | ConvertFrom-Json)
            Raw    = $response.Content
        }
    }
    catch {
        $webResponse = $_.Exception.Response
        if ($null -eq $webResponse) { throw }
        $reader = New-Object IO.StreamReader($webResponse.GetResponseStream())
        $content = $reader.ReadToEnd()
        $parsed = $null
        try { $parsed = $content | ConvertFrom-Json } catch { }
        return @{
            Status = [int]$webResponse.StatusCode
            Json   = $parsed
            Raw    = $content
        }
    }
}

function Assert-Equal {
    param([string]$Name, $Actual, $Expected)
    $ok = "$Actual" -eq "$Expected"
    if ($ok) { $script:pass++ } else { $script:fail++ }
    $script:rows += [pscustomobject]@{
        结果 = if ($ok) { "PASS" } else { "FAIL" }
        用例 = $Name
        期望 = $Expected
        实际 = $Actual
    }
}

Write-Host "== 0. 连通性 ==" -ForegroundColor Cyan
$health = Invoke-Api -Method GET -Path "/api/v1/health" -Anonymous
Assert-Equal "健康检查 200" $health.Status 200

if ($OtherCookie -eq "") {
    Write-Host "未提供 -OtherCookie，跳过越权类用例（TC-P1-02-015 / TC-P1-03-014）" -ForegroundColor Yellow
}

# ---------------- M02 发布 ----------------

Write-Host "== 1. M02 发布 ==" -ForegroundColor Cyan
$publish = Invoke-Api -Method POST -Path "/api/v1/items" -Body @{
    title       = "回归测试商品 $Keyword"
    categoryId  = $CategoryId
    price       = 19.90
    condition   = 2
    description = "自动化回归创建，请勿手动修改"
    imageUrls   = @("/uploads/202612/regression.jpg")
}
Assert-Equal "TC-P1-02-001 发布成功" $publish.Status 200
Assert-Equal "TC-P1-02-002 发布即 on_sale" $publish.Json.data.status "on_sale"
Assert-Equal "TC-P1-02-002 发布即 pending 审核" $publish.Json.data.auditStatus "pending"
$itemId = $publish.Json.data.id

Write-Host "== 2. M02 参数校验 ==" -ForegroundColor Cyan
$shortTitle = Invoke-Api -Method POST -Path "/api/v1/items" -Body @{
    title = "短"; categoryId = $CategoryId; price = 1.00; condition = 1
    description = "x"; imageUrls = @("/uploads/202612/regression.jpg")
}
Assert-Equal "TC-P1-02-003 标题过短 400" $shortTitle.Status 400

$badCondition = Invoke-Api -Method POST -Path "/api/v1/items" -Body @{
    title = "回归成色非法"; categoryId = $CategoryId; price = 1.00; condition = 5
    description = "x"; imageUrls = @("/uploads/202612/regression.jpg")
}
Assert-Equal "TC-P1-02-004 成色越界 400" $badCondition.Status 400

$noImage = Invoke-Api -Method POST -Path "/api/v1/items" -Body @{
    title = "回归无图商品"; categoryId = $CategoryId; price = 1.00; condition = 1
    description = "x"; imageUrls = @()
}
Assert-Equal "TC-P1-02-005 无图片 400" $noImage.Status 400

$badUrl = Invoke-Api -Method POST -Path "/api/v1/items" -Body @{
    title = "回归非法图片地址"; categoryId = $CategoryId; price = 1.00; condition = 1
    description = "x"; imageUrls = @("http://evil.example.com/a.jpg")
}
Assert-Equal "TC-P1-02-006 图片地址白名单 400" $badUrl.Status 400

Write-Host "== 3. M02 编辑与三态 ==" -ForegroundColor Cyan
$update = Invoke-Api -Method PUT -Path "/api/v1/items/$itemId" -Body @{
    title = "回归测试商品 $Keyword（已编辑）"
    categoryId = $CategoryId; price = 29.90; condition = 3
    description = "编辑后描述"; imageUrls = @("/uploads/202612/regression.jpg")
}
Assert-Equal "TC-P1-02-010 编辑成功" $update.Status 200
Assert-Equal "TC-P1-02-010 编辑后重新待审" $update.Json.data.auditStatus "pending"

$mine = Invoke-Api -Method GET -Path "/api/v1/items/mine?page=1&pageSize=10"
Assert-Equal "TC-P1-02-013 我的发布 200" $mine.Status 200
$mineHit = @($mine.Json.data.items | Where-Object { $_.id -eq $itemId }).Count
Assert-Equal "TC-P1-02-013 我的发布含新商品" $mineHit 1

$offShelf = Invoke-Api -Method PUT -Path "/api/v1/items/$itemId/status" -Body @{ action = "off_shelf" }
Assert-Equal "TC-P1-02-017 卖家下架 200" $offShelf.Status 200

$myDetail = Invoke-Api -Method GET -Path "/api/v1/items/$itemId"
Assert-Equal "TC-P1-02-018 卖家仍可见下架详情" $myDetail.Status 200
Assert-Equal "TC-P1-02-018 下架来源为 seller" $myDetail.Json.data.offShelfSource "seller"
Assert-Equal "TC-P1-02-018 卖家看到完整详情" $myDetail.Json.data.restricted $false

if ($OtherCookie -ne "") {
    $otherDetail = Invoke-Api -Method GET -Path "/api/v1/items/$itemId" -CookieValue $OtherCookie
    Assert-Equal "TC-P1-02-019 他人访问自主下架商品 403" $otherDetail.Status 403
}

$onShelf = Invoke-Api -Method PUT -Path "/api/v1/items/$itemId/status" -Body @{ action = "on_shelf" }
Assert-Equal "TC-P1-02-020 重新上架 200" $onShelf.Status 200

$anonymous = Invoke-Api -Method GET -Path "/api/v1/items" -Anonymous
Assert-Equal "TC-P1-02-024 未登录 401" $anonymous.Status 401

# ---------------- M03 检索 ----------------

Write-Host "== 4. M03 检索 ==" -ForegroundColor Cyan
$search = Invoke-Api -Method GET -Path "/api/v1/items?keyword=$([uri]::EscapeDataString($Keyword))&page=1&pageSize=12"
Assert-Equal "TC-P1-03-001 关键词检索 200" $search.Status 200
$searchHit = @($search.Json.data.items | Where-Object { $_.id -eq $itemId }).Count
Assert-Equal "TC-P1-03-001 检索命中新商品" $searchHit 1
Assert-Equal "TC-P1-03-001 分页字段完整" ($null -ne $search.Json.data.total) $true

$badPrice = Invoke-Api -Method GET -Path "/api/v1/items?minPrice=100&maxPrice=10"
Assert-Equal "TC-P1-03-008 价格区间颠倒 400" $badPrice.Status 400

# ---------------- M03 收藏 ----------------

Write-Host "== 5. M03 收藏 ==" -ForegroundColor Cyan
$favAdd = Invoke-Api -Method POST -Path "/api/v1/favorites/$itemId"
Assert-Equal "TC-P1-03-016 收藏 200" $favAdd.Status 200

$favAgain = Invoke-Api -Method POST -Path "/api/v1/favorites/$itemId"
Assert-Equal "TC-P1-03-016 重复收藏幂等 200" $favAgain.Status 200

$favList = Invoke-Api -Method GET -Path "/api/v1/favorites?page=1&pageSize=10"
Assert-Equal "TC-P1-03-018 收藏列表 200" $favList.Status 200
$favHit = @($favList.Json.data.items | Where-Object { $_.id -eq $itemId }).Count
Assert-Equal "TC-P1-03-018 收藏列表含该商品" $favHit 1

$detailFav = Invoke-Api -Method GET -Path "/api/v1/items/$itemId"
Assert-Equal "TC-P1-03-013 详情返回已收藏" $detailFav.Json.data.favorited $true

$favDel = Invoke-Api -Method DELETE -Path "/api/v1/favorites/$itemId"
Assert-Equal "TC-P1-03-017 取消收藏 200" $favDel.Status 200

# ---------------- 上传 ----------------

Write-Host "== 6. 上传 ==" -ForegroundColor Cyan
if ($ImagePath -ne "" -and (Test-Path $ImagePath)) {
    $uploadRaw = & curl.exe -s -o - -w "`n%{http_code}" -b $Cookie `
        -H "X-CSRF-TOKEN: $CsrfToken" -F "file=@$ImagePath" -F "usage=item" `
        "$BaseUrl/api/v1/uploads"
    $uploadStatus = ($uploadRaw -split "`n")[-1].Trim()
    Assert-Equal "TC-P1-02-022 合法图片上传 200" $uploadStatus 200
} else {
    Write-Host "未提供 -ImagePath，跳过上传用例" -ForegroundColor Yellow
}

# ---------------- 收尾 ----------------

Write-Host "== 7. 收尾 ==" -ForegroundColor Cyan
$cleanup = Invoke-Api -Method PUT -Path "/api/v1/items/$itemId/status" -Body @{ action = "off_shelf" }
Assert-Equal "收尾：测试商品下架" $cleanup.Status 200

Write-Host ""
Write-Host "================ 结果 ================" -ForegroundColor Cyan
$script:rows | Format-Table -AutoSize
Write-Host "PASS: $($script:pass)  FAIL: $($script:fail)" -ForegroundColor $(if ($script:fail -eq 0) { "Green" } else { "Red" })
Write-Host "测试商品 ID: $itemId（已下架，未物理删除）"
if ($script:fail -gt 0) { exit 1 }
