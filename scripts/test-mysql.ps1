param(
    [Parameter(Mandatory=$true)][string]$JdbcUrl,
    [Parameter(Mandatory=$true)][string]$DbUser,
    [string]$MavenRepo = ''
)
$ErrorActionPreference='Stop'
# These tests delete their fixture rows. Require a clearly named disposable test database.
if ($JdbcUrl -notmatch '/d_module_test(?:\?|$)') {throw 'Tests require an isolated database named d_module_test.'}
$taskRoot=Split-Path $PSScriptRoot -Parent
Set-Location -LiteralPath $taskRoot
$taskArgs=@('-f','backend/pom.xml',"-Dspring.datasource.url=$JdbcUrl","-Dspring.datasource.username=$DbUser",'-Dspring.sql.init.mode=never','test')
if ($MavenRepo) {$taskArgs += "-Dmaven.repo.local=$MavenRepo"}
# Set SPRING_DATASOURCE_PASSWORD in the environment; never put credentials in the URL.
& "$PSScriptRoot/maven.ps1" -MavenArgs $taskArgs
exit $LASTEXITCODE
