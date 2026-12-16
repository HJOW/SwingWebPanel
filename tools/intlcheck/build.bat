@echo off
rem Build the ECMA-402 test runner with JDK 6. ASCII is MS949 compatible.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 2
set "ENGINE=%DIR%..\..\engine\target\swingwebpanel-js.jar"
if not exist "%ENGINE%" (
  echo [ERROR] Build the engine first. 1>&2
  exit /b 2
)
if not exist "%DIR%build\classes" mkdir "%DIR%build\classes"
"%JAVAC%" -encoding UTF-8 -source 1.6 -target 1.6 -cp "%ENGINE%" -d "%DIR%build\classes" "%DIR%src\intlcheck\IntlCheck.java"
exit /b %ERRORLEVEL%
