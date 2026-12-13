param([Parameter(ValueFromRemainingArguments=$true)][string[]]$MavenArgs)
$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path $PSScriptRoot -Parent
$taskMvn = Get-Command mvn.cmd -ErrorAction SilentlyContinue
if ($taskMvn) { $taskExecutable = $taskMvn.Source } else {
    $taskCached = Get-ChildItem -LiteralPath "$env:USERPROFILE/.m2/wrapper/dists" -Filter mvn.cmd -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($taskCached) { $taskExecutable = $taskCached.FullName } else {
        $taskTools = Join-Path $taskRoot '.tools'
        New-Item -ItemType Directory -Force -Path $taskTools | Out-Null
        $taskArchive = Join-Path $taskTools 'apache-maven-3.9.9-bin.zip'
        if (!(Test-Path -LiteralPath $taskArchive)) { Invoke-WebRequest 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip' -OutFile $taskArchive }
        Expand-Archive -LiteralPath $taskArchive -DestinationPath $taskTools -Force
        $taskExecutable = Join-Path $taskTools 'apache-maven-3.9.9/bin/mvn.cmd'
    }
}
$taskMavenHome = Split-Path (Split-Path $taskExecutable -Parent) -Parent
$taskLauncher = (Get-ChildItem -LiteralPath (Join-Path $taskMavenHome 'boot') -Filter 'plexus-classworlds-*.jar' | Select-Object -First 1).FullName
# Invoke Java directly so cmd.exe code pages cannot corrupt Chinese workspace paths.
& java "-Dmaven.home=$taskMavenHome" "-Dclassworlds.conf=$taskMavenHome/bin/m2.conf" "-Dmaven.multiModuleProjectDirectory=$taskRoot" -classpath $taskLauncher org.codehaus.plexus.classworlds.launcher.Launcher @MavenArgs
exit $LASTEXITCODE
