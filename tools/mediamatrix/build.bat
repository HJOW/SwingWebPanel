@echo off
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 1
cd /d "%DIR%" || exit /b 1
if not exist build mkdir build
"%JAVAC%" -encoding UTF-8 -source 1.6 -target 1.6 -cp ..\..\browser\target\swingwebpanel.jar -d build src\mediamatrix\MediaMatrix.java
exit /b %ERRORLEVEL%
