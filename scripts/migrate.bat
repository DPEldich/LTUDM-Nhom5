@echo off
setlocal EnableDelayedExpansion

REM ==============================================================================
REM AlgoVisual - Database Migration CLI Runner (Windows CMD)
REM PROTOCOL_V1 ?6.2, BE-05 Deliverable 6.
REM ==============================================================================

cd /d "%~dp0\.."

set "JAVA_CMD=java"
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" (
        set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
    )
)

echo [INFO] Ensuring AlgoVisual server dependencies and classes are compiled...
call .\mvnw.cmd -q compile -pl server -am
if errorlevel 1 (
    echo [ERROR] Maven compilation failed.
    exit /b 1
)

set "CP=server\target\classes;protocol\target\classes;server\target\dependency\*"

"%JAVA_CMD%" -Dfile.encoding=UTF-8 -cp "%CP%" com.algorithmstudio.server.persistence.migration.MigrationCli %*
exit /b %ERRORLEVEL%
