@echo off
rem ============================================================
rem  ER diagram tool - release build (Windows only)
rem
rem  Builds the release files into build-dist\<yyyyMMdd-HHmmss>\ (not tracked by Git)
rem    1. npm ci for viewer/ (first run only)
rem    2. viewer build (single index.html)
rem    3. erd-server.jar (shadowJar)
rem    4. erd.version (pinned version and SHA-256 of the two files above)
rem    5. assemble two ZIPs (architecture doc section 3.1)
rem         ERForge-<VERSION>.zip       bundled: includes erd-server.jar / index.html
rem         ERForge-<VERSION>-lite.zip  lite: setup downloads them on first run
rem    6. collect both ZIPs, erd-server.jar and index.html
rem       (setup.bat / setup.sh download the latter two from the release)
rem
rem  Requires: Node.js (npm) and JDK 17+ (JAVA_HOME or PATH)
rem  Option:   --no-pause  do not wait for a key at the end
rem
rem  NOTE: keep this file ASCII-only. cmd.exe mis-parses batch
rem  files that contain multibyte text (both UTF-8 and CP932,
rem  depending on the console codepage), executing garbled
rem  line fragments as commands.
rem ============================================================
setlocal
cd /d "%~dp0"

set "NOPAUSE="
if /i "%~1"=="--no-pause" set "NOPAUSE=1"

echo === ER diagram tool: build distribution ZIP ===
echo.

rem ---- prerequisites ----
where npm >nul 2>nul
if errorlevel 1 (
    echo [ERROR] npm not found. Install Node.js and add it to PATH.
    goto :fail
)
if defined JAVA_HOME goto :java_ok
where java >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Java not found. Install JDK 17+ and set JAVA_HOME or add java to PATH.
    goto :fail
)
:java_ok

rem ---- viewer dependencies (first run only) ----
if not exist "viewer\node_modules" (
    echo --- npm ci ^(first run only^) ---
    pushd viewer
    call npm ci
    if errorlevel 1 (
        popd
        goto :fail
    )
    popd
    echo.
)

rem ---- build all (gradle runs: viewer build -> shadowJar -> ZIP) ----
rem  ERD_RELEASE=1 marks this as a release build: the version baked into
rem  index.html and erd-server.jar is the plain VERSION file contents.
rem  Other builds get a -dev suffix so they are distinguishable.
echo --- build: viewer -^> erd-server.jar -^> ZIP ---
set "ERD_RELEASE=1"
pushd server
call .\gradlew.bat releaseAssets --console=plain
if errorlevel 1 (
    popd
    goto :fail
)
popd

echo.
echo === DONE ===
rem  The ZIP name is composed by build.gradle.kts from VERSION (single source
rem  of truth). This is a release build (ERD_RELEASE=1), so there is no -dev suffix.
set "ERD_VERSION="
for /f "usebackq delims=" %%v in ("VERSION") do if not defined ERD_VERSION set "ERD_VERSION=%%v"
rem  gradle writes into build-dist\<yyyyMMdd-HHmmss>\, so the newest name is this build
set "ERD_OUT="
for /f "delims=" %%d in ('dir /b /ad /o-n "build-dist"') do if not defined ERD_OUT set "ERD_OUT=%%d"
for %%f in ("build-dist\%ERD_OUT%") do echo output: %%~ff
echo   ERForge-%ERD_VERSION%.zip       bundled
echo   ERForge-%ERD_VERSION%-lite.zip  lite
echo   erd-server.jar / index.html
echo Upload all four files to a GitHub release tagged v%ERD_VERSION%.
echo setup.bat / setup.sh download erd-server.jar and index.html from that tag.
if not defined NOPAUSE pause
exit /b 0

:fail
echo.
echo [ERROR] Build failed. Check the log above.
if not defined NOPAUSE pause
exit /b 1
