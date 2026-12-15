@echo off
rem Run the Java 6 training tool. ASCII source for MSWIN949.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 1
set "BROWSER=%DIR%..\..\browser\target\swingwebpanel.jar"
"%JAVA%" -cp "%DIR%build\classes;%BROWSER%" speechmodel.SpeechModel %*
exit /b %ERRORLEVEL%
