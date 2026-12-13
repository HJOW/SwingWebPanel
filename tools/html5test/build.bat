@echo off
rem Compile the html5test tool with JDK 6. Build the desktop application first. (ASCII only: stored as MS949)
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 1
if "%SWP_CLASSES%"=="" set "SWP_CLASSES=%DIR%..\..\desktopapp\target\swingwebpanel-desktopapp-video.jar"
if not exist "%SWP_CLASSES%" (
  echo [ERROR] Build the desktop application first: mvn -Pdesktop-video,desktop-pdf package 1>&2
  exit /b 2
)
if exist "%DIR%build\classes" rmdir /s /q "%DIR%build\classes"
mkdir "%DIR%build\classes"
cd /d "%DIR%"
if exist build\sources.txt del build\sources.txt
for %%f in (src\html5test\*.java) do echo src/html5test/%%~nxf>>build\sources.txt
"%JAVAC%" -encoding UTF-8 -source 1.6 -target 1.6 -cp "%SWP_CLASSES%" -d build\classes @build\sources.txt
exit /b %ERRORLEVEL%
