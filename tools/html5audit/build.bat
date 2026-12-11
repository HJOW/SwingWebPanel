@echo off
rem Compile the HTML5 audit and the test tree formatter with JDK 6.
setlocal
set "DIR=%~dp0"
set "ROOT=%DIR%..\.."
call "%ROOT%\scripts\jdk6.bat" || exit /b 2
if not defined SWP_AUDIT_BROWSER_JAR set "SWP_AUDIT_BROWSER_JAR=%ROOT%\browser\target\swingwebpanel.jar"
if not exist "%SWP_AUDIT_BROWSER_JAR%" (
  echo Build the browser JAR or set SWP_AUDIT_BROWSER_JAR. 1>&2
  exit /b 2
)
if not exist "%DIR%build\classes" mkdir "%DIR%build\classes"
"%JAVAC%" -encoding UTF-8 -source 1.6 -target 1.6 -cp "%SWP_AUDIT_BROWSER_JAR%" -d "%DIR%build\classes" "%ROOT%\browser\src\test\java\org\duckdns\hjow\swingwebpanel\html\TreeDump.java" "%DIR%src\html5audit\Html5Audit.java"
exit /b %ERRORLEVEL%
