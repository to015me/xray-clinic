@echo off
set JAVA_HOME=C:\Program Files\Java\jdk-21
set PATH=%JAVA_HOME%\bin;C:\Tools\apache-maven-3.9.6\bin;%PATH%

echo Building Server...
cd /d "%~dp0XrayClinicServer"
call mvn clean package -DskipTests -q
if %ERRORLEVEL% neq 0 (
    echo BUILD FAILED!
    pause
    exit /b 1
)
echo Starting Server...
start "XrayClinicServer" cmd /k "java -Dfile.encoding=UTF-8 -jar target\XrayClinicServer.jar"
echo Done!
timeout /t 2 /nobreak >nul
