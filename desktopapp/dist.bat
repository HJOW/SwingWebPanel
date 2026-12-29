@echo off
setlocal DisableDelayedExpansion
rem Verify the desktop application and build both distribution archives.
cd /d "%~dp0.." || exit /b 1
set "PROFILES=desktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf,desktop-wasm"
if "%SWP_NATIVEBRIDGE%"=="1" set "PROFILES=%PROFILES%,desktop-nativebridge"
call mvn -B -P%PROFILES% -pl desktopapp -am verify %*
exit /b %ERRORLEVEL%
