@echo off
rem Run the html5test tool from the repository root. Arguments are passed through. (ASCII only: stored as MS949)
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 2
if "%SWP_CLASSES%"=="" set "SWP_CLASSES=%DIR%..\..\desktopapp\target\swingwebpanel-desktopapp-video.jar"
if not exist "%DIR%build\classes" (
  echo [ERROR] Build first: tools\html5test\build.bat 1>&2
  exit /b 2
)
cd /d "%DIR%..\.."
"%JAVA%" %HTML5TEST_JVM_OPTS% -cp "tools\html5test\build\classes;%SWP_CLASSES%" html5test.Html5TestCheck %*
exit /b %ERRORLEVEL%
