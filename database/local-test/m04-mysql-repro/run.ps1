param([Parameter(Mandatory=$true)][string]$Worktree,
      [string]$Maven='mvn', [securestring]$TestPassword)
$ErrorActionPreference='Stop'
$root=(Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
if(Test-Path $Worktree){throw 'Worktree path must not exist'}
git -C $root worktree add --detach $Worktree origin/ljy
if($LASTEXITCODE){throw 'Worktree creation failed'}
$files=@(
 'backend/src/test/java/com/campusmarket/m04order/service/CBarrierMySqlTest.java',
 'backend/src/test/java/com/campusmarket/m04order/service/AccountBanOrderMySqlTest.java',
 'backend/src/test/java/com/campusmarket/m04order/integration/CompletedOrderMySqlTest.java'
)
foreach($file in $files){Copy-Item (Join-Path $root $file) (Join-Path $Worktree $file) -Force}
$ac=Join-Path $Worktree 'backend/src/test/java/com/campusmarket/m04order/service/ACOrderBlockMySqlTest.java'
if(!(Test-Path $ac)){throw 'Integrated AC test missing'}
# Restrict the integrated test to the newly initialized disposable schema.
$text=(Get-Content -Raw -Encoding UTF8 $ac).Replace('campus_market_cross_test','campus_market_c_barrier_repro2_test')
[IO.File]::WriteAllText($ac,$text,[Text.UTF8Encoding]::new($false))
if(!$TestPassword){$TestPassword=Read-Host 'Dedicated test password' -AsSecureString}
$secret=$TestPassword
$pw=([pscredential]::new('test',$secret)).GetNetworkCredential().Password
try {
 $env:C_BARRIER_MYSQL_TEST='true'; $env:C_BARRIER_MYSQL_USER='campus_m04_repro2'; $env:C_BARRIER_MYSQL_PASSWORD=$pw
 $env:C_BARRIER_MYSQL_URL='jdbc:mysql://127.0.0.1:3306/campus_market_c_barrier_repro2_test?serverTimezone=Asia/Shanghai'
 $env:AC_MYSQL_TEST='true'; $env:AC_MYSQL_USER='campus_m04_repro2'; $env:AC_MYSQL_PASSWORD=$pw; $env:AC_MYSQL_URL=$env:C_BARRIER_MYSQL_URL
 $env:CD_MYSQL_TEST='true'; $env:CD_MYSQL_USER='campus_m04_repro2'; $env:CD_MYSQL_PASSWORD=$pw
 $env:CD_MYSQL_URL='jdbc:mysql://127.0.0.1:3306/campus_market_cd_repro2_test?serverTimezone=Asia/Shanghai'
 & $Maven -f (Join-Path $Worktree 'backend/pom.xml') '-Dtest=CBarrierMySqlTest,ACOrderBlockMySqlTest,AccountBanOrderMySqlTest,CompletedOrderMySqlTest' test
 if($LASTEXITCODE){throw 'MySQL tests failed; inspect Surefire reports'}
} finally {
 foreach($name in @('C_BARRIER_MYSQL_TEST','C_BARRIER_MYSQL_USER','C_BARRIER_MYSQL_PASSWORD','C_BARRIER_MYSQL_URL','AC_MYSQL_TEST','AC_MYSQL_USER','AC_MYSQL_PASSWORD','AC_MYSQL_URL','CD_MYSQL_TEST','CD_MYSQL_USER','CD_MYSQL_PASSWORD','CD_MYSQL_URL')) {
   Remove-Item "Env:$name" -ErrorAction SilentlyContinue
 }
 $pw=$null
}
