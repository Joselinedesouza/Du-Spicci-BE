param([Parameter(ValueFromRemainingArguments=$true)][string[]]$MavenArgs)
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = Join-Path $PSScriptRoot '.tools/java'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$env:MAVEN_USER_HOME = Join-Path $PSScriptRoot '.m2'
Push-Location $PSScriptRoot
try {
    & .\mvnw.cmd "-Dmaven.repo.local=$PSScriptRoot\.m2\repository" @MavenArgs
    exit $LASTEXITCODE
} finally { Pop-Location }

