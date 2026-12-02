@echo off
chcp 65001 >nul
title stop ai-trust backend

echo Stopping backend on port 8080 ...
set FOUND=0
for /f "tokens=5" %%a in ('netstat -ano ^| findstr ":8080 " ^| findstr "LISTENING"') do (
    echo   kill PID %%a
    taskkill /F /PID %%a >nul 2>nul
    set FOUND=1
)
if "%FOUND%"=="0" (
    echo   nothing is listening on 8080
) else (
    echo   done
)
echo.
pause
