@echo off
rem 构建 temp 调试工具（需要 MSYS2 的 g++ 与 Windows SDK 的 gdiplus）
setlocal
set CXX=C:\msys64\ucrt64\bin\g++.exe
if not exist "%CXX%" (
  echo 找不到 g++: %CXX%
  exit /b 1
)
if not exist "%~dp0build" mkdir "%~dp0build"
"%CXX%" -std=c++17 -O2 -municode -static -static-libgcc -static-libstdc++ ^
  "%~dp0src\main.cpp" "%~dp0src\image_io.cpp" ^
  -lgdiplus -lgdi32 -o "%~dp0build\pcpimg.exe"
if errorlevel 1 exit /b 1
echo 构建完成: %~dp0build\pcpimg.exe
