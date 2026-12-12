@echo off
setlocal DisableDelayedExpansion
rem Search only PATH before checking the Java installation directory.
set "SWP_JAVA="
for %%I in (java.exe) do set "SWP_JAVA=%%~$PATH:I"
if defined SWP_JAVA goto run
if not defined JAVA_HOME goto missing
if not exist "%JAVA_HOME%\bin\java.exe" goto missing
set "SWP_JAVA=%JAVA_HOME%\bin\java.exe"

:run
"%SWP_JAVA%" -jar "%~dp0swingwebpanel-desktopapp.jar" %*
exit /b %ERRORLEVEL%

:missing
>&2 echo Java 6 이상을 설치한 뒤 Java의 bin을 PATH에 추가하거나 JAVA_HOME을 설정하세요.
>&2 echo Install Java 6 or newer, then add its bin directory to PATH or set JAVA_HOME.
exit /b 1
