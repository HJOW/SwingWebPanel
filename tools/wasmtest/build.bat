@echo off
rem Compile the wasmtest tool with JDK 6. (ASCII only: stored as MS949)
setlocal enabledelayedexpansion
set "DIR=%~dp0"
call "%DIR%..\..\scripts\jdk6.bat" || exit /b 1
if exist "%DIR%build\classes" rmdir /s /q "%DIR%build\classes"
mkdir "%DIR%build\classes"
cd /d "%DIR%"
if exist build\sources.txt del build\sources.txt
for %%f in (src\wasmtest\*.java) do echo src/wasmtest/%%~nxf>>build\sources.txt
if not exist "%DIR%..\..\wasm\target\swingwebpanel-wasm.jar" (
  echo [ERROR] Build the WebAssembly module first: mvn -pl wasm -am -Dmaven.test.skip=true package 1>&2
  exit /b 1
)
"%JAVAC%" -encoding UTF-8 -source 1.6 -target 1.6 -cp "%DIR%..\..\wasm\target\swingwebpanel-wasm.jar" -d build\classes @build\sources.txt
exit /b %ERRORLEVEL%
