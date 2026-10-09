@echo off
setlocal EnableDelayedExpansion

REM ==============================================================================
REM AlgoVisual - Run Database Integration Tests (Windows CMD)
REM PROTOCOL_V1 ?6.2, BE-05 Deliverable 5.
REM ==============================================================================

cd /d "%~dp0\.."

echo [INFO] Running REAL PostgreSQL Integration Tests (PostgresIntegrationTest, OwnerPersistenceIntegrationTest, OwnerDigestLimitsTest)...
call .\mvnw.cmd test "-Dtest=PostgresIntegrationTest,OwnerPersistenceIntegrationTest,OwnerDigestLimitsTest" "-Dsurefire.failIfNoSpecifiedTests=false" -pl server -am
exit /b %ERRORLEVEL%
