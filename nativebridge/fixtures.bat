@echo off
setlocal
cd /d "%~dp0" || exit /b 1
set "VSWHERE=%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe"
if not defined VSROOT for /f "usebackq tokens=*" %%i in (`"%VSWHERE%" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath`) do set "VSROOT=%%i"
call "%VSROOT%\VC\Auxiliary\Build\vcvarsall.bat" x64 || exit /b 1
if not exist build\fixtures mkdir build\fixtures || exit /b 1
cd build\fixtures || exit /b 1
cl /nologo /utf-8 /W4 /WX /MT /EHsc ..\..\src\test\native\windows\media_fixture.cpp ole32.lib mfplat.lib mfreadwrite.lib mfuuid.lib || exit /b 1
media_fixture.exe
exit /b %ERRORLEVEL%
