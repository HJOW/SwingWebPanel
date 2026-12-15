@echo off
rem Compile the Java 6 training tool. ASCII source for MSWIN949.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 1
set "BROWSER=%DIR%..\..\browser\target\swingwebpanel.jar"
if not exist "%BROWSER%" exit /b 2
if not exist "%DIR%build\classes" mkdir "%DIR%build\classes"
"%JAVAC%" -encoding UTF-8 -source 1.6 -target 1.6 -cp "%BROWSER%" -d "%DIR%build\classes" "%DIR%src\speechmodel\SpeechModel.java"
exit /b %ERRORLEVEL%
