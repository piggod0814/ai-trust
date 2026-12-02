@echo off
chcp 65001 >nul
title ai-trust frontend  -  port 5173
cd /d "%~dp0"

echo ==================================================
echo   ai-trust frontend  (Vue 3 + Vite)
echo ==================================================
echo.

where node >nul 2>nul
if errorlevel 1 (
    echo [FAIL] node not found in PATH. Need Node.js 18+.
    pause
    exit /b 1
)
for /f "delims=" %%v in ('node -v') do echo [ OK ] Node %%v

if not exist "node_modules" (
    echo [ .. ] node_modules missing, installing from npmmirror ...
    call npm install --registry=https://registry.npmmirror.com --no-audit --no-fund
    if errorlevel 1 (
        echo [FAIL] npm install failed.
        pause
        exit /b 1
    )
)
echo [ OK ] dependencies ready

curl -s -m 3 http://127.0.0.1:8080/api/health >nul 2>nul
if errorlevel 1 (
    echo [WARN] backend on 8080 not responding. Start ai-trust\启动后端.bat first.
) else (
    echo [ OK ] backend on 8080
)

curl -s -m 3 http://127.0.0.1:8100/api/health >nul 2>nul
if errorlevel 1 (
    echo [WARN] fingerprint service on 8100 not responding. Start fingerprint-local\启动本地指纹服务.bat first.
) else (
    echo [ OK ] fingerprint service on 8100
)

echo.
echo   open:  http://localhost:5173
echo   stop:  close this window or Ctrl+C
echo --------------------------------------------------
echo.

call npm run dev

echo.
echo [frontend stopped]
pause
