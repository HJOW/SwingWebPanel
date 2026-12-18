@echo off
setlocal DisableDelayedExpansion
rem Verify the desktop application and build both distribution archives.
cd /d "%~dp0.." || exit /b 1
call mvn -B -Pdesktop-dist,desktop-image,desktop-audio,desktop-video,desktop-pdf,desktop-wasm -pl desktopapp -am verify %*
exit /b %ERRORLEVEL%
