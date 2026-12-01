@echo off
setlocal
cd /d "%~dp0"
where java >nul 2>nul || (echo Java 21 or later is required.& exit /b 1)
where mvn >nul 2>nul || (echo Apache Maven is required.& exit /b 1)
mvn -B clean package
if errorlevel 1 exit /b %errorlevel%
echo.
echo Executable jar created: target\consigndesk-1.0.0.jar
echo Run it with: java -jar target\consigndesk-1.0.0.jar
