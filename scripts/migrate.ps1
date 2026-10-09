# ==============================================================================
# AlgoVisual - Database Migration CLI Runner (PowerShell)
# PROTOCOL_V1 §6.2, BE-05 Deliverable 6.
# ==============================================================================

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location (Join-Path $ScriptDir "..")

Write-Host "[INFO] Compiling server dependencies and classes..."
& .\mvnw.cmd -q compile -pl server -am
if ($LASTEXITCODE -ne 0) {
    Write-Error "Maven compilation failed with code $LASTEXITCODE"
    exit $LASTEXITCODE
}

$CP = "server\target\classes;protocol\target\classes;server\target\dependency\*"
$JavaCmd = "java"
if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
    $JavaCmd = "$env:JAVA_HOME\bin\java.exe"
}

& $JavaCmd "-Dfile.encoding=UTF-8" -cp $CP com.algorithmstudio.server.persistence.migration.MigrationCli $args
exit $LASTEXITCODE
