# ==============================================================================
# AlgoVisual - Run Database Integration Tests (PowerShell)
# PROTOCOL_V1 §6.2, BE-05 Deliverable 5.
# ==============================================================================

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location (Join-Path $ScriptDir "..")

Write-Host "[INFO] Running REAL PostgreSQL Integration Tests (PostgresIntegrationTest, OwnerPersistenceIntegrationTest, OwnerDigestLimitsTest)..."
& .\mvnw.cmd test "-Dtest=PostgresIntegrationTest,OwnerPersistenceIntegrationTest,OwnerDigestLimitsTest" "-Dsurefire.failIfNoSpecifiedTests=false" -pl server -am
exit $LASTEXITCODE
