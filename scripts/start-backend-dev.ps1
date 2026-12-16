# 本地启动后端（dev 配置）
# 用法：在仓库根目录执行  .\scripts\start-backend-dev.ps1
# 说明：M01 邮件验证码走 mock 文件收件箱（./target/m01-mailbox），不真实发信。
#      涉及数据库的接口需要本机 MySQL（DB_URL / DB_USERNAME / DB_PASSWORD）。

$ErrorActionPreference = 'Stop'

# 1. JDK 17
$jdk = Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -ErrorAction SilentlyContinue |
  Where-Object { $_.Name -like 'jdk-17*' } | Select-Object -First 1
if (-not $jdk) { throw '未找到 JDK 17，请先安装 Temurin 17。' }
$env:JAVA_HOME = $jdk.FullName

# 2. Maven
if (-not $env:MAVEN_HOME) {
  if (Test-Path 'D:\Maven\bin\mvn.cmd') { $env:MAVEN_HOME = 'D:\Maven' }
}
if (-not $env:MAVEN_HOME) { throw '未找到 Maven，请确认 D:\Maven 存在或设置 MAVEN_HOME。' }
$env:Path = "$env:JAVA_HOME\bin;$env:MAVEN_HOME\bin;$env:Path"

# 3. 必填运行参数
#    验证码签名密钥，至少 32 字节；本地开发值，不要用于任何共享环境
$env:M01_VERIFICATION_SECRET = 'local-dev-secret-0123456789abcdefghijklmnop'
$env:M01_MOCK_MAIL_ENABLED = 'true'
$env:SPRING_PROFILES_ACTIVE = 'dev'

# 订单模块（M04）默认不加载，未开启时 /api/v1/orders 返回 503 ORDER_UNAVAILABLE
if (-not $env:M04_ORDER_ENABLED) { $env:M04_ORDER_ENABLED = 'true' }

# 4. 数据库（按需修改，或提前在外部设好环境变量）
if (-not $env:DB_URL) { $env:DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_market?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai' }
if (-not $env:DB_USERNAME) { $env:DB_USERNAME = 'campus_market' }

Write-Host "JDK     : $env:JAVA_HOME"
Write-Host "Maven   : $env:MAVEN_HOME"
Write-Host "数据库  : $env:DB_URL"
Write-Host '启动后端 http://127.0.0.1:8080/api/v1/health ...'

Push-Location (Join-Path $PSScriptRoot '..\backend')
try {
  & mvn spring-boot:run
} finally {
  Pop-Location
}
