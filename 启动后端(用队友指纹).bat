@echo off
chcp 65001 >nul
title ai-trust backend - teammate fingerprint
cd /d "%~dp0backend"
if "%~1"=="" (
    echo.
    echo   用法：先在 cmd 里运行本脚本并带上地址，例如
    echo       "启动后端(用队友指纹).bat" https://xxxx.r30.cpolar.top
    echo.
    pause
    exit /b 1
)
echo 指纹服务：%~1
echo 启动后端（端口 8080）...
echo.
java -jar target\ai-trust-backend-1.0.0.jar --ai-trust.fingerprint.base-url=%~1
pause
