@echo off
rem Run jsbench. JDK 6 by default; JSBENCH_JAVA_HOME selects another JRE and JSBENCH_JVM_ARGS adds JVM options.
rem ASCII only: this file is stored as MS949.
setlocal
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 2
if defined JSBENCH_JAVA_HOME set "JAVA=%JSBENCH_JAVA_HOME%\bin\java.exe"
if not exist "%DIR%build\classes" (
  echo [ERROR] Build first: tools\jsbench\build.bat 1>&2
  exit /b 2
)
set "ENGINE=%DIR%..\..\engine\target\swingwebpanel-js.jar"
if not exist "%ENGINE%" (
  echo [ERROR] Build the engine first: build.bat -pl engine 1>&2
  exit /b 2
)
if not "%~1"=="" goto custom
rem Each suite runs in a new JVM: the JIT state left by one suite changes the numbers of the next.
"%JAVA%" %JSBENCH_JVM_ARGS% -cp "%DIR%build\classes;%ENGINE%" jsbench.JsBench "%DIR%scripts\suite"
set "FIRST=%ERRORLEVEL%"
"%JAVA%" %JSBENCH_JVM_ARGS% -cp "%DIR%build\classes;%ENGINE%" jsbench.JsBench "%DIR%scripts\micro"
if not "%FIRST%"=="0" exit /b %FIRST%
exit /b %ERRORLEVEL%
:custom
"%JAVA%" %JSBENCH_JVM_ARGS% -cp "%DIR%build\classes;%ENGINE%" jsbench.JsBench %*
exit /b %ERRORLEVEL%
