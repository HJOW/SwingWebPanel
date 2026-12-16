@echo off
rem Compare original-depth samples with a floating-point reference.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 2
if not exist "%DIR%build\classes\jpegxlcheck\JpegXlCheck.class" exit /b 2
"%JAVA%" -cp "%DIR%build\classes" jpegxlcheck.JpegXlCheck %*
exit /b %ERRORLEVEL%
