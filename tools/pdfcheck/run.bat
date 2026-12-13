@echo off
rem Run the PDF render, comparison or measurement command with a 64 MiB heap.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 1
if not defined PDFCHECK_CP set "PDFCHECK_CP=%DIR%..\..\pdf\target\swingwebpanel-pdf.jar;%DIR%..\..\browser\target\swingwebpanel-browser.jar;%DIR%..\..\engine\target\swingwebpanel-js.jar"
if not exist "%DIR%build\classes\org\duckdns\hjow\swingwebpanel\pdf\PdfCheck.class" (
  echo Build first: tools\pdfcheck\build.bat 1>&2
  exit /b 2
)
"%JAVA%" -Xmx64m -Djava.awt.headless=true -cp "%DIR%build\classes;%PDFCHECK_CP%" org.duckdns.hjow.swingwebpanel.pdf.PdfCheck %*
exit /b %ERRORLEVEL%
