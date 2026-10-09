@echo off
setlocal enabledelayedexpansion

REM ==============================================================================
REM AlgoVisual - Standalone PING Client CLI Script (Windows)
REM Runs PingClientCli over encrypted channel without JavaFX dependencies.
REM ==============================================================================

cd /d "%~dp0\.."

set "JAVA_CMD=java"
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" (
        set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
    )
)

if not exist "protocol\target\classes" (
    echo [INFO] Compiling protocol module...
    call .\mvnw.cmd -q compile
    if errorlevel 1 (
        echo [ERROR] Maven compilation failed.
        exit /b 1
    )
)

set "CP=protocol\target\classes;server\target\dependency\*"

"%JAVA_CMD%" -Dfile.encoding=UTF-8 -cp "%CP%" com.algorithmstudio.protocol.transport.PingClientCli %*
exit /b %ERRORLEVEL%
