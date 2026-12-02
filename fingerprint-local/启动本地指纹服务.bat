@echo off
chcp 65001 >nul
cd /d "%~dp0"
title 本地指纹服务 - 端口 8100
echo ============================================
echo  本地指纹服务（队友服务的离线替身）
echo  地址: http://127.0.0.1:8100
echo  关闭此窗口即停止服务
echo ============================================
echo.
.venv\Scripts\python.exe -m uvicorn app:app --host 127.0.0.1 --port 8100
echo.
echo 服务已退出。按任意键关闭窗口。
pause >nul
