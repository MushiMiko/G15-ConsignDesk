@echo off
setlocal
cd /d "%~dp0"
if not exist "target\consigndesk-1.0.0.jar" (
  echo ConsignDesk has not been packaged yet. Install Java 21 and Maven, then run build.bat.
  pause
  exit /b 1
)
java -jar "target\consigndesk-1.0.0.jar"
if errorlevel 1 pause
