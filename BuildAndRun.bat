@echo off
set JAVA_HOME=C:\Program Files\Java\jdk-21
set PATH=%JAVA_HOME%\bin;C:\Tools\apache-maven-3.9.6\bin;%PATH%

echo ========================================
echo    Build and Run Server + Client
echo ========================================

echo.
echo [1/4] Building Server...
cd /d "%~dp0XrayClinicServer"
call mvn clean package -DskipTests -q
if %ERRORLEVEL% neq 0 (
    echo BUILD FAILED - Server!
    pause
    exit /b 1
)
echo Server built OK.

echo.
echo [2/4] Building Client...
cd /d "%~dp0XrayClinicClient"
call mvn clean package -DskipTests -q
if %ERRORLEVEL% neq 0 (
    echo BUILD FAILED - Client!
    pause
    exit /b 1
)
echo Client built OK.

echo.
echo [3/4] Starting Server...
cd /d "%~dp0XrayClinicServer"
start "XrayClinicServer" cmd /k "java -Dfile.encoding=UTF-8 -jar target\XrayClinicServer.jar"

echo.
echo [4/4] Waiting 3 seconds then starting Client...
timeout /t 3 /nobreak >nul
cd /d "%~dp0XrayClinicClient"
start "XrayClinicClient" cmd /k "java -Dfile.encoding=UTF-8 -jar target\XrayClinicClient.jar"

echo.
echo ========================================
echo    Done! Both apps launched.
echo ========================================
timeout /t 3 /nobreak >nul
