@echo off
rem Compare local html5lib fixtures with the built Java 6 browser.
setlocal
set "DIR=%~dp0"
set "ROOT=%DIR%..\.."
call "%ROOT%\scripts\jdk6.bat" || exit /b 2
if not defined SWP_AUDIT_BROWSER_JAR set "SWP_AUDIT_BROWSER_JAR=%ROOT%\browser\target\swingwebpanel.jar"
if not defined SWP_AUDIT_ENGINE_JAR set "SWP_AUDIT_ENGINE_JAR=%ROOT%\engine\target\swingwebpanel-js.jar"
if not exist "%DIR%build\classes\html5audit\Html5Audit.class" exit /b 2
if not exist "%SWP_AUDIT_BROWSER_JAR%" exit /b 2
if not exist "%SWP_AUDIT_ENGINE_JAR%" exit /b 2
"%JAVA%" -cp "%DIR%build\classes;%SWP_AUDIT_BROWSER_JAR%;%SWP_AUDIT_ENGINE_JAR%" html5audit.Html5Audit %*
exit /b %ERRORLEVEL%
