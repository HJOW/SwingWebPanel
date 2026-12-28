@echo off
rem Build canvasbench with JDK 6. ASCII only: this file is stored as MS949.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 2
set "PRODUCT=%DIR%..\..\browser\target\swingwebpanel.jar"
if not exist "%PRODUCT%" (
  echo [ERROR] Build the product first: build.bat 1>&2
  exit /b 2
)
if exist "%DIR%build\classes" rmdir /s /q "%DIR%build\classes"
mkdir "%DIR%build\classes"
"%JAVAC%" -encoding UTF-8 -source 1.6 -target 1.6 -cp "%PRODUCT%" -d "%DIR%build\classes" "%DIR%src\canvasbench\*.java"
exit /b %ERRORLEVEL%
