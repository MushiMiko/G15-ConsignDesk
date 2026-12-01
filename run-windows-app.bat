@echo off
setlocal
cd /d "%~dp0"
if not exist "config.properties" (
  echo First copy config.properties.example to config.properties and add your MySQL credentials.
  pause
  exit /b 1
)
ConsignDesk.exe
if errorlevel 1 pause
