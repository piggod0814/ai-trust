@echo off
chcp 65001 >nul
title ai-trust backend  (port 8080)
cd /d "%~dp0backend"

echo ==================================================
echo   ai-trust backend launcher
echo ==================================================
echo.

rem ---------- 1. check JDK ----------
where java >nul 2>nul
if errorlevel 1 (
    echo [FAIL] java not found in PATH.
    echo        Need JDK 17. Add it to PATH, then run again.
    pause
    exit /b 1
)
for /f "tokens=3" %%v in ('java -version 2^>^&1 ^| findstr /i "version"') do set JV=%%v
echo [ OK ] Java %JV%

rem ---------- 2. check jar ----------
if not exist "target\ai-trust-backend-1.0.0.jar" (
    echo [FAIL] jar not found: backend\target\ai-trust-backend-1.0.0.jar
    echo        Build it first:  mvn -o package -Dmaven.test.skip=true
    pause
    exit /b 1
)
echo [ OK ] jar found

rem ---------- 3. check port 8080 ----------
netstat -ano | findstr ":8080 " | findstr "LISTENING" >nul
if not errorlevel 1 (
    echo [WARN] port 8080 is already in use.
    echo        Double-click  stop-backend.bat  first.
    echo.
    pause
)

rem ---------- 4. check fingerprint service ----------
netstat -ano | findstr ":8100 " | findstr "LISTENING" >nul
if errorlevel 1 (
    echo [WARN] no fingerprint service on port 8100.
    echo        local fallback : ai-trust\fingerprint-local\启动本地指纹服务.bat
    echo        teammate       : change ai-trust.fingerprint.base-url in application.properties
    echo.
) else (
    echo [ OK ] fingerprint service on 8100
)
echo.
echo Starting backend ...
echo   health check : http://localhost:8080/api/health
echo   stop         : close this window, or press Ctrl+C
echo.
echo --------------------------------------------------
echo.

java -jar target\ai-trust-backend-1.0.0.jar

echo.
echo --------------------------------------------------
echo [backend stopped]
pause
