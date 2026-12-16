@echo off
rem Build the JPEG XL reference sample comparison tool with JDK 6.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 2
if not exist "%DIR%build\classes" mkdir "%DIR%build\classes"
"%JAVAC%" -encoding UTF-8 -source 1.6 -target 1.6 -d "%DIR%build\classes" "%DIR%src\jpegxlcheck\JpegXlCheck.java"
exit /b %ERRORLEVEL%
