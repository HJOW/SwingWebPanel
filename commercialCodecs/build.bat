@echo off
rem Builds the separate development JAR. This script is ASCII and uses CRLF.
setlocal DisableDelayedExpansion
call "%~dp0..\scripts\jdk6.bat" || exit /b 1
pushd "%~dp0" || exit /b 1
set "BROWSER_JAR=..\browser\target\swingwebpanel.jar"
if not exist "%BROWSER_JAR%" (
  echo [ERROR] Build browser\target\swingwebpanel.jar first. 1>&2
  popd
  exit /b 2
)
if not exist "build\classes" mkdir "build\classes"
> "build\sources.txt" (
  for /f "delims=" %%f in ('dir /s /b "src\main\java\*.java"') do call :source "%%f"
)
"%JAVAC%" -source 1.6 -target 1.6 -encoding UTF-8 -cp "%BROWSER_JAR%" -d "build\classes" @"build\sources.txt"
if errorlevel 1 (
  popd
  exit /b 1
)
"%JAR%" cf "build\swingwebpanel-commercial-codecs.jar" -C "build\classes" .
set "SWP_CODEC_EXIT=%ERRORLEVEL%"
popd
exit /b %SWP_CODEC_EXIT%

:source
rem javac argument files interpret backslashes inside quoted paths as escapes.
set "SWP_CODEC_SOURCE=%~1"
echo "%SWP_CODEC_SOURCE:\=/%"
exit /b 0
