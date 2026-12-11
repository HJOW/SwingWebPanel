@echo off
rem Run the vp9probgen tool. (ASCII only: this file is stored as MS949.)
setlocal
set "DIR=%~dp0"
if "%RUNHOME%"=="" set "RUNHOME=%JAVA6_HOME%"
if "%RUNHOME%"=="" set "RUNHOME=C:\Program Files\Java\jdk1.6.0_45"
if not exist "%RUNHOME%\bin\java.exe" (
  echo [ERROR] JRE not found: %RUNHOME% 1>&2
  exit /b 1
)
if not exist "%DIR%build\classes" (
  echo [ERROR] Build first: tools\vp9probgen\build.bat 1>&2
  exit /b 1
)
"%RUNHOME%\bin\java.exe" -cp "%DIR%build\classes" vp9probgen.Vp9ProbGen %*
exit /b %ERRORLEVEL%
