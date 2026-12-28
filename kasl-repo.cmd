@echo off
rem kasl-repo.cmd: launcher of the KASL developer commands on Windows. Linux/macOS use ./kasl-repo.
rem   kasl-repo ^<command^> [args...]      e.g. kasl-repo check deploy   (PowerShell: .\kasl-repo.cmd check deploy)
rem   kasl-repo help [command]
rem Installs the tool with installDist (Gradle returns at once when it is up to date) and runs the installed start script.
rem Nested calls (a command that runs kasl-repo again) skip the install: KASL_DEV_LAUNCHED. Same as ./kasl-repo.
rem This file is ASCII only on purpose: cmd.exe reads batch files in the console code page (README "Windows").
setlocal
for %%I in ("%~dp0.") do set "KASL_DEV_ROOT=%%~fI"
rem Node compile cache and Playwright transform cache go under build\, not the OS temp folder. Keep values already set.
if not defined NODE_COMPILE_CACHE set "NODE_COMPILE_CACHE=%KASL_DEV_ROOT%\build\node-compile-cache"
if not defined PLAYWRIGHT_TRANSFORM_CACHE_DIR set "PLAYWRIGHT_TRANSFORM_CACHE_DIR=%KASL_DEV_ROOT%\build\playwright-transform-cache"
rem check commands: a new Gradle daemon started here stops after one idle minute (the stages run Gradle without a daemon).
set "KASLDEV_IDLE="
if /i "%~1"=="check" set "KASLDEV_IDLE=-Dorg.gradle.daemon.idletimeout=60000"
rem After a dependency version change the old lock and verification files also block this install. Only the command that
rem rewrites them may retry with new lock files and lenient verification. Its later steps verify strictly. Same as ./kasl-repo.
set "KASLDEV_LOCKS="
if /i "%~1 %~2"=="update dependency-locks" if /i not "%~3"=="frontend" set "KASLDEV_LOCKS=1"
if /i not "%KASL_DEV_LAUNCHED%"=="%KASL_DEV_ROOT%" (
    if defined KASLDEV_LOCKS (
        call "%KASL_DEV_ROOT%\gradlew.bat" --quiet --project-dir "%KASL_DEV_ROOT%" :kasl-repo-tools:installDist >nul 2>&1
        if errorlevel 1 (
            echo The lock or verification files block the tool install. Installing with new lock files and lenient verification. 1>&2
            call "%KASL_DEV_ROOT%\gradlew.bat" --quiet --project-dir "%KASL_DEV_ROOT%" --dependency-verification lenient --write-locks :kasl-repo-tools:installDist
            if errorlevel 1 exit /b 1
        )
    ) else (
        call "%KASL_DEV_ROOT%\gradlew.bat" --quiet %KASLDEV_IDLE% --project-dir "%KASL_DEV_ROOT%" :kasl-repo-tools:installDist
        if errorlevel 1 exit /b 1
    )
)
set "KASL_DEV_LAUNCHED=%KASL_DEV_ROOT%"
rem Keep the last command on one line: cmd.exe reads that line before it runs, so a replaced file cannot break it.
rem The exit code must be explicit: a bare "exit /b" keeps ERRORLEVEL, but cmd /c (PowerShell, Git Bash)
rem then exits 0. "call" expands %%ERRORLEVEL%% again when it runs, after kasl-dev.bat has returned.
call "%KASL_DEV_ROOT%\tools\kasl-repo-tools\build\install\kasl-dev\bin\kasl-dev.bat" %* & call exit /b %%ERRORLEVEL%%
