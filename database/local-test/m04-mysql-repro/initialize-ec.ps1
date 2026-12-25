param(
  [Parameter(Mandatory=$true)][string]$MySqlBin,
  [Parameter(Mandatory=$true)][ValidatePattern('^sprint2_ec_repro_test_[a-z0-9]{1,20}$')][string]$Database,
  [Parameter(Mandatory=$true)][ValidatePattern('^campus_ec_repro_[a-z0-9]{1,15}$')][string]$TestUser,
  [securestring]$AdminPassword, [securestring]$TestPassword
)
$ErrorActionPreference='Stop'
$mysql=Join-Path $MySqlBin 'mysql.exe'
$root=(Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
if(!$AdminPassword){$AdminPassword=Read-Host 'Local MySQL root password' -AsSecureString}
if(!$TestPassword){$TestPassword=Read-Host 'New EC test password (20+ letters/digits)' -AsSecureString}
$pw=([pscredential]::new('test',$TestPassword)).GetNetworkCredential().Password
if($pw -notmatch '^[A-Za-z0-9]{20,}$'){throw 'Use at least 20 letters/digits'}
$oldMysqlPwd=$env:MYSQL_PWD
function Invoke-LocalSql([string]$Sql) {
  $result=$Sql | & $mysql --no-defaults -u root -h 127.0.0.1 --default-character-set=utf8mb4 --batch --skip-column-names
  if($LASTEXITCODE -ne 0){throw 'MySQL operation failed; inspect the new test schema before retrying'}
  $result
}
try {
  $env:MYSQL_PWD=([pscredential]::new('root',$AdminPassword)).GetNetworkCredential().Password
  if(Invoke-LocalSql "SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='$Database'"){throw 'Database already exists'}
  if(Invoke-LocalSql "SELECT User FROM mysql.user WHERE User='$TestUser'"){throw 'Account already exists'}
  Invoke-LocalSql "CREATE DATABASE ``$Database`` CHARACTER SET utf8mb4; CREATE USER '$TestUser'@'localhost' IDENTIFIED BY '$pw'; GRANT SELECT,INSERT,UPDATE,DELETE ON ``$Database``.* TO '$TestUser'@'localhost';"
  # Base schema already contains M05 message columns. Apply only the missing EC dependencies.
  foreach($relative in @(
    'database/local-setup/00_schema_all.sql',
    'database/local-test/m04-mysql-repro/block-fixture.sql',
    'database/migrations/V011__m10_ai_audit_record.sql',
    'database/migrations/V013__m10_conversation_risk_delivery.sql',
    'database/migrations/drafts/M11__user_notification_number_pending.sql',
    'database/migrations/drafts/V012__m03_keyword_subscription.sql'
  )) {
    $path=(Resolve-Path (Join-Path $root $relative)).Path.Replace('\','/')
    & $mysql --no-defaults -u root -h 127.0.0.1 --default-character-set=utf8mb4 $Database -e "source $path"
    if($LASTEXITCODE -ne 0){throw "Import failed: $relative"}
  }
  Invoke-LocalSql "INSERT INTO ``$Database``.category(id,name,level,sort_order,enabled) VALUES(1,'测试分类',1,0,1);"
  Write-Output "EC schema $Database initialized for $TestUser@localhost"
} finally {
  $env:MYSQL_PWD=$oldMysqlPwd
  $pw=$null
}
