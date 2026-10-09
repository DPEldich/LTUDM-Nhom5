@echo off
setlocal enabledelayedexpansion

REM ==============================================================================
REM AlgoVisual - Server RSA-3072 Key Generation Bootstrap Script (Windows)
REM Safely and idempotently bootstraps PKCS12 server keystore and prints public pin.
REM ==============================================================================

cd /d "%~dp0\.."

echo [INFO] Compiling AlgoVisual reactor...
call .\mvnw.cmd -q compile
if errorlevel 1 (
    echo [ERROR] Maven compilation failed.
    exit /b 1
)

set "JAVA_CMD=java"
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" (
        set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
    )
)

echo [INFO] Running AlgoVisual Server Key Bootstrap Tool...
"%JAVA_CMD%" -cp "server\target\classes;protocol\target\classes" com.algorithmstudio.server.security.ServerKeyBootstrap %*
if errorlevel 1 (
    echo [ERROR] Key bootstrap failed.
    exit /b 1
)

echo [INFO] Key bootstrap finished successfully.
