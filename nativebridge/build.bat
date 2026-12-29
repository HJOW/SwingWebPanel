@echo off
setlocal
cd /d "%~dp0" || exit /b 1
call "..\scripts\jdk6.bat" || exit /b 1
set "VSWHERE=%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe"
if not defined VSROOT for /f "usebackq tokens=*" %%i in (`"%VSWHERE%" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 Microsoft.VisualStudio.Component.VC.Tools.ARM64 -property installationPath`) do set "VSROOT=%%i"
if not exist "%VSROOT%\VC\Auxiliary\Build\vcvarsall.bat" (
    echo Set VSROOT to a Visual Studio installation with x64 and ARM64 tools. 1>&2
    exit /b 1
)
call :compile x64 x64 || exit /b 1
call :compile arm64 x64_arm64 || exit /b 1
exit /b 0

:compile
setlocal
call "%VSROOT%\VC\Auxiliary\Build\vcvarsall.bat" %2 || exit /b 1
set "OUT=%~dp0src\main\resources\native\windows-%1"
if not exist "%OUT%" mkdir "%OUT%" || exit /b 1
if not exist "%~dp0build\%1" mkdir "%~dp0build\%1" || exit /b 1
cd /d "%~dp0build\%1" || exit /b 1
cl /nologo /O2 /W4 /WX /utf-8 /MT /LD /I"%JAVA6_HOME%\include" /I"%JAVA6_HOME%\include\win32" "%~dp0src\main\native\common\bridge.c" "%~dp0src\main\native\windows\media.cpp" "%~dp0src\main\native\common\surface.c" "%~dp0src\main\native\windows\graphics.cpp" user32.lib gdi32.lib ole32.lib mfuuid.lib shlwapi.lib /link /Brepro /OUT:swpbridge.dll || exit /b 1
copy /y swpbridge.dll "%OUT%\swpbridge.dll" >nul || exit /b 1
exit /b 0
