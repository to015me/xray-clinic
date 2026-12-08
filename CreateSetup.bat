@echo off
setlocal enabledelayedexpansion
chcp 65001 >nul 2>&1

REM ============================================
REM    XrayClinic Setup Builder
REM ============================================

REM JDK paths per architecture
REM JDK 64-bit (optional, required for the 64-bit build)
set JDH64=C:\Program Files\Java\jdk-21
REM JDK 32-bit (required for the 32-bit build - install JDK x86 and adjust this path)
set JDH86=C:\Program Files (x86)\Java\jdk-17.0.17+10
REM Default JDK used for common tools (java/mvncheck)
set JAVA_HOME=%JDH64%

set MAVEN_HOME=C:\Tools\apache-maven-3.9.6
if not exist "%MAVEN_HOME%\bin\mvn.cmd" (
    echo [WARN] Maven not found at %MAVEN_HOME%, trying mvn on PATH...
    set MAVEN_HOME=
)
set PATH=%JAVA_HOME%\bin;%MAVEN_HOME%\bin;%PATH%

REM Inno Setup path
set ISCC="C:\Program Files (x86)\Inno Setup 6\ISCC.exe"

echo.
echo ========================================
echo    Checking Required Tools
echo ========================================

REM Check Java
java -version >nul 2>&1
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Java not found! Please install JDK 21
    pause
    exit /b 1
)
echo [OK] Java found

REM Check Maven
call mvn --version >nul 2>&1
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Maven not found! Please install Maven
    pause
    exit /b 1
)
echo [OK] Maven found

REM Check Inno Setup
if not exist %ISCC% (
    echo [ERROR] Inno Setup not found!
    echo         Download: https://jrsoftware.org/isinfo.php
    pause
    exit /b 1
)
echo [OK] Inno Setup found

echo.
echo ========================================
echo    Building Server Application
echo ========================================

cd /d "%~dp0XrayClinicServer"
echo [1/6] Building Server...
call mvn clean package -DskipTests -q
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Server build failed!
    pause
    exit /b 1
)
echo [OK] Server built successfully

echo.
echo ========================================
echo    Building Client Application
echo ========================================

cd /d "%~dp0XrayClinicClient"
echo [2/6] Building Client...
call mvn clean package -DskipTests -q
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Client build failed!
    pause
    exit /b 1
)
echo [OK] Client built successfully

echo.
echo ========================================
echo    Creating Server EXEs (jpackage - standalone)
echo ========================================

cd /d "%~dp0XrayClinicServer"

for %%A in (x64 x86) do (
    set JDH=
    if "%%A"=="x64" set JDH=!JDH64!
    if "%%A"=="x86" set JDH=!JDH86!
    if exist "!JDH!\bin\jpackage.exe" (
        echo [3/6] Building %%A standalone Server app-image with jpackage...
        if exist build\input (
            rmDir /s /q build\input
        )
        mkdir build\input >nul 2>&1
        copy /y "target\XrayClinicServer.jar" "build\input\XrayClinicServer.jar" >nul
        if exist dist\jpackage-%%A (
            rmDir /s /q dist\jpackage-%%A
        )
        REM -Dsun.java2d.d3d=false: Direct3D in Java2D stalls UI repaints on Windows 7 / old GPUs (measured 100-260ms per keystroke, 3s at startup)
        "!JDH!\bin\jpackage.exe" --type app-image --name XrayClinicServer --input build\input --main-jar XrayClinicServer.jar --main-class com.server.xray.clinic.views.MainFrame --java-options "-Xmx512m" --java-options "-Dfile.encoding=UTF-8" --java-options "-Dsun.java2d.d3d=false" --dest dist\jpackage-%%A
        if !ERRORLEVEL! neq 0 (
            echo [ERROR] Failed to create %%A standalone Server EXE
            pause
            exit /b 1
        )
        echo [OK] %%A: XrayClinicServer\XrayClinicServer.exe standalone created
    ) else (
        echo [WARN] No %%-bit JDK at "!JDH!" - skipping %%A build
    )
)
if exist build\input (
    rmDir /s /q build\input
)

echo.
echo ========================================
echo    Creating Client EXEs (jpackage - standalone)
echo ========================================

cd /d "%~dp0XrayClinicClient"

for %%A in (x64 x86) do (
    set JDH=
    if "%%A"=="x64" set JDH=!JDH64!
    if "%%A"=="x86" set JDH=!JDH86!
    if exist "!JDH!\bin\jpackage.exe" (
        echo [4/6] Building %%A standalone Client app-image with jpackage...
        if exist build\input (
            rmDir /s /q build\input
        )
        mkdir build\input >nul 2>&1
        copy /y "target\XrayClinicClient.jar" "build\input\XrayClinicClient.jar" >nul
        if exist dist\jpackage-%%A (
            rmDir /s /q dist\jpackage-%%A
        )
        REM -Dsun.java2d.d3d=false: see server build above
        "!JDH!\bin\jpackage.exe" --type app-image --name XrayClinicClient --input build\input --main-jar XrayClinicClient.jar --main-class com.client.xray.clinic.views.MainFrame --java-options "-Xmx512m" --java-options "-Dfile.encoding=UTF-8" --java-options "-Dsun.java2d.d3d=false" --dest dist\jpackage-%%A
        if !ERRORLEVEL! neq 0 (
            echo [ERROR] Failed to create %%A standalone Client EXE
            pause
            exit /b 1
        )
        echo [OK] %%A: XrayClinicClient\XrayClinicClient.exe standalone created
    ) else (
        echo [WARN] No %%-bit JDK at "!JDH!" - skipping %%A Client build
    )
)
if exist build\input (
    rmDir /s /q build\input
)

echo.
echo ========================================
echo    Creating Server Installers
echo ========================================

cd /d "%~dp0XrayClinicServer"
for %%A in (x64 x86) do (
    if exist "dist\jpackage-%%A\XrayClinicServer\XrayClinicServer.exe" (
        echo [5/6] Compiling %%A installer...
        %ISCC% /DArch=%%A installer-server.iss
        if !ERRORLEVEL! neq 0 (
            echo [ERROR] %%A Server installer creation failed!
            pause
            exit /b 1
        )
        echo [OK] XrayClinicServer-Setup-%%A.exe created
    ) else (
        echo [WARN] No %%A app-image found - skipping %%A installer
    )
)

echo.
echo ========================================
echo    Creating Client Installers
echo ========================================

cd /d "%~dp0XrayClinicClient"
for %%A in (x64 x86) do (
    if exist "dist\jpackage-%%A\XrayClinicClient\XrayClinicClient.exe" (
        echo [6/6] Compiling %%A client installer...
        %ISCC% /DArch=%%A installer-client.iss
        if !ERRORLEVEL! neq 0 (
            echo [ERROR] %%A Client installer creation failed!
            pause
            exit /b 1
        )
        echo [OK] XrayClinicClient-Setup-%%A.exe created
    ) else (
        echo [WARN] No %%A client app-image found - skipping %%A installer
    )
)

echo.
echo ========================================
echo    BUILD COMPLETE!
echo ========================================
echo.
echo Installer files:
echo   Server x64: XrayClinicServer\dist\XrayClinicServer-Setup-x64.exe
echo   Server x86: XrayClinicServer\dist\XrayClinicServer-Setup-x86.exe
echo   Client x64: XrayClinicClient\dist\XrayClinicClient-Setup-x64.exe
echo   Client x86: XrayClinicClient\dist\XrayClinicClient-Setup-x86.exe
echo.

REM Show file sizes
for %%F in (
    "%~dp0XrayClinicServer\dist\XrayClinicServer-Setup-x64.exe"
    "%~dp0XrayClinicServer\dist\XrayClinicServer-Setup-x86.exe"
    "%~dp0XrayClinicClient\dist\XrayClinicClient-Setup-x64.exe"
    "%~dp0XrayClinicClient\dist\XrayClinicClient-Setup-x86.exe"
) do (
    if exist %%~F (
        echo   %%~nxF size: %%~zF bytes
    )
)

echo.
echo Open distribution folders? (Y/N)
set /p OPEN_FOLDER=": "
if /i "%OPEN_FOLDER%"=="Y" (
    start "" "%~dp0XrayClinicServer\dist"
    start "" "%~dp0XrayClinicClient\dist"
)

pause