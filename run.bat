@echo off
setlocal
powershell -ExecutionPolicy Bypass -File "%~dp0build_and_test.ps1" -SkipTests
if errorlevel 1 exit /b 1
if "%1"=="--demo" (
    powershell -ExecutionPolicy Bypass -File "%~dp0build_and_test.ps1" -SkipTests -RunDemo
    exit /b %errorlevel%
)
set "JAVA_EXE=java"
for /d %%D in ("C:\Program Files\Java\jdk-*") do (
    if exist "%%D\bin\java.exe" set "JAVA_EXE=%%D\bin\java.exe"
)
"%JAVA_EXE%" -cp "out\main;lib\h2-2.3.232.jar" com.orderflow.Main
