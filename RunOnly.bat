@echo off
set JAVA_HOME=C:\Program Files\Java\jdk-21
set PATH=%JAVA_HOME%\bin;%PATH%

echo Starting Server...
cd /d "%~dp0XrayClinicServer"
if not exist target\XrayClinicServer.jar (
    echo XrayClinicServer.jar not found! Run BuildAndRun.bat first.
    pause
    exit /b 1
)
start "XrayClinicServer" cmd /k "java -Dfile.encoding=UTF-8 -jar target\XrayClinicServer.jar"

echo Waiting 3 seconds...
timeout /t 3 /nobreak >nul

echo Starting Client...
cd /d "%~dp0XrayClinicClient"
if not exist target\XrayClinicClient.jar (
    echo XrayClinicClient.jar not found! Run BuildAndRun.bat first.
    pause
    exit /b 1
)
start "XrayClinicClient" cmd /k "java -Dfile.encoding=UTF-8 -jar target\XrayClinicClient.jar"

echo Done!
timeout /t 2 /nobreak >nul
