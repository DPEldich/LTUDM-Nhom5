@echo off
setlocal enabledelayedexpansion

REM ==============================================================================
REM AlgoVisual - Headless Standalone TCP Server Execution Script (Windows)
REM Runs production ServerApp with correct dependency classpath.
REM ==============================================================================

cd /d "%~dp0\.."

set "JAVA_CMD=java"
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" (
        set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
    )
)

echo [INFO] Ensuring AlgoVisual project classes and dependencies are up to date...
call .\mvnw.cmd -q compile
if errorlevel 1 (
    echo [ERROR] Maven compilation failed.
    exit /b 1
)

set "CP=server\target\classes;protocol\target\classes;algorithm-core\target\classes;server\target\dependency\*"

echo [INFO] Starting AlgoVisual Headless Server...
"%JAVA_CMD%" -Dfile.encoding=UTF-8 -Djava.awt.headless=true -cp "%CP%" com.algorithmstudio.server.ServerApp %*
exit /b %ERRORLEVEL%
