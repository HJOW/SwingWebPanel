@echo off
rem Build the PDF verification tool with the repository Java 6 JDK.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 1
if not defined PDFCHECK_CP set "PDFCHECK_CP=%DIR%..\..\pdf\target\swingwebpanel-pdf.jar;%DIR%..\..\browser\target\swingwebpanel-browser.jar;%DIR%..\..\engine\target\swingwebpanel-js.jar"
if not exist "%DIR%build\classes" mkdir "%DIR%build\classes" || exit /b 2
"%JAVAC%" -encoding UTF-8 -source 1.6 -target 1.6 -cp "%PDFCHECK_CP%" -d "%DIR%build\classes" "%DIR%src\PdfCheck.java"
if errorlevel 1 exit /b 2
exit /b 0
