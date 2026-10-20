@echo off
rem ============================================================
rem  ER diagram tool - setup (Windows)
rem    setup.bat            Download erd-server.jar and index.html
rem                         (also double-click)
rem    setup.bat --no-pause Do not wait for a key at the end
rem    setup.bat --quiet    No pause, no output when already up to date
rem                         (used by erd.bat before starting the server)
rem
rem  The version and SHA-256 of each file are pinned in erd.version.
rem  A file is downloaded from the GitHub release only when it is missing
rem  or its hash does not match, and is put in place only after the hash
rem  of the download matches.
rem
rem  NOTE: keep this file ASCII-only. cmd.exe reads the batch file with the
rem  console codepage, so multibyte comments get garbled and their fragments
rem  are executed as commands.
rem ============================================================
setlocal EnableExtensions
cd /d "%~dp0"

set "NOPAUSE="
set "QUIET="
if /i "%~1"=="--no-pause" set "NOPAUSE=1"
if /i "%~1"=="--quiet" (
    set "NOPAUSE=1"
    set "QUIET=1"
)

if not exist "erd.version" (
    echo [ERROR] erd.version not found in %CD%
    echo         Extract the release ZIP into this directory first.
    goto :fail
)
for /f "usebackq eol=# tokens=1,* delims==" %%A in ("erd.version") do set "PIN_%%A=%%B"
if not defined PIN_version goto :bad_pin
if not defined PIN_url goto :bad_pin

set "UPDATED="
for %%F in (erd-server.jar index.html) do (
    call :ensure %%F
    if errorlevel 1 goto :fail
)

if defined QUIET if not defined UPDATED exit /b 0
echo ERForge %PIN_version% is ready.
if not defined NOPAUSE pause
exit /b 0

:bad_pin
echo [ERROR] erd.version is broken (version / url missing).
echo         Extract the release ZIP into this directory again.
goto :fail

:fail
echo.
echo [ERROR] Setup failed. Check the message above.
if not defined NOPAUSE pause
exit /b 1

rem ---- download %1 unless it already matches the pinned hash ----
:ensure
set "FILE=%~1"
set "WANT="
call set "WANT=%%PIN_%FILE%%%"
if not defined WANT (
    echo [ERROR] erd.version has no hash for %FILE%.
    exit /b 1
)
call :sha256 "%FILE%"
if /i "%HASH%"=="%WANT%" exit /b 0

set "ERD_URL=%PIN_url%/%FILE%"
set "ERD_OUT=%FILE%.download"
echo Downloading %FILE% (ERForge %PIN_version%) ...
echo   %ERD_URL%
if exist "%ERD_OUT%" del /f /q "%ERD_OUT%"
rem  Invoke-WebRequest uses the Windows proxy settings. TLS 1.2 is enabled
rem  explicitly for Windows PowerShell 5.1 on older .NET defaults.
powershell -NoProfile -NonInteractive -Command "$ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor 3072; [Net.WebRequest]::DefaultWebProxy.Credentials = [Net.CredentialCache]::DefaultNetworkCredentials; try { Invoke-WebRequest -UseBasicParsing -Uri $env:ERD_URL -OutFile $env:ERD_OUT } catch { Write-Host $_.Exception.Message; exit 1 }"
if errorlevel 1 (
    if exist "%ERD_OUT%" del /f /q "%ERD_OUT%"
    echo [ERROR] Download failed: %ERD_URL%
    echo         Check the network or proxy settings. Without network access,
    echo         extract the release ZIP of ERForge %PIN_version% into this directory instead.
    exit /b 1
)
call :sha256 "%ERD_OUT%"
if /i not "%HASH%"=="%WANT%" (
    del /f /q "%ERD_OUT%"
    echo [ERROR] Checksum mismatch for the downloaded %FILE%. It was discarded.
    echo         expected %WANT%
    echo         actual   %HASH%
    exit /b 1
)
move /y "%ERD_OUT%" "%FILE%" >nul
if errorlevel 1 (
    del /f /q "%ERD_OUT%"
    echo [ERROR] Could not replace %FILE%. Stop the running server ^(erd.bat^) and retry.
    exit /b 1
)
set "UPDATED=1"
exit /b 0

rem ---- HASH = SHA-256 of %1 in hex (empty if the file is missing) ----
:sha256
set "HASH="
if not exist "%~1" exit /b 0
for /f "skip=1 delims=" %%H in ('certutil -hashfile "%~1" SHA256') do if not defined HASH set "HASH=%%H"
rem  certutil on older Windows separates the bytes with spaces
if defined HASH set "HASH=%HASH: =%"
exit /b 0
