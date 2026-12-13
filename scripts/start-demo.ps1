$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path $PSScriptRoot -Parent
Set-Location -LiteralPath $taskRoot
$taskJar = Join-Path $taskRoot 'backend/target/campusmarket-backend-0.1.0-SNAPSHOT.jar'
if (!(Test-Path -LiteralPath $taskJar)) {
    & "$PSScriptRoot/maven.ps1" -MavenArgs @('-f','backend/pom.xml','package')
    if ($LASTEXITCODE -ne 0) {exit $LASTEXITCODE}
}
& java -jar $taskJar --spring.profiles.active=demo
exit $LASTEXITCODE
