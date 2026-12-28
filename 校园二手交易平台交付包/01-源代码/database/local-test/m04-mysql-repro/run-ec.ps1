param(
  [Parameter(Mandatory=$true)][ValidatePattern('^sprint2_ec_repro_test_[a-z0-9]{1,20}$')][string]$Database,
  [Parameter(Mandatory=$true)][ValidatePattern('^campus_ec_repro_[a-z0-9]{1,15}$')][string]$TestUser,
  [string]$Maven='mvn', [securestring]$TestPassword
)
$ErrorActionPreference='Stop'
$root=(Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
if(!$TestPassword){$TestPassword=Read-Host 'EC test account password' -AsSecureString}
$pw=([pscredential]::new('test',$TestPassword)).GetNetworkCredential().Password
if(!$pw){throw 'A dedicated test password is required'}
$names=@('EC_MYSQL_TEST_URL','EC_MYSQL_TEST_USER','EC_MYSQL_TEST_PASSWORD')
foreach($name in $names){if(Test-Path "Env:$name"){throw "Unset existing $name before running"}}
try {
  $env:EC_MYSQL_TEST_URL="jdbc:mysql://127.0.0.1:3306/${Database}?serverTimezone=Asia/Shanghai"
  $env:EC_MYSQL_TEST_USER=$TestUser
  $env:EC_MYSQL_TEST_PASSWORD=$pw
  $started=Get-Date
  & $Maven -f (Join-Path $root 'backend/pom.xml') '-Dtest=ECOrderMySqlRegressionTest' test
  if($LASTEXITCODE -ne 0){throw 'EC test failed; inspect Surefire output'}
  $report=Join-Path $root 'backend/target/surefire-reports/TEST-com.campusmarket.m10audit.ECOrderMySqlRegressionTest.xml'
  if(!(Test-Path $report) -or (Get-Item $report).LastWriteTime -lt $started.AddSeconds(-2)){throw 'No fresh EC report'}
  [xml]$xml=Get-Content -Raw $report
  if([int]$xml.testsuite.tests -ne 1 -or [int]$xml.testsuite.failures -ne 0 -or [int]$xml.testsuite.errors -ne 0 -or [int]$xml.testsuite.skipped -ne 0){throw 'EC report must contain one executed passing test'}
  Write-Output 'EC MySQL: 1 executed, 1 passed, 0 failed/errors/skipped; 3 business checkpoints.'
} finally {
  foreach($name in $names){Remove-Item "Env:$name" -ErrorAction SilentlyContinue}
  $pw=$null
}
