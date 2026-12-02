@echo off
chcp 65001 >nul
cd /d C:\workspace\ai-trust\backend
echo ============================================
echo   AI Trust 后端启动
echo   端口: 8080
echo   测试接口: http://localhost:8080/hello
echo ============================================
"C:\dev\jdk-17\bin\java.exe" -Dserver.port=8080 -jar target\ai-trust-backend-1.0.0.jar
pause
