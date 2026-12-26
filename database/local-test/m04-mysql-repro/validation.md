# M04 MySQL 复现记录

基线 origin/ljy 4006eb8，正式 ymz 1bb5cad。独立工作树运行，复制本轮三个测试修复，AC 测试仅调整专用库名。

使用新建的两个测试库，按 local-setup/00_schema_all.sql、block-fixture.sql、cd-fixture.sql 初始化，并插入测试分类。实际执行 24 条，通过 24，失败 0，错误 0，跳过 0。

| 测试类 | 通过 |
|---|---:|
| CBarrierMySqlTest | 19 |
| ACOrderBlockMySqlTest | 3 |
| AccountBanOrderMySqlTest | 1 |
| CompletedOrderMySqlTest | 1 |

CBarrier 使用不涉及商品发布订阅的测试桩和无拉黑场景端口，订单锁、事务、通知故障及锁等待观测均保留。AC 测试使用真实拉黑服务。旧测试夹具缺少订阅与拉黑端口，旧 CD 库使用独立标记结构；原 24 项依赖未入库的本机建表和权限设置。此次只对新库授权，锁观测 SELECT 已撤销。

本次按初始化脚本所列 SQL 顺序手动初始化并运行相同 Maven 命令。初始化及运行脚本提供交互式复现入口。未调用真实 AI。

## ECOrderMySqlRegressionTest 独立复现

MySQL 8.0（InnoDB、CHECK 约束）、Java 17+、Maven 3.9 和 PowerShell 7。以下命令从仓库根目录执行。MySQL 管理账户须能在本机创建数据库、账户并授权。每次运行使用新库，测试会写入数据，不能在原库重复运行。

```powershell
$bin = 'C:\Program Files\MySQL\MySQL Server 8.0\bin'
$mysql = Join-Path $bin 'mysql.exe'
$maven = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
if (!$maven) { $maven = (Get-ChildItem "$HOME/.m2/wrapper/dists/apache-maven-3.9.16-bin" -Recurse -Filter mvn.cmd -ErrorAction SilentlyContinue | Select-Object -First 1).FullName }
if (!$maven) { throw '请安装 Maven 3.9 并将 mvn.cmd 加入 PATH' }
$suffix = [guid]::NewGuid().ToString('N').Substring(0,12)
$db = "sprint2_ec_repro_test_$suffix"
$testUser = "campus_ec_repro_$suffix"
$admin = Read-Host '本机 MySQL root 密码' -AsSecureString
$testPassword = ConvertTo-SecureString ([Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(24))) -AsPlainText -Force

& ./database/local-test/m04-mysql-repro/initialize-ec.ps1 -MySqlBin $bin -Database $db -TestUser $testUser -AdminPassword $admin -TestPassword $testPassword
& ./database/local-test/m04-mysql-repro/run-ec.ps1 -Database $db -TestUser $testUser -Maven $maven -TestPassword $testPassword
```

初始化脚本先检查名称不存在，再创建专用库和 `localhost` 账户，仅授予该库的增删改查权限。依次导入基础结构、M13 拉黑表、V011 审核表、V013 风险投递字段与索引、M11 通知表及 M03 订阅表，最后写入测试分类。草案 SQL 仅用于新建测试库，不进入正式迁移链。初始化中断时检查新建库及账户，清理后用新名称重试。

测试使用 Spring 管理的 M10 异步执行器、结果写入和定时投递，以及 M05 事务监听器。测试固定 `m10.model.provider=local`、`m10.local-model.mode=success`，超时场景单独使用本地 timeout 模型。无需 DeepSeek 密钥或额外服务。M10 写入结果需要 V013 的 `risk_delivery_due_at`，缺失时异步更新报 SQL 错误，记录停在 pending，随后无通知。超时断言会输出审核状态及通知数，详细异常见 Maven 日志。

测试结束后，核对 `$db` 和 `$testUser` 为本次创建的专用资源，再执行以下清理。此操作删除该测试库及账户。

```powershell
if ($db -notmatch '^sprint2_ec_repro_test_[a-z0-9]{1,20}$' -or $testUser -notmatch '^campus_ec_repro_[a-z0-9]{1,15}$') { throw '名称不符合专用测试资源规范' }
$oldMysqlPwd = $env:MYSQL_PWD
try {
  $env:MYSQL_PWD = ([pscredential]::new('root',$admin)).GetNetworkCredential().Password
  $sql = "REVOKE SELECT,INSERT,UPDATE,DELETE ON ``$db``.* FROM '$testUser'@'localhost'; DROP USER '$testUser'@'localhost'; DROP DATABASE ``$db``;"
  & $mysql --no-defaults -u root -h 127.0.0.1 -e $sql
  if ($LASTEXITCODE -ne 0) { throw '清理失败，请核对专用资源状态' }
} finally {
  $env:MYSQL_PWD = $oldMysqlPwd
  $admin = $null
  $testPassword = $null
}
```

本次诊断使用缺少 V013 的新库复现 pending 和 `Unknown column 'risk_delivery_due_at'`。完整脚本在另一个全新库通过，JUnit 1 项通过，失败 0、错误 0、跳过 0，覆盖三个业务检查点。未重跑其余 24 项；未修改共用初始化脚本。两组新建库和专用账户均已撤销权限并清理。
