param(
  [Parameter(Mandatory=$true)][string]$MySqlBin,
  [switch]$RevokeLockAccess, [securestring]$AdminPassword, [securestring]$TestPassword
)
$ErrorActionPreference='Stop'
$mysql=Join-Path $MySqlBin 'mysql.exe'
$root=(Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
if(!$AdminPassword){$AdminPassword=Read-Host 'MySQL root password' -AsSecureString}
$admin=$AdminPassword
$env:MYSQL_PWD=([pscredential]::new('root',$admin)).GetNetworkCredential().Password
function Invoke-AdminSql([string]$sql) {
  $result=$sql | & $mysql --no-defaults -u root -h 127.0.0.1 --batch --skip-column-names
  if($LASTEXITCODE -ne 0){throw 'MySQL operation failed'}
  $result
}
try {
  if($RevokeLockAccess) {
    Invoke-AdminSql "REVOKE SELECT ON performance_schema.data_lock_waits FROM 'campus_m04_repro2'@'localhost'; REVOKE SELECT ON performance_schema.data_locks FROM 'campus_m04_repro2'@'localhost';"
    return
  }
  if(Invoke-AdminSql "SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME IN ('campus_market_c_barrier_repro2_test','campus_market_cd_repro2_test')") { throw 'Target schema exists; inspect it first' }
  if(Invoke-AdminSql "SELECT User FROM mysql.user WHERE User='campus_m04_repro2'") { throw 'Target user exists; inspect it first' }
  if(!$TestPassword){$TestPassword=Read-Host 'New dedicated test account password (16+ letters/digits)' -AsSecureString}
  $secret=$TestPassword
  $pw=([pscredential]::new('test',$secret)).GetNetworkCredential().Password
  if($pw -notmatch '^[A-Za-z0-9]{16,}$'){throw 'Use at least 16 letters/digits'}
  Invoke-AdminSql "CREATE DATABASE campus_market_c_barrier_repro2_test CHARACTER SET utf8mb4; CREATE DATABASE campus_market_cd_repro2_test CHARACTER SET utf8mb4; CREATE USER 'campus_m04_repro2'@'localhost' IDENTIFIED BY '$pw'; GRANT SELECT,INSERT,UPDATE,DELETE ON campus_market_c_barrier_repro2_test.* TO 'campus_m04_repro2'@'localhost'; GRANT SELECT,INSERT,UPDATE,DELETE ON campus_market_cd_repro2_test.* TO 'campus_m04_repro2'@'localhost'; GRANT SELECT ON performance_schema.data_lock_waits TO 'campus_m04_repro2'@'localhost'; GRANT SELECT ON performance_schema.data_locks TO 'campus_m04_repro2'@'localhost';"
  foreach($pair in @(
    @('campus_market_c_barrier_repro2_test','database/local-setup/00_schema_all.sql'),
    @('campus_market_c_barrier_repro2_test','database/local-test/m04-mysql-repro/block-fixture.sql'),
    @('campus_market_cd_repro2_test','database/local-test/m04-mysql-repro/cd-fixture.sql')
  )) {
    $path=(Resolve-Path (Join-Path $root $pair[1])).Path.Replace('\','/')
    & $mysql --no-defaults -u root -h 127.0.0.1 $pair[0] -e "source $path"
    if($LASTEXITCODE -ne 0){throw 'Import failed; inspect partial test schema before retrying'}
  }
  Invoke-AdminSql "INSERT INTO campus_market_c_barrier_repro2_test.category(id,name,level,sort_order,enabled) VALUES(1,'测试分类',1,0,1);"
} finally { Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue; $pw=$null }
