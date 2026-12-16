@echo off
rem Run the ECMA-402 test runner with JRE 6. ASCII is MS949 compatible.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 2
set "ENGINE=%DIR%..\..\engine\target\swingwebpanel-js.jar"
"%JAVA%" -Xmx512m -cp "%DIR%build\classes;%ENGINE%" intlcheck.IntlCheck %*
exit /b %ERRORLEVEL%
