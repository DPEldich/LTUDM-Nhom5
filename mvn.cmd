@echo off
setlocal

:: 1. If Maven Wrapper is present in project directory, use it
if exist "%~dp0mvnw.cmd" goto use_mvnw

:: 2. Check MAVEN_HOME or M2_HOME
if defined MAVEN_HOME if exist "%MAVEN_HOME%\bin\mvn.cmd" goto use_maven_home
if defined M2_HOME if exist "%M2_HOME%\bin\mvn.cmd" goto use_m2_home

:: 3. Check for external mvn on PATH (avoiding self-recursion)
for /f "delims=" %%I in ('where mvn.cmd 2^>nul') do (
    if /i not "%%~fI"=="%~f0" (
        set "FOUND_MVN=%%~fI"
        goto use_found_mvn
    )
)
for /f "delims=" %%I in ('where mvn 2^>nul') do (
    if /i not "%%~fI"=="%~f0" (
        set "FOUND_MVN=%%~fI"
        goto use_found_mvn
    )
)

:: 4. Fallback to NetBeans bundled Maven if installed
if exist "C:\Program Files\Apache NetBeans\java\maven\bin\mvn.cmd" goto use_netbeans

echo Error: Maven not found on PATH or known locations. Please install Maven or use mvnw.cmd. >&2
exit /b 1

:use_mvnw
call "%~dp0mvnw.cmd" %*
exit /b %ERRORLEVEL%

:use_maven_home
call "%MAVEN_HOME%\bin\mvn.cmd" %*
exit /b %ERRORLEVEL%

:use_m2_home
call "%M2_HOME%\bin\mvn.cmd" %*
exit /b %ERRORLEVEL%

:use_found_mvn
call "%FOUND_MVN%" %*
exit /b %ERRORLEVEL%

:use_netbeans
call "C:\Program Files\Apache NetBeans\java\maven\bin\mvn.cmd" %*
exit /b %ERRORLEVEL%
