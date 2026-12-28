@echo off
rem Run canvasbench. JDK 6 by default; CANVASBENCH_JAVA_HOME selects another JRE, CANVASBENCH_JAR another product JAR
rem and CANVASBENCH_JVM_ARGS adds JVM options. ASCII only: this file is stored as MS949.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 2
if defined CANVASBENCH_JAVA_HOME set "JAVA=%CANVASBENCH_JAVA_HOME%\bin\java.exe"
set "PRODUCT=%DIR%..\..\browser\target\swingwebpanel.jar"
if defined CANVASBENCH_JAR set "PRODUCT=%CANVASBENCH_JAR%"
if not exist "%DIR%build\classes" (
  echo [ERROR] Build first: tools\canvasbench\build.bat 1>&2
  exit /b 2
)
if not exist "%PRODUCT%" (
  echo [ERROR] Product JAR not found: %PRODUCT% 1>&2
  exit /b 2
)
set "PAGES=%DIR%pages"
if not "%~1"=="" goto custom
set "CODE=0"
rem Each group runs in a new JVM: the JIT state left by one group changes the numbers of the next.
call :bench --calls
call :bench --list
call :bench --page game
call :bench --page document
call :bench --page light
exit /b %CODE%
:custom
set "CODE=0"
call :bench %*
exit /b %CODE%
:bench
"%JAVA%" %CANVASBENCH_JVM_ARGS% -Djava.awt.headless=true -cp "%DIR%build\classes;%PRODUCT%" canvasbench.CanvasBench "%PAGES%" %*
if errorlevel 1 set "CODE=%ERRORLEVEL%"
exit /b 0
