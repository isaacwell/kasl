@echo off
rem kasl.cmd: launcher of this site's developer commands (KASL kasl-devtools) on Windows.
rem Linux/macOS use ./kasl.
rem   kasl ^<command^> [args...]      e.g. kasl start --no-app   (PowerShell: .\kasl.cmd start --no-app)
rem   kasl help [command]
rem Installs the tool (same version as kaslVersion) into build\kasl-dev with Gradle (:backend:installKaslDev;
rem returns at once when it is up to date) and runs the installed start script. Gradle only installs:
rem containers and the app started by the tool run outside Gradle. Needs JDK 25 (JAVA_HOME or java on PATH).
rem KASL manages this file (./kasl upgrade overwrites it for the KASL version). Do not edit it.
rem This file is ASCII only on purpose: cmd.exe reads batch files in the console code page.
setlocal
for %%I in ("%~dp0.") do set "KASL_DEV_ROOT=%%~fI"
rem Node compile cache and Playwright transform cache go under build\, not the OS temp folder. Keep values already set.
if not defined NODE_COMPILE_CACHE set "NODE_COMPILE_CACHE=%KASL_DEV_ROOT%\build\node-compile-cache"
if not defined PLAYWRIGHT_TRANSFORM_CACHE_DIR set "PLAYWRIGHT_TRANSFORM_CACHE_DIR=%KASL_DEV_ROOT%\build\playwright-transform-cache"
if /i not "%KASL_DEV_LAUNCHED%"=="%KASL_DEV_ROOT%" (
    call "%KASL_DEV_ROOT%\gradlew.bat" --quiet --project-dir "%KASL_DEV_ROOT%" :backend:installKaslDev
    if errorlevel 1 exit /b 1
)
set "KASL_DEV_LAUNCHED=%KASL_DEV_ROOT%"
rem Keep the last command on one line: cmd.exe reads that line before it runs, so a file replaced by
rem ./kasl upgrade cannot break it. The exit code must be explicit: a bare "exit /b" keeps ERRORLEVEL,
rem but cmd /c (PowerShell, Git Bash) then exits 0. "call" expands %%ERRORLEVEL%% again when it runs,
rem after kasl-dev.bat has returned.
call "%KASL_DEV_ROOT%\build\kasl-dev\bin\kasl-dev.bat" %* & call exit /b %%ERRORLEVEL%%
