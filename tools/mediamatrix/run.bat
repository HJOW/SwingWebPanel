@echo off
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 1
if not "%~5"=="" exit /b 2
if not "%~4"=="" if not "%~4"=="0" if not "%~4"=="1" exit /b 2
if not "%~1"=="0" if not "%~1"=="1" exit /b 2
if not "%~2"=="0" if not "%~2"=="1" exit /b 2
if not "%~3"=="0" if not "%~3"=="1" exit /b 2
cd /d "%DIR%..\.." || exit /b 1
set "CP=tools\mediamatrix\build;browser\target\swingwebpanel.jar"
if "%~1"=="1" set "CP=%CP%;image\target\swingwebpanel-image.jar"
if "%~2"=="1" set "CP=%CP%;audio\target\swingwebpanel-audio.jar"
if "%~3"=="1" set "CP=%CP%;video\target\swingwebpanel-video.jar"
if "%~4"=="1" set "CP=%CP%;wasm\target\swingwebpanel-wasm.jar"
"%JAVA%" -Djava.awt.headless=true -cp "%CP%" mediamatrix.MediaMatrix %1 %2 %3 %4
exit /b %ERRORLEVEL%
